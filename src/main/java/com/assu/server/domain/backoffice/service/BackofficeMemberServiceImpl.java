package com.assu.server.domain.backoffice.service;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.auth.service.WithdrawalService;
import com.assu.server.domain.backoffice.dto.BackofficeDocumentUrlResponseDTO;
import com.assu.server.domain.backoffice.dto.BackofficeMemberDetailDTO;
import com.assu.server.domain.backoffice.dto.BackofficeMemberSummaryDTO;
import com.assu.server.domain.backoffice.dto.BackofficeProfileImageResponseDTO;
import com.assu.server.domain.backoffice.repository.MemberProfileRepository;
import com.assu.server.domain.backoffice.repository.MemberProfileRow;
import com.assu.server.domain.common.dto.PageResponseDTO;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.domain.member.service.ProfileImageService;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.GeneralException;
import com.assu.server.infra.discord.DiscordNotifier;
import com.assu.server.infra.s3.AmazonS3Manager;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class BackofficeMemberServiceImpl implements BackofficeMemberService {

    private final MemberRepository memberRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final PartnerRepository partnerRepository;
    private final AdminRepository adminRepository;
    private final StoreRepository storeRepository;
    private final WithdrawalService withdrawalService;
    private final AmazonS3Manager amazonS3Manager;
    private final ProfileImageService profileImageService;
    private final DiscordNotifier discordNotifier;

    @Override
    @Transactional(readOnly = true)
    public PageResponseDTO<BackofficeMemberSummaryDTO> listMembers(
            UserRole role, ActivationStatus status, Boolean deleted, Pageable pageable) {
        Page<MemberProfileRow> page = memberProfileRepository.searchMemberSummaries(role, status, deleted, pageable);
        return PageResponseDTO.of(page.map(this::toSummary));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponseDTO<BackofficeMemberSummaryDTO> listDeletedMembers(Pageable pageable) {
        return listMembers(null, null, true, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public BackofficeMemberDetailDTO getMemberDetail(Long memberId) {
        return toMemberDetail(findMemberWithRoleProfile(memberId));
    }

    @Override
    public BackofficeMemberSummaryDTO approveMember(Long memberId) {
        MemberProfileRow row = findMemberWithRoleProfile(memberId);
        Member member = row.member();
        assertApprovalTarget(member);
        assertApprovable(member);

        member.changeActivationStatus(ActivationStatus.ACTIVE);
        LocalDateTime now = LocalDateTime.now();

        if (member.getRole() == UserRole.PARTNER) {
            Partner partner = row.partner();
            partner.verifyLicense(now);
            activatePartnerStore(partner);
        } else {
            Admin admin = row.admin();
            admin.verifySign(now);
        }

        String roleLabel = member.getRole() == UserRole.PARTNER ? "제휴업체" : "학생회";
        runAfterCommit(() -> discordNotifier.send("✅ " + roleLabel + " 회원가입이 승인되었습니다."));

        return toSummary(row);
    }

    @Override
    public BackofficeMemberSummaryDTO rejectMember(Long memberId) {
        MemberProfileRow row = findMemberWithRoleProfile(memberId);
        Member member = row.member();
        assertApprovalTarget(member);
        assertPendingApproval(member);

        member.changeActivationStatus(ActivationStatus.INACTIVE);

        String roleLabel = member.getRole() == UserRole.PARTNER ? "제휴업체" : "학생회";
        runAfterCommit(() -> discordNotifier.send("❌ " + roleLabel + " 회원가입이 거절되었습니다."));

        return toSummary(row);
    }

    @Override
    public void forceWithdrawMember(Long memberId) {
        Member member =
                memberRepository.findById(memberId).orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_MEMBER));
        if (member.getRole() == UserRole.BACKOFFICE) {
            throw new GeneralException(ErrorStatus.CANNOT_WITHDRAW_BACKOFFICE_MEMBER);
        }
        withdrawalService.withdrawMember(member);
    }

    @Override
    public BackofficeMemberSummaryDTO restoreMember(Long memberId) {
        Member member =
                memberRepository.findById(memberId).orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_MEMBER));
        assertNotBackofficeOperator(member);

        if (!member.isWithdrawn()) {
            throw new GeneralException(ErrorStatus.MEMBER_NOT_DELETED);
        }

        withdrawalService.restoreMember(member);
        return toSummary(findMemberWithRoleProfile(memberId));
    }

    @Override
    @Transactional(readOnly = true)
    public BackofficeDocumentUrlResponseDTO getPartnerLicenseUrl(Long memberId) {
        Partner partner = findPartner(memberId);
        if (partner.getLicenseUrl() == null || partner.getLicenseUrl().isBlank()) {
            throw new GeneralException(ErrorStatus.LICENSE_NOT_FOUND);
        }
        String url = amazonS3Manager.generatePresignedUrl(partner.getLicenseUrl());
        if (url == null || url.isBlank()) {
            throw new GeneralException(ErrorStatus.LICENSE_NOT_FOUND);
        }
        return BackofficeDocumentUrlResponseDTO.of(url);
    }

    @Override
    public BackofficeMemberSummaryDTO verifyPartnerLicense(Long memberId) {
        MemberProfileRow row = findMemberWithRoleProfile(memberId);
        if (row.member().getRole() != UserRole.PARTNER) {
            throw new GeneralException(ErrorStatus.NO_SUCH_PARTNER);
        }
        Partner partner = row.partner();

        if (partner.getLicenseUrl() == null || partner.getLicenseUrl().isBlank()) {
            throw new GeneralException(ErrorStatus.LICENSE_NOT_FOUND);
        }

        partner.verifyLicense(LocalDateTime.now());
        return toSummary(row);
    }

    @Override
    @Transactional(readOnly = true)
    public BackofficeDocumentUrlResponseDTO getAdminSignImageUrl(Long memberId) {
        Admin admin = findAdmin(memberId);
        if (admin.getSignImageUrl() == null || admin.getSignImageUrl().isBlank()) {
            throw new GeneralException(ErrorStatus.SIGN_IMAGE_NOT_FOUND);
        }
        String url = amazonS3Manager.generatePresignedUrl(admin.getSignImageUrl());
        if (url == null || url.isBlank()) {
            throw new GeneralException(ErrorStatus.SIGN_IMAGE_NOT_FOUND);
        }
        return BackofficeDocumentUrlResponseDTO.of(url);
    }

    @Override
    public BackofficeProfileImageResponseDTO updatePartnerProfileImage(Long memberId, MultipartFile image) {
        Partner partner = findPartner(memberId);
        String key = profileImageService.updateProfileImage(partner.getId(), image);
        return BackofficeProfileImageResponseDTO.of(amazonS3Manager.generatePresignedUrl(key));
    }

    @Override
    public void deletePartnerProfileImage(Long memberId) {
        Partner partner = findPartner(memberId);
        profileImageService.deleteProfileImage(partner.getId());
    }

    // 역할에 맞는 프로필이 없으면 존재하지 않는 회원으로 본다
    private MemberProfileRow findMemberWithRoleProfile(Long memberId) {
        MemberProfileRow row = memberProfileRepository
                .findByMemberId(memberId)
                .orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_MEMBER));
        assertNotBackofficeOperator(row.member());

        boolean hasRoleProfile = switch (row.member().getRole()) {
            case STUDENT -> row.student() != null && row.ssuAuth() != null;
            case ADMIN -> row.admin() != null;
            case PARTNER -> row.partner() != null;
            case BACKOFFICE -> false;
        };
        if (!hasRoleProfile) {
            throw new GeneralException(ErrorStatus.NO_SUCH_MEMBER);
        }
        return row;
    }

    private BackofficeMemberDetailDTO toMemberDetail(MemberProfileRow row) {
        return switch (row.member().getRole()) {
            case STUDENT -> BackofficeMemberDetailDTO.fromStudent(row.member(), row.student(), row.studentNumber());
            case ADMIN -> BackofficeMemberDetailDTO.fromAdmin(row.member(), row.admin(), row.email());
            case PARTNER ->
                BackofficeMemberDetailDTO.fromPartner(
                        row.member(), row.partner(), row.email(), resolveProfileImageUrl(row.member()), row.storeId());
            case BACKOFFICE -> throw new GeneralException(ErrorStatus.NO_SUCH_MEMBER);
        };
    }

    private BackofficeMemberSummaryDTO toSummary(MemberProfileRow row) {
        return BackofficeMemberSummaryDTO.of(
                row.member(),
                row.resolveName(),
                row.email(),
                row.studentNumber(),
                row.partner(),
                row.admin(),
                row.storeId());
    }

    private String resolveProfileImageUrl(Member member) {
        String key = member.getProfileUrl();
        if (key == null || key.isBlank()) {
            return null;
        }
        return amazonS3Manager.generatePresignedUrl(key);
    }

    private Partner findPartner(Long memberId) {
        return partnerRepository
                .findById(memberId)
                .orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_PARTNER));
    }

    private Admin findAdmin(Long memberId) {
        return adminRepository.findById(memberId).orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_ADMIN));
    }

    private void assertNotBackofficeOperator(Member member) {
        if (member.getRole() == UserRole.BACKOFFICE) {
            throw new GeneralException(ErrorStatus.NO_SUCH_MEMBER);
        }
    }

    private void assertApprovalTarget(Member member) {
        if (member.getRole() != UserRole.ADMIN && member.getRole() != UserRole.PARTNER) {
            throw new GeneralException(ErrorStatus.MEMBER_APPROVAL_NOT_SUPPORTED);
        }
        if (member.isWithdrawn()) {
            throw new GeneralException(ErrorStatus.MEMBER_ALREADY_WITHDRAWN);
        }
    }

    private void assertPendingApproval(Member member) {
        if (member.getIsActivated() != ActivationStatus.SUSPEND) {
            throw new GeneralException(ErrorStatus.MEMBER_NOT_PENDING_APPROVAL);
        }
    }

    // 승인은 대기(SUSPEND)뿐 아니라 거절(INACTIVE)된 회원의 재승인도 허용한다
    private void assertApprovable(Member member) {
        if (member.getIsActivated() == ActivationStatus.ACTIVE) {
            throw new GeneralException(ErrorStatus.MEMBER_NOT_PENDING_APPROVAL);
        }
    }

    private void runAfterCommit(Runnable task) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            task.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                task.run();
            }
        });
    }

    private void activatePartnerStore(Partner partner) {
        Store store = storeRepository.findByPartner(partner).orElseThrow(() -> {
            log.error("파트너 승인 실패: 연결된 스토어가 없습니다. partnerId={}", partner.getId());
            return new GeneralException(ErrorStatus.PARTNER_STORE_NOT_FOUND);
        });
        store.changeStatus(ActivationStatus.ACTIVE);
        log.info("파트너 스토어 활성화: partnerId={}, storeId={}", partner.getId(), store.getId());
    }
}
