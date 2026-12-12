package com.assu.server.domain.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.admin.entity.StudentAdmin;
import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.admin.repository.StudentAdminRepository;
import com.assu.server.domain.auth.security.jwt.JwtUtil;
import com.assu.server.domain.backoffice.service.BackofficeAdminService;
import com.assu.server.domain.certification.entity.AssociateCertification;
import com.assu.server.domain.certification.repository.AssociateCertificationRepository;
import com.assu.server.domain.chat.entity.ChattingRoom;
import com.assu.server.domain.chat.entity.Message;
import com.assu.server.domain.chat.entity.enums.MessageType;
import com.assu.server.domain.chat.repository.ChatRepository;
import com.assu.server.domain.chat.repository.MessageRepository;
import com.assu.server.domain.common.entity.enums.University;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.deviceToken.entity.DeviceToken;
import com.assu.server.domain.deviceToken.repository.DeviceTokenRepository;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.domain.partnership.entity.Goods;
import com.assu.server.domain.partnership.entity.Paper;
import com.assu.server.domain.partnership.entity.PaperContent;
import com.assu.server.domain.partnership.repository.GoodsRepository;
import com.assu.server.domain.partnership.repository.PaperContentRepository;
import com.assu.server.domain.partnership.repository.PaperRepository;
import com.assu.server.domain.partnership.service.PaperQueryService;
import com.assu.server.domain.report.service.ReportMemberEventListener;
import com.assu.server.domain.review.entity.Review;
import com.assu.server.domain.review.repository.ReviewRepository;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.domain.student.entity.PartnershipUsage;
import com.assu.server.domain.student.entity.Student;
import com.assu.server.domain.student.entity.UserPaper;
import com.assu.server.domain.student.repository.PartnershipUsageRepository;
import com.assu.server.domain.student.repository.StudentRepository;
import com.assu.server.domain.student.repository.UserPaperRepository;
import com.assu.server.domain.suggestion.entity.Suggestion;
import com.assu.server.domain.suggestion.repository.SuggestionRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.GeneralException;
import com.assu.server.infra.s3.AmazonS3Manager;
import com.assu.server.infra.s3.ImageCdnManager;
import com.assu.server.support.CommonMockConfig;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@ActiveProfiles("test")
@Import(CommonMockConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class MemberHardDeleteIntegrationTest {

    @Autowired
    private MemberHardDeleteService memberHardDeleteService;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private PartnerRepository partnerRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private PaperRepository paperRepository;

    @Autowired
    private PaperContentRepository paperContentRepository;

    @Autowired
    private GoodsRepository goodsRepository;

    @Autowired
    private UserPaperRepository userPaperRepository;

    @Autowired
    private ChatRepository chatRepository;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private AssociateCertificationRepository associateCertificationRepository;

    @Autowired
    private StudentAdminRepository studentAdminRepository;

    @Autowired
    private SuggestionRepository suggestionRepository;

    @Autowired
    private DeviceTokenRepository deviceTokenRepository;

    @Autowired
    private BackofficeAdminService backofficeAdminService;

    @Autowired
    private WithdrawalService withdrawalService;

    @Autowired
    private PaperQueryService paperQueryService;

    @Autowired
    private PartnershipUsageRepository partnershipUsageRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoSpyBean
    private JwtUtil jwtUtil;

    @MockitoSpyBean
    private ReportMemberEventListener reportMemberEventListener;

    @MockitoBean
    private AmazonS3Manager amazonS3Manager;

    @MockitoBean
    private ImageCdnManager imageCdnManager;

    private final List<Long> reviewIds = new ArrayList<>();
    private final List<Long> certificationIds = new ArrayList<>();
    private final List<Long> paperIds = new ArrayList<>();
    private final List<Long> contentIds = new ArrayList<>();
    private final List<Long> goodsIds = new ArrayList<>();
    private final List<Long> userPaperIds = new ArrayList<>();
    private final List<Long> roomIds = new ArrayList<>();
    private final List<Long> messageIds = new ArrayList<>();
    private final List<Long> storeIds = new ArrayList<>();
    private final List<Long> memberIds = new ArrayList<>();
    private final List<Long> usageIds = new ArrayList<>();

    private int phoneSeq;

    @AfterEach
    void cleanUp() {
        partnershipUsageRepository.deleteAllById(usageIds);
        userPaperRepository.deleteAllById(userPaperRepository.findAllById(userPaperIds).stream()
                .map(UserPaper::getId)
                .toList());
        goodsRepository.deleteAllById(
                goodsRepository.findAllById(goodsIds).stream().map(Goods::getId).toList());
        paperContentRepository.deleteAllById(paperContentRepository.findAllById(contentIds).stream()
                .map(PaperContent::getId)
                .toList());
        paperRepository.deleteAllById(
                paperRepository.findAllById(paperIds).stream().map(Paper::getId).toList());
        messageRepository.deleteAllById(messageRepository.findAllById(messageIds).stream()
                .map(Message::getId)
                .toList());
        chatRepository.deleteAllById(chatRepository.findAllById(roomIds).stream()
                .map(ChattingRoom::getId)
                .toList());
        reviewRepository.deleteAllById(reviewRepository.findAllById(reviewIds).stream()
                .map(Review::getId)
                .toList());
        associateCertificationRepository.deleteAllById(
                associateCertificationRepository.findAllById(certificationIds).stream()
                        .map(AssociateCertification::getId)
                        .toList());
        storeRepository.deleteAllById(
                storeRepository.findAllById(storeIds).stream().map(Store::getId).toList());
        studentRepository.deleteAllById(studentRepository.findAllById(memberIds).stream()
                .map(Student::getId)
                .toList());
        adminRepository.deleteAllById(adminRepository.findAllById(memberIds).stream()
                .map(Admin::getId)
                .toList());
        partnerRepository.deleteAllById(partnerRepository.findAllById(memberIds).stream()
                .map(Partner::getId)
                .toList());
        memberRepository.deleteAllById(memberRepository.findAllById(memberIds).stream()
                .map(Member::getId)
                .toList());
    }

    @Test
    void hardDeleteMember_whenWithdrawnPartnerOwnsRelatedData_thenDeletesPartnershipsAndUnlinksKeptData() {
        // given
        LocalDateTime withdrawnAt = LocalDateTime.now().minusMonths(2);
        Fixture fixture = new TransactionTemplate(transactionManager).execute(status -> {
            Member partnerMember = createPartnerMember(withdrawnAt);
            Partner partner = partnerOf(partnerMember);
            Store store = createStore(partner);
            Member adminMember = createAdminMember(null);
            Admin admin = adminOf(adminMember);
            Student student = studentOf(createStudentMember());

            Paper partnerPaper = createPaper(admin, partner, store, "contracts/partner-paper.pdf");
            Paper storeManualPaper = createPaper(admin, null, store, "contracts/store-manual-paper.pdf");
            Paper partnerOnlyPaper = createPaper(admin, partner, null, null);
            Paper unrelatedPaper = createPaper(admin, null, createStore(null), "contracts/unrelated.pdf");

            PaperContent partnerContent = createContentWithGoods(partnerPaper);
            PaperContent manualContent = createContentWithGoods(storeManualPaper);
            createContentWithGoods(partnerOnlyPaper);
            PaperContent unrelatedContent = createContentWithGoods(unrelatedPaper);
            createUserPaper(student, partnerPaper, partnerContent);
            createUserPaper(student, storeManualPaper, manualContent);
            UserPaper unrelatedUserPaper = createUserPaper(student, unrelatedPaper, unrelatedContent);

            ChattingRoom room = createRoomWithMessages(admin, partner);
            Review review = createReview(student, partner, store);
            AssociateCertification certification = createCertification(student, partner, store);

            return new Fixture(
                    partnerMember.getId(),
                    store.getId(),
                    List.of(partnerPaper.getId(), storeManualPaper.getId(), partnerOnlyPaper.getId()),
                    unrelatedPaper.getId(),
                    unrelatedUserPaper.getId(),
                    room.getId(),
                    review.getId(),
                    certification.getId(),
                    null);
        });

        // when
        boolean deleted = memberHardDeleteService.hardDeleteMember(
                fixture.memberId(), LocalDateTime.now().minusMonths(1));

        // then
        assertThat(deleted).isTrue();
        assertThat(memberRepository.findById(fixture.memberId())).isEmpty();
        assertThat(partnerRepository.findById(fixture.memberId())).isEmpty();

        assertThat(paperRepository.findAllById(fixture.deletedPaperIds())).isEmpty();
        assertThat(paperContentRepository.findByPaperIdInOrderByIdAsc(fixture.deletedPaperIds()))
                .isEmpty();
        assertThat(paperRepository.findById(fixture.keptPaperId())).isPresent();
        assertThat(userPaperRepository.findById(fixture.keptUserPaperId())).isPresent();
        assertThat(userPaperRepository.findAllById(userPaperIds)).hasSize(1);
        assertThat(goodsRepository.findAllById(goodsIds)).hasSize(1);

        assertThat(chatRepository.findById(fixture.roomId())).isEmpty();
        assertThat(messageRepository.findAllById(messageIds)).isEmpty();

        Store keptStore = storeRepository.findById(fixture.storeId()).orElseThrow();
        assertThat(keptStore.getPartner()).isNull();
        assertThat(keptStore.getIsActivate()).isEqualTo(ActivationStatus.INACTIVE);

        Review keptReview = reviewRepository.findById(fixture.reviewId()).orElseThrow();
        assertThat(keptReview.getPartner()).isNull();
        assertThat(keptReview.getStore()).isNotNull();

        AssociateCertification keptCertification = associateCertificationRepository
                .findById(fixture.certificationId())
                .orElseThrow();
        assertThat(keptCertification.getPartner()).isNull();

        verify(amazonS3Manager).deleteFile("contracts/partner-paper.pdf");
        verify(amazonS3Manager).deleteFile("contracts/store-manual-paper.pdf");
        verify(amazonS3Manager).deleteFile("partners/license.png");
        verify(amazonS3Manager, never()).deleteFile("contracts/unrelated.pdf");
    }

    @Test
    void hardDeleteMember_whenWithdrawnAdminOwnsRelatedData_thenDeletesPartnershipsChatsAndMappings() {
        // given
        LocalDateTime withdrawnAt = LocalDateTime.now().minusMonths(2);
        Fixture fixture = new TransactionTemplate(transactionManager).execute(status -> {
            Member adminMember = createAdminMember(withdrawnAt);
            Admin admin = adminOf(adminMember);
            Member partnerMember = createPartnerMember(null);
            Partner partner = partnerOf(partnerMember);
            Store store = createStore(partner);
            Student student = studentOf(createStudentMember());

            Paper adminPaper = createPaper(admin, partner, store, "contracts/admin-paper.pdf");
            PaperContent adminContent = createContentWithGoods(adminPaper);
            createUserPaper(student, adminPaper, adminContent);
            Paper otherAdminPaper = createPaper(adminOf(createAdminMember(null)), partner, store, null);
            UserPaper otherUserPaper =
                    createUserPaper(student, otherAdminPaper, createContentWithGoods(otherAdminPaper));

            ChattingRoom room = createRoomWithMessages(admin, partner);
            studentAdminRepository.save(StudentAdmin.builder()
                    .studentId(student.getId())
                    .admin(admin)
                    .build());
            Suggestion suggestion = suggestionRepository.save(Suggestion.builder()
                    .admin(admin)
                    .student(student)
                    .storeName("숭실카페")
                    .content("제휴 요청")
                    .build());

            return new Fixture(
                    adminMember.getId(),
                    store.getId(),
                    List.of(adminPaper.getId()),
                    otherAdminPaper.getId(),
                    otherUserPaper.getId(),
                    room.getId(),
                    null,
                    null,
                    suggestion.getId());
        });

        // when
        boolean deleted = memberHardDeleteService.hardDeleteMember(
                fixture.memberId(), LocalDateTime.now().minusMonths(1));

        // then
        assertThat(deleted).isTrue();
        assertThat(memberRepository.findById(fixture.memberId())).isEmpty();
        assertThat(adminRepository.findById(fixture.memberId())).isEmpty();

        assertThat(paperRepository.findAllById(fixture.deletedPaperIds())).isEmpty();
        assertThat(paperContentRepository.findByPaperIdInOrderByIdAsc(fixture.deletedPaperIds()))
                .isEmpty();
        assertThat(paperRepository.findById(fixture.keptPaperId())).isPresent();
        assertThat(userPaperRepository.findAllById(userPaperIds))
                .extracting(UserPaper::getId)
                .containsExactly(fixture.keptUserPaperId());
        assertThat(goodsRepository.findAllById(goodsIds)).hasSize(1);

        assertThat(chatRepository.findById(fixture.roomId())).isEmpty();
        assertThat(messageRepository.findAllById(messageIds)).isEmpty();
        assertThat(studentAdminRepository.countAllByAdminId(fixture.memberId())).isZero();
        assertThat(suggestionRepository.findById(fixture.suggestionId())).isEmpty();

        Store untouchedStore = storeRepository.findById(fixture.storeId()).orElseThrow();
        assertThat(untouchedStore.getIsActivate()).isEqualTo(ActivationStatus.ACTIVE);

        verify(amazonS3Manager).deleteFile("contracts/admin-paper.pdf");
    }

    @Test
    void deleteAdmin_whenAdminOwnsRelatedData_thenWithdrawsAndHardDeletesImmediately() {
        // given
        Fixture fixture = new TransactionTemplate(transactionManager).execute(status -> {
            Member adminMember = createAdminMember(null);
            Admin admin = adminOf(adminMember);
            Member partnerMember = createPartnerMember(null);
            Partner partner = partnerOf(partnerMember);
            Store store = createStore(partner);
            Student student = studentOf(createStudentMember());

            Paper adminPaper = createPaper(admin, partner, store, "contracts/backoffice-deleted.pdf");
            createUserPaper(student, adminPaper, createContentWithGoods(adminPaper));
            ChattingRoom room = createRoomWithMessages(admin, partner);
            studentAdminRepository.save(StudentAdmin.builder()
                    .studentId(student.getId())
                    .admin(admin)
                    .build());
            Suggestion suggestion = suggestionRepository.save(Suggestion.builder()
                    .admin(admin)
                    .student(student)
                    .storeName("숭실카페")
                    .content("제휴 요청")
                    .build());
            deviceTokenRepository.save(DeviceToken.builder()
                    .member(adminMember)
                    .token("admin-device-token")
                    .active(true)
                    .build());

            return new Fixture(
                    adminMember.getId(),
                    store.getId(),
                    List.of(adminPaper.getId()),
                    null,
                    null,
                    room.getId(),
                    null,
                    null,
                    suggestion.getId());
        });

        // when
        backofficeAdminService.deleteAdmin(fixture.memberId());

        // then
        assertThat(memberRepository.findById(fixture.memberId())).isEmpty();
        assertThat(adminRepository.findById(fixture.memberId())).isEmpty();
        assertThat(paperRepository.findAllById(fixture.deletedPaperIds())).isEmpty();
        assertThat(paperContentRepository.findAllById(contentIds)).isEmpty();
        assertThat(goodsRepository.findAllById(goodsIds)).isEmpty();
        assertThat(userPaperRepository.findAllById(userPaperIds)).isEmpty();
        assertThat(chatRepository.findById(fixture.roomId())).isEmpty();
        assertThat(messageRepository.findAllById(messageIds)).isEmpty();
        assertThat(studentAdminRepository.countAllByAdminId(fixture.memberId())).isZero();
        assertThat(suggestionRepository.findById(fixture.suggestionId())).isEmpty();
        assertThat(deviceTokenRepository.findAllByMemberIdAndActiveTrue(fixture.memberId()))
                .isEmpty();
        assertThat(storeRepository.findById(fixture.storeId())).isPresent();

        verify(jwtUtil).removeAllRefreshTokens(fixture.memberId());
        verify(jwtUtil).revokeAllAccessTokensSince(fixture.memberId());
        verify(amazonS3Manager).deleteFile("contracts/backoffice-deleted.pdf");
    }

    @Test
    void restoreMember_whenAdminPaperExpiredDuringWithdrawal_thenKeepsExpiredPaperInactive() {
        // given
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Long[] ids = tx.execute(status -> {
            Member adminMember = createAdminMember(LocalDateTime.now().minusDays(3));
            Member partnerMember = createPartnerMember(null);
            Store store = createStore(partnerOf(partnerMember));
            Paper validPaper = createPaper(adminOf(adminMember), partnerOf(partnerMember), store, null);
            Paper expiredPaper = paperRepository.save(Paper.builder()
                    .admin(adminOf(adminMember))
                    .partner(partnerOf(partnerMember))
                    .store(store)
                    .isActivated(ActivationStatus.INACTIVE)
                    .statusBeforeWithdrawal(ActivationStatus.ACTIVE)
                    .partnershipPeriodStart(LocalDate.now().minusDays(30))
                    .partnershipPeriodEnd(LocalDate.now().minusDays(1))
                    .build());
            paperIds.add(expiredPaper.getId());
            return new Long[] {adminMember.getId(), validPaper.getId(), expiredPaper.getId()};
        });
        paperQueryService.updatePaperStatus();

        // when
        tx.executeWithoutResult(status -> withdrawalService.restoreMember(
                memberRepository.findById(ids[0]).orElseThrow()));

        // then
        Paper validPaper = paperRepository.findById(ids[1]).orElseThrow();
        Paper expiredPaper = paperRepository.findById(ids[2]).orElseThrow();
        assertThat(validPaper.getIsActivated()).isEqualTo(ActivationStatus.ACTIVE);
        assertThat(validPaper.getStatusBeforeWithdrawal()).isNull();
        assertThat(expiredPaper.getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);
        assertThat(expiredPaper.getStatusBeforeWithdrawal()).isNull();
    }

    @Test
    void hardDeleteImmediately_whenAdminPaperHasUsageHistory_thenKeepsPaperDetachedFromAdmin() {
        // given
        Long[] ids = new TransactionTemplate(transactionManager).execute(status -> {
            Member adminMember = createAdminMember(LocalDateTime.now().minusDays(1));
            Member partnerMember = createPartnerMember(null);
            Store store = createStore(partnerOf(partnerMember));
            Student student = studentOf(createStudentMember());

            Paper usedPaper = createPaper(adminOf(adminMember), partnerOf(partnerMember), store, "contracts/used.pdf");
            PaperContent usedContent = createContentWithGoods(usedPaper);
            Paper unusedPaper = createPaper(adminOf(adminMember), partnerOf(partnerMember), store, null);
            createContentWithGoods(unusedPaper);

            PartnershipUsage usage = partnershipUsageRepository.save(PartnershipUsage.builder()
                    .student(student)
                    .place("숭실카페")
                    .date(LocalDate.now())
                    .partnershipContent("음료 10% 할인")
                    .isReviewed(false)
                    .paperId(usedPaper.getId())
                    .contentId(usedContent.getId())
                    .build());
            usageIds.add(usage.getId());
            return new Long[] {
                adminMember.getId(), usedPaper.getId(), usedContent.getId(), unusedPaper.getId(), store.getId()
            };
        });

        // when
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> memberHardDeleteService.hardDeleteImmediately(ids[0]));

        // then
        Paper keptPaper = paperRepository.findById(ids[1]).orElseThrow();
        assertThat(keptPaper.getAdmin()).isNull();
        assertThat(keptPaper.getStore().getId()).isEqualTo(ids[4]);
        assertThat(keptPaper.getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);
        assertThat(keptPaper.getContractImageKey()).isNull();
        assertThat(paperContentRepository.findById(ids[2])).isPresent();
        assertThat(paperRepository.findById(ids[3])).isEmpty();
        assertThat(memberRepository.findById(ids[0])).isEmpty();
        verify(amazonS3Manager).deleteFile("contracts/used.pdf");
    }

    @Test
    void hardDeleteImmediately_whenPartnerPaperHasUsageHistory_thenKeepsPaperAndHidesUsageFromUnreviewedList() {
        // given
        Long[] ids = new TransactionTemplate(transactionManager).execute(status -> {
            Member partnerMember = createPartnerMember(LocalDateTime.now().minusDays(1));
            Store store = createStore(partnerOf(partnerMember));
            Student student = studentOf(createStudentMember());
            Paper usedPaper = createPaper(adminOf(createAdminMember(null)), partnerOf(partnerMember), store, null);
            PaperContent usedContent = createContentWithGoods(usedPaper);

            PartnershipUsage usage = partnershipUsageRepository.save(PartnershipUsage.builder()
                    .student(student)
                    .place("숭실카페")
                    .date(LocalDate.now())
                    .partnershipContent("음료 10% 할인")
                    .isReviewed(false)
                    .paperId(usedPaper.getId())
                    .contentId(usedContent.getId())
                    .build());
            usageIds.add(usage.getId());
            return new Long[] {partnerMember.getId(), usedPaper.getId(), student.getId(), store.getId()};
        });
        assertThat(partnershipUsageRepository.findByUnreviewedUsage(ids[2], PageRequest.of(0, 10)))
                .hasSize(1);

        // when
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> memberHardDeleteService.hardDeleteImmediately(ids[0]));

        // then
        Paper keptPaper = paperRepository.findById(ids[1]).orElseThrow();
        assertThat(keptPaper.getPartner()).isNull();
        assertThat(keptPaper.getStore().getId()).isEqualTo(ids[3]);
        assertThat(keptPaper.getIsActivated()).isEqualTo(ActivationStatus.INACTIVE);
        assertThat(partnershipUsageRepository.findByUnreviewedUsage(ids[2], PageRequest.of(0, 10)))
                .isEmpty();
    }

    @Test
    void hardDeleteMember_whenWithdrawnStudentOwnsRelatedData_thenAnonymizesHistoryAndDeletesProfile() {
        // given
        LocalDateTime withdrawnAt = LocalDateTime.now().minusMonths(2);
        Fixture fixture = new TransactionTemplate(transactionManager).execute(status -> {
            Member studentMember = createStudentMember(withdrawnAt);
            Student student = studentOf(studentMember);
            Admin admin = adminOf(createAdminMember(null));
            Partner partner = partnerOf(createPartnerMember(null));
            Store store = createStore(partner);

            Paper paper = createPaper(admin, partner, store, null);
            createUserPaper(student, paper, createContentWithGoods(paper));
            Review review = createReview(student, partner, store);
            AssociateCertification certification = createCertification(student, partner, store);
            Suggestion suggestion = suggestionRepository.save(Suggestion.builder()
                    .admin(admin)
                    .student(student)
                    .storeName("숭실카페")
                    .content("제휴 요청")
                    .build());

            return new Fixture(
                    studentMember.getId(),
                    store.getId(),
                    List.of(),
                    paper.getId(),
                    null,
                    null,
                    review.getId(),
                    certification.getId(),
                    suggestion.getId());
        });

        // when
        boolean deleted = memberHardDeleteService.hardDeleteMember(
                fixture.memberId(), LocalDateTime.now().minusMonths(1));

        // then
        assertThat(deleted).isTrue();
        assertThat(memberRepository.findById(fixture.memberId())).isEmpty();
        assertThat(studentRepository.findById(fixture.memberId())).isEmpty();
        assertThat(userPaperRepository.findAllById(userPaperIds)).isEmpty();
        assertThat(suggestionRepository.findById(fixture.suggestionId())).isEmpty();
        assertThat(paperRepository.findById(fixture.keptPaperId())).isPresent();

        Review keptReview = reviewRepository.findById(fixture.reviewId()).orElseThrow();
        assertThat(keptReview.getStudent()).isNull();
        assertThat(keptReview.getPartner()).isNotNull();

        AssociateCertification keptCertification = associateCertificationRepository
                .findById(fixture.certificationId())
                .orElseThrow();
        assertThat(keptCertification.getStudent()).isNull();
    }

    @Test
    void hardDeleteMember_whenRelatedDomainListenerFails_thenRollsBackWholeDeletion() {
        // given
        LocalDateTime withdrawnAt = LocalDateTime.now().minusMonths(2);
        Fixture fixture = new TransactionTemplate(transactionManager).execute(status -> {
            Member partnerMember = createPartnerMember(withdrawnAt);
            Partner partner = partnerOf(partnerMember);
            Store store = createStore(partner);
            Admin admin = adminOf(createAdminMember(null));
            Paper paper = createPaper(admin, partner, store, "contracts/rollback-paper.pdf");
            createContentWithGoods(paper);
            ChattingRoom room = createRoomWithMessages(admin, partner);

            return new Fixture(
                    partnerMember.getId(),
                    store.getId(),
                    List.of(paper.getId()),
                    null,
                    null,
                    room.getId(),
                    null,
                    null,
                    null);
        });
        ReportMemberEventListener listenerSpy = AopTestUtils.getUltimateTargetObject(reportMemberEventListener);
        doThrow(new GeneralException(ErrorStatus._INTERNAL_SERVER_ERROR))
                .when(listenerSpy)
                .anonymizeReports(any());

        // when & then
        assertThatThrownBy(() -> memberHardDeleteService.hardDeleteMember(
                        fixture.memberId(), LocalDateTime.now().minusMonths(1)))
                .isInstanceOf(GeneralException.class);

        assertThat(memberRepository.findById(fixture.memberId())).isPresent();
        assertThat(partnerRepository.findById(fixture.memberId())).isPresent();
        assertThat(paperRepository.findAllById(fixture.deletedPaperIds())).hasSize(1);
        assertThat(chatRepository.findById(fixture.roomId())).isPresent();
        assertThat(messageRepository.findAllById(messageIds)).hasSize(2);
        Store store = storeRepository.findById(fixture.storeId()).orElseThrow();
        assertThat(store.getPartner()).isNotNull();
        verify(amazonS3Manager, never()).deleteFile(anyString());
    }

    private Member createStudentMember(LocalDateTime deletedAt) {
        Member member = saveMember(UserRole.STUDENT, deletedAt);
        studentRepository.save(Student.builder().member(member).build());
        return memberRepository.save(member);
    }

    private Member createStudentMember() {
        Member member = saveMember(UserRole.STUDENT, null);
        studentRepository.save(Student.builder().member(member).build());
        return memberRepository.save(member);
    }

    private Member createAdminMember(LocalDateTime deletedAt) {
        Member member = saveMember(UserRole.ADMIN, deletedAt);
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

    private Member createPartnerMember(LocalDateTime deletedAt) {
        Member member = saveMember(UserRole.PARTNER, deletedAt);
        partnerRepository.save(Partner.builder()
                .member(member)
                .name("Test Partner")
                .phoneNum(String.format("010%08d", ++phoneSeq))
                .isPhoneVerified(true)
                .address("Seoul")
                .detailAddress("Detail")
                .licenseUrl("partners/license.png")
                .latitude(37.0)
                .longitude(127.0)
                .build());
        return memberRepository.save(member);
    }

    private Student studentOf(Member member) {
        return studentRepository.findById(member.getId()).orElseThrow();
    }

    private Admin adminOf(Member member) {
        return adminRepository.findById(member.getId()).orElseThrow();
    }

    private Partner partnerOf(Member member) {
        return partnerRepository.findById(member.getId()).orElseThrow();
    }

    private Member saveMember(UserRole role, LocalDateTime deletedAt) {
        Member member = memberRepository.save(Member.builder()
                .role(role)
                .isActivated(ActivationStatus.ACTIVE)
                .isLocationTermAgreed(true)
                .isMarketingTermAgreed(false)
                .deletedAt(deletedAt)
                .build());
        memberIds.add(member.getId());
        return member;
    }

    private Store createStore(Partner partner) {
        Store store = storeRepository.save(Store.builder()
                .partner(partner)
                .rate(0)
                .isActivate(ActivationStatus.ACTIVE)
                .name("Test Store")
                .address("Seoul")
                .detailAddress("Detail")
                .latitude(37.0)
                .longitude(127.0)
                .build());
        storeIds.add(store.getId());
        return store;
    }

    private Paper createPaper(Admin admin, Partner partner, Store store, String contractImageKey) {
        Paper paper = paperRepository.save(Paper.builder()
                .admin(admin)
                .partner(partner)
                .store(store)
                .isActivated(ActivationStatus.INACTIVE)
                .statusBeforeWithdrawal(ActivationStatus.ACTIVE)
                .contractImageKey(contractImageKey)
                .partnershipPeriodStart(LocalDate.now().minusDays(1))
                .partnershipPeriodEnd(LocalDate.now().plusDays(30))
                .build());
        paperIds.add(paper.getId());
        return paper;
    }

    private PaperContent createContentWithGoods(Paper paper) {
        PaperContent content = paperContentRepository.save(PaperContent.builder()
                .paper(paper)
                .benefit("음료 10% 할인")
                .minPeople(1)
                .goods(new ArrayList<>())
                .build());
        contentIds.add(content.getId());
        Goods goods = goodsRepository.save(
                Goods.builder().content(content).belonging("아메리카노").build());
        goodsIds.add(goods.getId());
        return content;
    }

    private UserPaper createUserPaper(Student student, Paper paper, PaperContent content) {
        UserPaper userPaper = userPaperRepository.save(UserPaper.builder()
                .student(student)
                .paper(paper)
                .paperContent(content)
                .build());
        userPaperIds.add(userPaper.getId());
        return userPaper;
    }

    private ChattingRoom createRoomWithMessages(Admin admin, Partner partner) {
        ChattingRoom room = chatRepository.save(ChattingRoom.builder()
                .admin(admin)
                .partner(partner)
                .status(ActivationStatus.ACTIVE)
                .memberCount(2)
                .build());
        roomIds.add(room.getId());
        for (String text : List.of("안녕하세요", "제휴 문의드립니다")) {
            Message message = messageRepository.save(Message.builder()
                    .chattingRoom(room)
                    .sender(admin.getMember())
                    .receiver(partner.getMember())
                    .type(MessageType.TEXT)
                    .message(text)
                    .unreadCount(1)
                    .build());
            messageIds.add(message.getId());
        }
        return room;
    }

    private Review createReview(Student student, Partner partner, Store store) {
        Review review = reviewRepository.save(Review.builder()
                .student(student)
                .partner(partner)
                .store(store)
                .rate(5)
                .content("맛있어요")
                .build());
        reviewIds.add(review.getId());
        return review;
    }

    private AssociateCertification createCertification(Student student, Partner partner, Store store) {
        AssociateCertification certification = associateCertificationRepository.save(AssociateCertification.builder()
                .student(student)
                .partner(partner)
                .store(store)
                .isCertified(true)
                .peopleNumber(1)
                .tableNumber(3)
                .build());
        certificationIds.add(certification.getId());
        return certification;
    }

    private record Fixture(
            Long memberId,
            Long storeId,
            List<Long> deletedPaperIds,
            Long keptPaperId,
            Long keptUserPaperId,
            Long roomId,
            Long reviewId,
            Long certificationId,
            Long suggestionId) {}
}
