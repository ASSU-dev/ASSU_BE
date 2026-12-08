package com.assu.server.backoffice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.auth.service.WithdrawalService;
import com.assu.server.domain.backoffice.dto.BackofficeMemberSummaryDTO;
import com.assu.server.domain.backoffice.service.BackofficeAdminService;
import com.assu.server.domain.backoffice.service.BackofficeMemberService;
import com.assu.server.domain.backoffice.service.BackofficePaperService;
import com.assu.server.domain.common.entity.enums.University;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.domain.partnership.entity.Paper;
import com.assu.server.domain.partnership.repository.PaperRepository;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.DatabaseException;
import com.assu.server.global.exception.GeneralException;
import com.assu.server.support.CommonMockConfig;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Import(CommonMockConfig.class)
class BackofficeMemberServiceTest {

    @Autowired
    private BackofficeMemberService backofficeMemberService;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private PartnerRepository partnerRepository;

    @Autowired
    private WithdrawalService withdrawalService;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private PaperRepository paperRepository;

    @Autowired
    private BackofficePaperService backofficePaperService;

    @Autowired
    private BackofficeAdminService backofficeAdminService;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private EntityManager entityManager;

    private int phoneSeq;

    @Test
    @DisplayName("SUSPEND Partner 회원을 승인하면 ACTIVE 및 license verified 처리")
    void approvePartnerMember() {
        Member member = createPartnerMember(ActivationStatus.SUSPEND);

        BackofficeMemberSummaryDTO result = backofficeMemberService.approveMember(member.getId());

        assertThat(result.status()).isEqualTo(ActivationStatus.ACTIVE);
        assertThat(result.isLicenseVerified()).isTrue();

        Member updated = memberRepository.findById(member.getId()).orElseThrow();
        assertThat(updated.getIsActivated()).isEqualTo(ActivationStatus.ACTIVE);
        assertThat(partnerRepository.findById(updated.getId()).orElseThrow().getIsLicenseVerified())
                .isTrue();
        assertThat(partnerRepository.findById(updated.getId()).orElseThrow().getLicenseVerifiedAt())
                .isNotNull();

        Store store = storeRepository
                .findByPartner(partnerRepository.findById(updated.getId()).orElseThrow())
                .orElseThrow();
        assertThat(store.getIsActivate()).isEqualTo(ActivationStatus.ACTIVE);
    }

    @Test
    @DisplayName("BACKOFFICE 회원은 강제 탈퇴할 수 없다")
    void cannotForceWithdrawBackofficeMember() {
        Member member = memberRepository.save(Member.builder()
                .role(UserRole.BACKOFFICE)
                .isActivated(ActivationStatus.ACTIVE)
                .isLocationTermAgreed(true)
                .isMarketingTermAgreed(false)
                .build());

        assertThatThrownBy(() -> backofficeMemberService.forceWithdrawMember(member.getId()))
                .isInstanceOf(GeneralException.class)
                .extracting(ex -> ((GeneralException) ex).getCode())
                .isEqualTo(ErrorStatus.CANNOT_WITHDRAW_BACKOFFICE_MEMBER);
    }

    @Test
    @DisplayName("탈퇴 회원을 복구하면 deletedAt이 null이 된다")
    void restoreDeletedMember() {
        Member member = createPartnerMember(ActivationStatus.ACTIVE);
        withdrawalService.withdrawMember(member.getId());

        BackofficeMemberSummaryDTO result = backofficeMemberService.restoreMember(member.getId());

        assertThat(result.deletedAt()).isNull();
        Member updated = memberRepository.findById(member.getId()).orElseThrow();
        assertThat(updated.getDeletedAt()).isNull();
    }

    @Test
    @DisplayName("거절(INACTIVE)된 회원도 다시 승인하면 ACTIVE가 된다")
    void approveRejectedMember() {
        Member member = createPartnerMember(ActivationStatus.INACTIVE);

        BackofficeMemberSummaryDTO result = backofficeMemberService.approveMember(member.getId());

        assertThat(result.status()).isEqualTo(ActivationStatus.ACTIVE);
        Member updated = memberRepository.findById(member.getId()).orElseThrow();
        assertThat(updated.getIsActivated()).isEqualTo(ActivationStatus.ACTIVE);
        assertThat(partnerRepository.findById(updated.getId()).orElseThrow().getIsLicenseVerified())
                .isTrue();
    }

    @Test
    @DisplayName("ACTIVE 회원은 승인할 수 없다")
    void cannotApproveActiveMember() {
        Member member = createPartnerMember(ActivationStatus.ACTIVE);

        assertThatThrownBy(() -> backofficeMemberService.approveMember(member.getId()))
                .isInstanceOf(GeneralException.class)
                .extracting(ex -> ((GeneralException) ex).getCode())
                .isEqualTo(ErrorStatus.MEMBER_NOT_PENDING_APPROVAL);
    }

    @Test
    @DisplayName("제휴업체를 강제 탈퇴시키면 본인 제휴와 소유 가게의 수동 제휴가 INACTIVE가 되고, 복구하면 원래 상태로 돌아온다")
    void forceWithdrawAndRestorePartner_TogglesPartnerPapers() {
        Member member = createPartnerMember(ActivationStatus.ACTIVE);
        Partner partner = partnerRepository.findById(member.getId()).orElseThrow();
        Store store = storeRepository.findByPartner(partner).orElseThrow();

        Long activeId = createPaper(partner, store, ActivationStatus.ACTIVE).getId();
        Long suspendId = createPaper(partner, store, ActivationStatus.SUSPEND).getId();
        Long inactiveId = createPaper(partner, store, ActivationStatus.INACTIVE).getId();
        Long manualId = createPaper(null, store, ActivationStatus.ACTIVE).getId();
        Long otherStoreManualId =
                createPaper(null, createStore(null), ActivationStatus.ACTIVE).getId();
        Long partnerOnlyId = createPaper(partner, null, ActivationStatus.ACTIVE).getId();

        backofficeMemberService.forceWithdrawMember(member.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(findPaper(partnerOnlyId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);
        assertThat(findPaper(activeId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);
        assertThat(findPaper(suspendId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);
        assertThat(findPaper(inactiveId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);
        assertThat(findPaper(inactiveId).getStatusBeforeWithdrawal()).isNull();
        assertThat(findPaper(manualId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);
        assertThat(findPaper(otherStoreManualId).getIsActivated()).isEqualTo(ActivationStatus.ACTIVE);

        backofficeMemberService.restoreMember(member.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(findPaper(activeId).getIsActivated()).isEqualTo(ActivationStatus.ACTIVE);
        assertThat(findPaper(suspendId).getIsActivated()).isEqualTo(ActivationStatus.SUSPEND);
        assertThat(findPaper(inactiveId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);
        assertThat(findPaper(activeId).getStatusBeforeWithdrawal()).isNull();
        assertThat(findPaper(manualId).getIsActivated()).isEqualTo(ActivationStatus.ACTIVE);
        assertThat(findPaper(otherStoreManualId).getIsActivated()).isEqualTo(ActivationStatus.ACTIVE);
        assertThat(findPaper(partnerOnlyId).getIsActivated()).isEqualTo(ActivationStatus.ACTIVE);
    }

    @Test
    @DisplayName("가게 소유 업체만 복구되면, 아직 탈퇴 상태인 다른 업체 명의의 제휴는 되살리지 않는다")
    void restoreStoreOwner_KeepsPaperOfStillWithdrawnPartnerInactive() {
        Member storeOwnerMember = createPartnerMember(ActivationStatus.ACTIVE);
        Store store = storeRepository
                .findByPartner(
                        partnerRepository.findById(storeOwnerMember.getId()).orElseThrow())
                .orElseThrow();
        Member otherMember = createPartnerMember(ActivationStatus.ACTIVE);
        Long otherPartnerPaperId = createPaper(
                        partnerRepository.findById(otherMember.getId()).orElseThrow(), store, ActivationStatus.ACTIVE)
                .getId();

        backofficeMemberService.forceWithdrawMember(otherMember.getId());
        backofficeMemberService.forceWithdrawMember(storeOwnerMember.getId());
        backofficeMemberService.restoreMember(storeOwnerMember.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(findPaper(otherPartnerPaperId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);

        backofficeMemberService.restoreMember(otherMember.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(findPaper(otherPartnerPaperId).getIsActivated()).isEqualTo(ActivationStatus.ACTIVE);
    }

    @Test
    @DisplayName("탈퇴 기간 중 종료한 제휴는 복구 후에도 INACTIVE로 남고, 탈퇴 업체 제휴 승인은 기록 유무와 무관하게 거부된다")
    void expireDuringWithdrawal_StaysInactiveAfterRestore() {
        Member member = createPartnerMember(ActivationStatus.ACTIVE);
        Partner partner = partnerRepository.findById(member.getId()).orElseThrow();
        Store store = storeRepository.findByPartner(partner).orElseThrow();

        Long expiredId = createPaper(partner, store, ActivationStatus.ACTIVE).getId();
        Long approveTriedId =
                createPaper(partner, store, ActivationStatus.SUSPEND).getId();
        Long blankId = createPaper(partner, store, ActivationStatus.BLANK).getId();
        Long inactiveAtWithdrawalId =
                createPaper(partner, store, ActivationStatus.INACTIVE).getId();
        Long manualInactiveId =
                createPaper(null, store, ActivationStatus.INACTIVE).getId();

        backofficeMemberService.forceWithdrawMember(member.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(findPaper(blankId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);

        backofficePaperService.expirePaper(expiredId);
        for (Long paperId : List.of(approveTriedId, expiredId, inactiveAtWithdrawalId, manualInactiveId)) {
            assertThatThrownBy(() -> backofficePaperService.approvePaper(paperId))
                    .isInstanceOf(DatabaseException.class)
                    .extracting(ex -> ((DatabaseException) ex).getCode())
                    .isEqualTo(ErrorStatus.WITHDRAWN_PARTNER_PAPER);
        }
        entityManager.flush();
        entityManager.clear();

        backofficeMemberService.restoreMember(member.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(findPaper(expiredId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);
        assertThat(findPaper(approveTriedId).getIsActivated()).isEqualTo(ActivationStatus.SUSPEND);
        assertThat(findPaper(blankId).getIsActivated()).isEqualTo(ActivationStatus.BLANK);
    }

    @Test
    @DisplayName("학생회가 탈퇴하면 학생회 제휴가 INACTIVE가 되고, 복구하면 원래 상태로 돌아온다")
    void withdrawAndRestoreAdmin_TogglesAdminPapers() {
        Member adminMember = createAdminMember();
        Admin admin = adminRepository.findById(adminMember.getId()).orElseThrow();
        Member partnerMember = createPartnerMember(ActivationStatus.ACTIVE);
        Partner partner = partnerRepository.findById(partnerMember.getId()).orElseThrow();
        Store store = storeRepository.findByPartner(partner).orElseThrow();

        Long activeId =
                createPaper(admin, partner, store, ActivationStatus.ACTIVE).getId();
        Long suspendId =
                createPaper(admin, partner, store, ActivationStatus.SUSPEND).getId();
        Long blankId = createPaper(admin, null, store, ActivationStatus.BLANK).getId();
        Long inactiveId =
                createPaper(admin, partner, store, ActivationStatus.INACTIVE).getId();
        Long otherAdminId = createPaper(adminOf(createAdminMember()), partner, store, ActivationStatus.ACTIVE)
                .getId();

        backofficeMemberService.forceWithdrawMember(adminMember.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(findPaper(activeId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);
        assertThat(findPaper(suspendId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);
        assertThat(findPaper(blankId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);
        assertThat(findPaper(inactiveId).getStatusBeforeWithdrawal()).isNull();
        assertThat(findPaper(otherAdminId).getIsActivated()).isEqualTo(ActivationStatus.ACTIVE);
        assertThatThrownBy(() -> backofficePaperService.approvePaper(activeId))
                .isInstanceOf(DatabaseException.class)
                .extracting(ex -> ((DatabaseException) ex).getCode())
                .isEqualTo(ErrorStatus.WITHDRAWN_ADMIN_PAPER);
        entityManager.clear();

        backofficeMemberService.restoreMember(adminMember.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(findPaper(activeId).getIsActivated()).isEqualTo(ActivationStatus.ACTIVE);
        assertThat(findPaper(suspendId).getIsActivated()).isEqualTo(ActivationStatus.SUSPEND);
        assertThat(findPaper(blankId).getIsActivated()).isEqualTo(ActivationStatus.BLANK);
        assertThat(findPaper(inactiveId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);
        assertThat(findPaper(activeId).getStatusBeforeWithdrawal()).isNull();
    }

    @Test
    @DisplayName("학생회와 업체가 모두 탈퇴한 제휴는 한쪽만 복구되면 되살리지 않고, 양쪽 모두 복구돼야 원래 상태로 돌아온다")
    void restoreOneParty_KeepsPaperInactiveWhileOtherPartyStillWithdrawn() {
        Member adminMember = createAdminMember();
        Member partnerMember = createPartnerMember(ActivationStatus.ACTIVE);
        Partner partner = partnerRepository.findById(partnerMember.getId()).orElseThrow();
        Store store = storeRepository.findByPartner(partner).orElseThrow();
        Long paperId = createPaper(
                        adminRepository.findById(adminMember.getId()).orElseThrow(),
                        partner,
                        store,
                        ActivationStatus.ACTIVE)
                .getId();

        backofficeMemberService.forceWithdrawMember(adminMember.getId());
        backofficeMemberService.forceWithdrawMember(partnerMember.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(findPaper(paperId).getStatusBeforeWithdrawal()).isEqualTo(ActivationStatus.ACTIVE);

        backofficeMemberService.restoreMember(adminMember.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(findPaper(paperId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);

        backofficeMemberService.restoreMember(partnerMember.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(findPaper(paperId).getIsActivated()).isEqualTo(ActivationStatus.ACTIVE);
        assertThat(findPaper(paperId).getStatusBeforeWithdrawal()).isNull();
    }

    @Test
    @DisplayName("업체가 먼저 복구돼도 학생회가 아직 탈퇴 상태면 제휴를 되살리지 않는다")
    void restorePartner_KeepsPaperInactiveWhileAdminStillWithdrawn() {
        Member adminMember = createAdminMember();
        Member partnerMember = createPartnerMember(ActivationStatus.ACTIVE);
        Partner partner = partnerRepository.findById(partnerMember.getId()).orElseThrow();
        Store store = storeRepository.findByPartner(partner).orElseThrow();
        Long paperId = createPaper(
                        adminRepository.findById(adminMember.getId()).orElseThrow(),
                        partner,
                        store,
                        ActivationStatus.SUSPEND)
                .getId();

        backofficeMemberService.forceWithdrawMember(partnerMember.getId());
        backofficeMemberService.forceWithdrawMember(adminMember.getId());
        backofficeMemberService.restoreMember(partnerMember.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(findPaper(paperId).getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);

        backofficeMemberService.restoreMember(adminMember.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(findPaper(paperId).getIsActivated()).isEqualTo(ActivationStatus.SUSPEND);
    }

    @Test
    @DisplayName("백오피스 학생회 삭제 대상이 학생회가 아니면 NO_SUCH_ADMIN 예외가 발생한다")
    void deleteAdmin_NonAdminMember_ThrowsNoSuchAdmin() {
        Member partnerMember = createPartnerMember(ActivationStatus.ACTIVE);

        assertThatThrownBy(() -> backofficeAdminService.deleteAdmin(partnerMember.getId()))
                .isInstanceOf(GeneralException.class)
                .extracting(ex -> ((GeneralException) ex).getCode())
                .isEqualTo(ErrorStatus.NO_SUCH_ADMIN);
        assertThat(memberRepository
                        .findById(partnerMember.getId())
                        .orElseThrow()
                        .getDeletedAt())
                .isNull();
    }

    @Test
    @DisplayName("백오피스 학생회 삭제 대상이 백오피스 계정이면 NO_SUCH_ADMIN 예외가 발생하고 삭제되지 않는다")
    void deleteAdmin_BackofficeMember_ThrowsNoSuchAdmin() {
        Member backofficeMember = memberRepository.save(Member.builder()
                .role(UserRole.BACKOFFICE)
                .isActivated(ActivationStatus.ACTIVE)
                .isLocationTermAgreed(true)
                .isMarketingTermAgreed(false)
                .build());

        assertThatThrownBy(() -> backofficeAdminService.deleteAdmin(backofficeMember.getId()))
                .isInstanceOf(GeneralException.class)
                .extracting(ex -> ((GeneralException) ex).getCode())
                .isEqualTo(ErrorStatus.NO_SUCH_ADMIN);
        assertThat(memberRepository.findById(backofficeMember.getId())).isPresent();
    }

    private Paper createPaper(Admin admin, Partner partner, Store store, ActivationStatus status) {
        return paperRepository.save(Paper.builder()
                .admin(admin)
                .partner(partner)
                .store(store)
                .isActivated(status)
                .partnershipPeriodStart(LocalDate.now().minusDays(1))
                .partnershipPeriodEnd(LocalDate.now().plusDays(30))
                .build());
    }

    private Member createAdminMember() {
        Member member = memberRepository.save(Member.builder()
                .role(UserRole.ADMIN)
                .isActivated(ActivationStatus.ACTIVE)
                .isLocationTermAgreed(true)
                .isMarketingTermAgreed(false)
                .build());

        adminRepository.save(Admin.builder()
                .member(member)
                .name("Test Admin")
                .phoneNum(String.format("010%08d", ++phoneSeq))
                .isPhoneVerified(true)
                .officeAddress("Seoul")
                .university(University.SSU)
                .latitude(37.0)
                .longitude(127.0)
                .build());
        return memberRepository.save(member);
    }

    private Admin adminOf(Member member) {
        return adminRepository.findById(member.getId()).orElseThrow();
    }

    private Paper createPaper(Partner partner, Store store, ActivationStatus status) {
        return paperRepository.save(Paper.builder()
                .partner(partner)
                .store(store)
                .isActivated(status)
                .partnershipPeriodStart(LocalDate.now().minusDays(1))
                .partnershipPeriodEnd(LocalDate.now().plusDays(30))
                .build());
    }

    private Paper findPaper(Long paperId) {
        return paperRepository.findById(paperId).orElseThrow();
    }

    private Member createPartnerMember(ActivationStatus status) {
        Member member = memberRepository.save(Member.builder()
                .role(UserRole.PARTNER)
                .isActivated(status)
                .isLocationTermAgreed(true)
                .isMarketingTermAgreed(false)
                .build());

        Partner partner = partnerRepository.save(Partner.builder()
                .member(member)
                .name("Test Partner")
                .phoneNum(String.format("010%08d", ++phoneSeq))
                .isPhoneVerified(true)
                .address("Seoul")
                .detailAddress("Detail")
                .licenseUrl("partners/1/license.png")
                .latitude(37.0)
                .longitude(127.0)
                .build());

        createStore(partner);

        return memberRepository.save(member);
    }

    private Store createStore(Partner partner) {
        return storeRepository.save(Store.builder()
                .partner(partner)
                .rate(0)
                .isActivate(ActivationStatus.SUSPEND)
                .name("Test Store")
                .address("Seoul")
                .detailAddress("Detail")
                .latitude(37.0)
                .longitude(127.0)
                .build());
    }
}
