package com.assu.server.domain.partnership.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.certification.service.CertificationService;
import com.assu.server.domain.chat.entity.ChattingRoom;
import com.assu.server.domain.chat.repository.ChatRepository;
import com.assu.server.domain.chat.service.ChatService;
import com.assu.server.domain.common.dto.SelectedPlacePayloadDTO;
import com.assu.server.domain.common.entity.enums.University;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.notification.service.NotificationCommandService;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.domain.partnership.dto.AdminPartnershipCheckResponseDTO;
import com.assu.server.domain.partnership.dto.ManualPartnershipRequestDTO;
import com.assu.server.domain.partnership.dto.PartnershipDraftRequestDTO;
import com.assu.server.domain.partnership.dto.PartnershipDraftResponseDTO;
import com.assu.server.domain.partnership.dto.PartnershipFinalRequestDTO;
import com.assu.server.domain.partnership.dto.PartnershipStatusUpdateRequestDTO;
import com.assu.server.domain.partnership.dto.PartnershipStatusUpdateResponseDTO;
import com.assu.server.domain.partnership.dto.PartnershipUsageResponseDTO;
import com.assu.server.domain.partnership.dto.WritePartnershipRequestDTO;
import com.assu.server.domain.partnership.entity.Paper;
import com.assu.server.domain.partnership.entity.PaperContent;
import com.assu.server.domain.partnership.repository.GoodsRepository;
import com.assu.server.domain.partnership.repository.PaperContentRepository;
import com.assu.server.domain.partnership.repository.PaperRepository;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.domain.store.service.StoreRegistrationLock;
import com.assu.server.domain.student.entity.PartnershipUsage;
import com.assu.server.domain.student.entity.Student;
import com.assu.server.domain.student.repository.PartnershipUsageRepository;
import com.assu.server.domain.student.repository.StudentRepository;
import com.assu.server.domain.student.service.StudentService;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.DatabaseException;
import com.assu.server.global.exception.GeneralException;
import com.assu.server.global.util.DuplicateRequestGuard;
import com.assu.server.infra.s3.AmazonS3Manager;
import com.assu.server.support.InMemoryDuplicateRequestGuard;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PartnershipServiceImplTest {

    private PartnershipServiceImpl partnershipService;

    @Mock
    private PartnershipUsageRepository partnershipUsageRepository;

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private StudentService studentService;

    @Mock
    private PaperContentRepository contentRepository;

    @Mock
    private NotificationCommandService notificationService;

    @Mock
    private ChatService chatService;

    @Mock
    private ChatRepository chatRepository;

    @Mock
    private PaperRepository paperRepository;

    @Mock
    private PaperContentRepository paperContentRepository;

    @Mock
    private GoodsRepository goodsRepository;

    @Mock
    private AdminRepository adminRepository;

    @Mock
    private PartnerRepository partnerRepository;

    @Mock
    private StoreRepository storeRepository;

    @Mock
    private AmazonS3Manager amazonS3Manager;

    @Mock
    private StoreRegistrationLock storeRegistrationLock;

    @Mock
    private CertificationService certificationService;

    private final DuplicateRequestGuard duplicateRequestGuard = InMemoryDuplicateRequestGuard.create();

    private static final Long ADMIN_ID = 10L;
    private static final Long PARTNER_ID = 20L;
    private static final Long PAPER_ID = 100L;

    @BeforeEach
    void setUp() {
        // contentRepository와 paperContentRepository가 같은 타입이라 명시적으로 생성자 주입
        partnershipService = new PartnershipServiceImpl(
                partnershipUsageRepository,
                studentRepository,
                studentService,
                contentRepository,
                notificationService,
                chatService,
                chatRepository,
                paperRepository,
                paperContentRepository,
                goodsRepository,
                adminRepository,
                partnerRepository,
                storeRepository,
                amazonS3Manager,
                duplicateRequestGuard,
                storeRegistrationLock,
                certificationService);
    }

    private Admin admin() {
        return Admin.builder().id(ADMIN_ID).name("총학생회").isPhoneVerified(false).build();
    }

    private Partner partner() {
        return Partner.builder()
                .id(PARTNER_ID)
                .name("역전할머니 맥주")
                .isPhoneVerified(false)
                .address("서울특별시 동작구")
                .build();
    }

    // ===== recordPartnershipUsage =====

    @Test
    @DisplayName("존재하지 않는 제휴 내용으로 이용 기록을 남기면 NO_SUCH_CONTENT 예외가 발생한다")
    void recordPartnershipUsage_ContentNotFound_ThrowsException() {
        // 1. Given
        PartnershipFinalRequestDTO request = new PartnershipFinalRequestDTO(
                500L, ADMIN_ID, "03", "총학생회", "역전할머니 맥주", "생맥주 1잔 무료", 1000L, null, List.of(), null);
        when(contentRepository.findById(1000L)).thenReturn(Optional.empty());

        Member member = mock(Member.class);

        // 2. When
        GeneralException exception =
                assertThrows(GeneralException.class, () -> partnershipService.recordPartnershipUsage(request, member));

        // 3. Then
        assertEquals(ErrorStatus.NO_SUCH_CONTENT, exception.getCode());
        verify(partnershipUsageRepository, never()).saveAll(any());
    }

    private PartnershipFinalRequestDTO usageRequest(List<Long> userIds, Long sessionId) {
        return new PartnershipFinalRequestDTO(
                500L, ADMIN_ID, "03", "총학생회", "역전할머니 맥주", "생맥주 1잔 무료", 1000L, null, userIds, sessionId);
    }

    private Member requester() {
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(1L);
        return member;
    }

    private void givenContentOfStore(Long storeId) {
        Store store = Store.builder().id(storeId).partner(partner()).build();
        Paper paper = Paper.builder().id(PAPER_ID).store(store).build();
        PaperContent content = PaperContent.builder().id(1000L).paper(paper).build();
        when(contentRepository.findById(1000L)).thenReturn(Optional.of(content));
    }

    private void givenStore() {
        Store store = Store.builder().id(500L).partner(partner()).build();
        when(storeRepository.findById(500L)).thenReturn(Optional.of(store));
    }

    @Test
    void recordPartnershipUsage_whenParticipantsCertified_thenStampsSavesAndNotifies() {
        // given
        givenContentOfStore(500L);
        givenStore();
        when(certificationService.claimCertifiedParticipants(1L, 500L, null, List.of(1L, 2L, 3L)))
                .thenReturn(List.of(1L, 2L));
        Student student1 = Student.builder().id(1L).university(University.SSU).build();
        Student student2 = Student.builder().id(2L).university(University.SSU).build();
        when(studentRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(student1, student2));

        // when
        partnershipService.recordPartnershipUsage(usageRequest(List.of(1L, 2L, 3L), null), requester());

        // then
        verify(studentService, times(1)).addStampIfNotStampedToday(1L);
        verify(studentService, times(1)).addStampIfNotStampedToday(2L);
        verify(studentService, never()).addStampIfNotStampedToday(3L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PartnershipUsage>> usageCaptor = ArgumentCaptor.forClass(List.class);
        verify(partnershipUsageRepository, times(1)).saveAll(usageCaptor.capture());
        assertEquals(2, usageCaptor.getValue().size());
        assertEquals(PAPER_ID, usageCaptor.getValue().get(0).getPaperId());

        verify(notificationService, times(1)).sendOrder(PARTNER_ID, 0L, "03", "생맥주 1잔 무료");
    }

    @Test
    void recordPartnershipUsage_whenRequesterStamped_thenStampAppliedIsTrue() {
        // given
        givenContentOfStore(500L);
        givenStore();
        when(certificationService.claimCertifiedParticipants(1L, 500L, null, List.of(1L, 2L)))
                .thenReturn(List.of(1L, 2L));
        when(studentRepository.findAllById(List.of(1L, 2L)))
                .thenReturn(List.of(
                        Student.builder().id(1L).build(),
                        Student.builder().id(2L).build()));
        when(studentService.addStampIfNotStampedToday(1L)).thenReturn(true);
        when(studentService.addStampIfNotStampedToday(2L)).thenReturn(false);

        // when
        PartnershipUsageResponseDTO response =
                partnershipService.recordPartnershipUsage(usageRequest(List.of(1L, 2L), null), requester());

        // then
        assertTrue(response.stampApplied());
    }

    @Test
    void recordPartnershipUsage_whenOnlyCompanionStamped_thenStampAppliedIsFalse() {
        // given
        givenContentOfStore(500L);
        givenStore();
        when(certificationService.claimCertifiedParticipants(1L, 500L, null, List.of(1L, 2L)))
                .thenReturn(List.of(1L, 2L));
        when(studentRepository.findAllById(List.of(1L, 2L)))
                .thenReturn(List.of(
                        Student.builder().id(1L).build(),
                        Student.builder().id(2L).build()));
        when(studentService.addStampIfNotStampedToday(1L)).thenReturn(false);
        when(studentService.addStampIfNotStampedToday(2L)).thenReturn(true);

        // when
        PartnershipUsageResponseDTO response =
                partnershipService.recordPartnershipUsage(usageRequest(List.of(1L, 2L), null), requester());

        // then
        assertFalse(response.stampApplied());
        verify(partnershipUsageRepository, times(1)).saveAll(any());
    }

    @Test
    void recordPartnershipUsage_whenSessionIdGiven_thenPassesSessionIdToCertificationClaim() {
        // given
        givenContentOfStore(500L);
        givenStore();
        when(certificationService.claimCertifiedParticipants(1L, 500L, 123L, null))
                .thenReturn(List.of(1L));
        when(studentRepository.findAllById(List.of(1L)))
                .thenReturn(List.of(Student.builder().id(1L).build()));

        // when
        partnershipService.recordPartnershipUsage(usageRequest(null, 123L), requester());

        // then
        verify(certificationService, times(1)).claimCertifiedParticipants(1L, 500L, 123L, null);
        verify(partnershipUsageRepository, times(1)).saveAll(any());
    }

    @Test
    void recordPartnershipUsage_whenCertificationAlreadyClaimed_thenRecordsNothing() {
        // given
        givenContentOfStore(500L);
        givenStore();
        when(certificationService.claimCertifiedParticipants(1L, 500L, null, List.of(1L, 2L)))
                .thenReturn(List.of());

        // when
        PartnershipUsageResponseDTO response =
                partnershipService.recordPartnershipUsage(usageRequest(List.of(1L, 2L), null), requester());

        // then
        assertFalse(response.stampApplied());
        verify(studentService, never()).addStampIfNotStampedToday(any());
        verify(partnershipUsageRepository, never()).saveAll(any());
        verify(notificationService, never()).sendOrder(any(), any(), any(), any());
    }

    @Test
    void recordPartnershipUsage_whenNoCertification_thenThrowsUsageCertificationRequired() {
        // given
        givenContentOfStore(500L);
        givenStore();
        when(certificationService.claimCertifiedParticipants(1L, 500L, null, null))
                .thenThrow(new GeneralException(ErrorStatus.USAGE_CERTIFICATION_REQUIRED));

        // when
        GeneralException exception = assertThrows(
                GeneralException.class,
                () -> partnershipService.recordPartnershipUsage(usageRequest(null, null), requester()));

        // then
        assertEquals(ErrorStatus.USAGE_CERTIFICATION_REQUIRED, exception.getCode());
        verify(partnershipUsageRepository, never()).saveAll(any());
        verify(notificationService, never()).sendOrder(any(), any(), any(), any());
    }

    @Test
    void recordPartnershipUsage_whenContentBelongsToOtherStore_thenThrowsNoSuchContent() {
        // given
        givenContentOfStore(999L);

        // when
        GeneralException exception = assertThrows(
                GeneralException.class,
                () -> partnershipService.recordPartnershipUsage(usageRequest(null, null), mock(Member.class)));

        // then
        assertEquals(ErrorStatus.NO_SUCH_CONTENT, exception.getCode());
        verifyNoInteractions(certificationService);
        verify(partnershipUsageRepository, never()).saveAll(any());
    }

    // ===== updatePartnershipStatus =====

    @Test
    @DisplayName("접근 권한이 없는 회원이 제안서 상태를 변경하면 _FORBIDDEN 예외가 발생한다")
    void updatePartnershipStatus_NoAccess_ThrowsException() {
        // 1. Given (다른 관리자의 paper)
        Paper paper =
                Paper.builder().id(PAPER_ID).admin(admin()).partner(partner()).build();
        when(paperRepository.findWithLockById(PAPER_ID)).thenReturn(Optional.of(paper));

        // 2. When
        GeneralException exception = assertThrows(
                GeneralException.class,
                () -> partnershipService.updatePartnershipStatus(
                        PAPER_ID, new PartnershipStatusUpdateRequestDTO("ACTIVE"), 999L, UserRole.ADMIN));

        // 3. Then
        assertEquals(ErrorStatus._FORBIDDEN, exception.getCode());
    }

    @Test
    @DisplayName("잘못된 상태 문자열로 변경을 요청하면 _BAD_REQUEST 예외가 발생한다")
    void updatePartnershipStatus_InvalidStatus_ThrowsException() {
        // 1. Given
        Paper paper =
                Paper.builder().id(PAPER_ID).admin(admin()).partner(partner()).build();
        when(paperRepository.findWithLockById(PAPER_ID)).thenReturn(Optional.of(paper));

        // 2. When
        DatabaseException exception = assertThrows(
                DatabaseException.class,
                () -> partnershipService.updatePartnershipStatus(
                        PAPER_ID, new PartnershipStatusUpdateRequestDTO("NOT_A_STATUS"), ADMIN_ID, UserRole.ADMIN));

        // 3. Then
        assertEquals(ErrorStatus._BAD_REQUEST, exception.getCode());
    }

    @Test
    @DisplayName("제안서를 ACTIVE로 변경하면 상태가 바뀌고 파트너에게 성사 안내 메시지와 알림이 전송된다")
    void updatePartnershipStatus_ToActive_SendsGuideMessage() {
        // 1. Given
        Admin admin = admin();
        Partner partner = partner();
        Paper paper = Paper.builder()
                .id(PAPER_ID)
                .admin(admin)
                .partner(partner)
                .isActivated(ActivationStatus.SUSPEND)
                .build();
        when(paperRepository.findWithLockById(PAPER_ID)).thenReturn(Optional.of(paper));
        when(adminRepository.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        when(partnerRepository.findById(PARTNER_ID)).thenReturn(Optional.of(partner));

        ChattingRoom room =
                ChattingRoom.builder().id(1L).admin(admin).partner(partner).build();
        when(chatRepository.findChattingRoomByAdminIdAndPartnerId(ADMIN_ID, PARTNER_ID))
                .thenReturn(room);

        // 2. When
        PartnershipStatusUpdateResponseDTO response = partnershipService.updatePartnershipStatus(
                PAPER_ID, new PartnershipStatusUpdateRequestDTO("active"), ADMIN_ID, UserRole.ADMIN);

        // 3. Then
        assertEquals("SUSPEND", response.prevStatus());
        assertEquals("ACTIVE", response.newStatus());
        assertEquals(ActivationStatus.ACTIVE, paper.getIsActivated());

        verify(chatService, times(1)).sendGuideMessage(any());
        verify(notificationService, times(1)).sendChat(eq(PARTNER_ID), eq(1L), eq("총학생회"), anyString());
    }

    @Test
    @DisplayName("현재 상태와 같은 상태로 변경을 요청하면 안내 메시지와 알림을 다시 보내지 않는다")
    void updatePartnershipStatus_SameStatus_DoesNotSendGuideMessageAgain() {
        // 1. Given (이미 ACTIVE인 제안서)
        Paper paper = Paper.builder()
                .id(PAPER_ID)
                .admin(admin())
                .partner(partner())
                .isActivated(ActivationStatus.ACTIVE)
                .build();
        when(paperRepository.findWithLockById(PAPER_ID)).thenReturn(Optional.of(paper));

        // 2. When
        PartnershipStatusUpdateResponseDTO response = partnershipService.updatePartnershipStatus(
                PAPER_ID, new PartnershipStatusUpdateRequestDTO("ACTIVE"), ADMIN_ID, UserRole.ADMIN);

        // 3. Then
        assertEquals("ACTIVE", response.prevStatus());
        assertEquals("ACTIVE", response.newStatus());
        verify(chatService, never()).sendGuideMessage(any());
        verify(notificationService, never()).sendChat(any(), any(), any(), any());
    }

    private Paper paperIn(ActivationStatus status) {
        return Paper.builder()
                .id(PAPER_ID)
                .admin(admin())
                .partner(partner())
                .isActivated(status)
                .build();
    }

    private void assertStatusChangeRejected(
            Paper paper, String requested, Long memberId, UserRole role, ErrorStatus expected) {
        // given
        ActivationStatus before = paper.getIsActivated();
        when(paperRepository.findWithLockById(PAPER_ID)).thenReturn(Optional.of(paper));

        // when
        GeneralException exception = assertThrows(
                GeneralException.class,
                () -> partnershipService.updatePartnershipStatus(
                        PAPER_ID, new PartnershipStatusUpdateRequestDTO(requested), memberId, role));

        // then
        assertEquals(expected, exception.getCode());
        assertEquals(before, paper.getIsActivated());
        verifyNoInteractions(chatService, notificationService);
    }

    @Test
    void updatePartnershipStatus_whenPartnerApproves_thenForbidden() {
        assertStatusChangeRejected(
                paperIn(ActivationStatus.SUSPEND),
                "ACTIVE",
                PARTNER_ID,
                UserRole.PARTNER,
                ErrorStatus.PAPER_STATUS_CHANGE_FORBIDDEN);
    }

    @Test
    void updatePartnershipStatus_whenAdminSubmitsProposal_thenForbidden() {
        assertStatusChangeRejected(
                paperIn(ActivationStatus.BLANK),
                "SUSPEND",
                ADMIN_ID,
                UserRole.ADMIN,
                ErrorStatus.PAPER_STATUS_CHANGE_FORBIDDEN);
    }

    @Test
    void updatePartnershipStatus_whenAdminRequestsBlank_thenForbidden() {
        assertStatusChangeRejected(
                paperIn(ActivationStatus.SUSPEND),
                "BLANK",
                ADMIN_ID,
                UserRole.ADMIN,
                ErrorStatus.PAPER_STATUS_CHANGE_FORBIDDEN);
    }

    @Test
    void updatePartnershipStatus_whenPartnerRequestsBlank_thenForbidden() {
        assertStatusChangeRejected(
                paperIn(ActivationStatus.SUSPEND),
                "BLANK",
                PARTNER_ID,
                UserRole.PARTNER,
                ErrorStatus.PAPER_STATUS_CHANGE_FORBIDDEN);
    }

    @Test
    void updatePartnershipStatus_whenAdminReactivatesTerminatedPaper_thenConflict() {
        assertStatusChangeRejected(
                paperIn(ActivationStatus.INACTIVE),
                "ACTIVE",
                ADMIN_ID,
                UserRole.ADMIN,
                ErrorStatus.PAPER_ALREADY_TERMINATED);
    }

    @Test
    void updatePartnershipStatus_whenPartnerResubmitsTerminatedPaper_thenConflict() {
        assertStatusChangeRejected(
                paperIn(ActivationStatus.INACTIVE),
                "SUSPEND",
                PARTNER_ID,
                UserRole.PARTNER,
                ErrorStatus.PAPER_ALREADY_TERMINATED);
    }

    @Test
    void updatePartnershipStatus_whenPaperHasNoPartner_thenBadRequest() {
        Paper manualPaper = Paper.builder()
                .id(PAPER_ID)
                .admin(admin())
                .isActivated(ActivationStatus.ACTIVE)
                .build();
        assertStatusChangeRejected(
                manualPaper, "INACTIVE", ADMIN_ID, UserRole.ADMIN, ErrorStatus.PAPER_WITHOUT_PARTNER);
    }

    @Test
    void updatePartnershipStatus_whenTerminatedPaperRequestedAsInactiveAgain_thenNoOp() {
        // given
        Paper paper = paperIn(ActivationStatus.INACTIVE);
        when(paperRepository.findWithLockById(PAPER_ID)).thenReturn(Optional.of(paper));

        // when
        PartnershipStatusUpdateResponseDTO response = partnershipService.updatePartnershipStatus(
                PAPER_ID, new PartnershipStatusUpdateRequestDTO("INACTIVE"), PARTNER_ID, UserRole.PARTNER);

        // then
        assertEquals("INACTIVE", response.prevStatus());
        assertEquals("INACTIVE", response.newStatus());
        verifyNoInteractions(chatService, notificationService);
    }

    @Test
    void updatePartnershipStatus_whenPartnerSubmitsDraft_thenSendsGuideMessageToAdmin() {
        // given
        Admin admin = admin();
        Partner partner = partner();
        Paper paper = Paper.builder()
                .id(PAPER_ID)
                .admin(admin)
                .partner(partner)
                .isActivated(ActivationStatus.BLANK)
                .build();
        when(paperRepository.findWithLockById(PAPER_ID)).thenReturn(Optional.of(paper));
        when(adminRepository.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        when(partnerRepository.findById(PARTNER_ID)).thenReturn(Optional.of(partner));
        ChattingRoom room =
                ChattingRoom.builder().id(1L).admin(admin).partner(partner).build();
        when(chatRepository.findChattingRoomByAdminIdAndPartnerId(ADMIN_ID, PARTNER_ID))
                .thenReturn(room);

        // when
        partnershipService.updatePartnershipStatus(
                PAPER_ID, new PartnershipStatusUpdateRequestDTO("SUSPEND"), PARTNER_ID, UserRole.PARTNER);

        // then
        assertEquals(ActivationStatus.SUSPEND, paper.getIsActivated());
        verify(chatService, times(1)).sendGuideMessage(any());
        verify(notificationService, times(1)).sendChat(eq(ADMIN_ID), eq(1L), eq("역전할머니 맥주"), anyString());
    }

    @Test
    void updatePartnershipStatus_whenPartnerTerminatesActivePaper_thenInactiveWithoutGuideMessage() {
        // given
        Admin admin = admin();
        Partner partner = partner();
        Paper paper = Paper.builder()
                .id(PAPER_ID)
                .admin(admin)
                .partner(partner)
                .isActivated(ActivationStatus.ACTIVE)
                .build();
        when(paperRepository.findWithLockById(PAPER_ID)).thenReturn(Optional.of(paper));
        when(adminRepository.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        when(partnerRepository.findById(PARTNER_ID)).thenReturn(Optional.of(partner));

        // when
        PartnershipStatusUpdateResponseDTO response = partnershipService.updatePartnershipStatus(
                PAPER_ID, new PartnershipStatusUpdateRequestDTO("INACTIVE"), PARTNER_ID, UserRole.PARTNER);

        // then
        assertEquals("INACTIVE", response.newStatus());
        assertEquals(ActivationStatus.INACTIVE, paper.getIsActivated());
        verifyNoInteractions(chatService, notificationService);
    }

    // ===== createDraftPartnership =====

    private void givenDraftTargets(Admin admin, Partner partner) {
        when(adminRepository.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        when(partnerRepository.findByIdAndMember_DeletedAtIsNull(PARTNER_ID)).thenReturn(Optional.of(partner));
    }

    @Test
    void createDraftPartnership_whenSameDraftRequestedTwice_thenCreatesAndNotifiesOnlyOnce() {
        // given
        Admin admin = admin();
        Partner partner = partner();
        givenDraftTargets(admin, partner);
        when(paperRepository.findTopByAdmin_IdAndPartner_IdAndIsActivatedInOrderByIdDesc(
                        ADMIN_ID, PARTNER_ID, List.of(ActivationStatus.BLANK)))
                .thenReturn(Optional.empty());
        when(storeRepository.findByPartner(partner))
                .thenReturn(Optional.of(Store.builder().id(500L).build()));
        ChattingRoom room =
                ChattingRoom.builder().id(1L).admin(admin).partner(partner).build();
        when(chatRepository.findChattingRoomByAdminIdAndPartnerId(ADMIN_ID, PARTNER_ID))
                .thenReturn(room);
        PartnershipDraftRequestDTO request = new PartnershipDraftRequestDTO(PARTNER_ID);
        partnershipService.createDraftPartnership(request, ADMIN_ID);

        // when
        GeneralException exception = assertThrows(
                GeneralException.class, () -> partnershipService.createDraftPartnership(request, ADMIN_ID));

        // then
        assertEquals(ErrorStatus.DUPLICATE_REQUEST, exception.getCode());
        verify(paperRepository, times(1)).save(any(Paper.class));
        verify(notificationService, times(1)).sendPartnerProposal(eq(PARTNER_ID), any(), anyString());
        verify(chatService, times(1)).sendGuideMessage(any());
        verify(notificationService, times(1)).sendChat(eq(PARTNER_ID), eq(1L), anyString(), anyString());
    }

    @Test
    void createDraftPartnership_whenBlankDraftAlreadyExists_thenReturnsExistingWithoutNotifying() {
        // given
        Admin admin = admin();
        Partner partner = partner();
        givenDraftTargets(admin, partner);
        Paper existingDraft = Paper.builder()
                .id(PAPER_ID)
                .admin(admin)
                .partner(partner)
                .isActivated(ActivationStatus.BLANK)
                .build();
        when(paperRepository.findTopByAdmin_IdAndPartner_IdAndIsActivatedInOrderByIdDesc(
                        ADMIN_ID, PARTNER_ID, List.of(ActivationStatus.BLANK)))
                .thenReturn(Optional.of(existingDraft));

        // when
        PartnershipDraftResponseDTO response =
                partnershipService.createDraftPartnership(new PartnershipDraftRequestDTO(PARTNER_ID), ADMIN_ID);

        // then
        assertEquals(PAPER_ID, response.paperId());
        verify(paperRepository, never()).save(any(Paper.class));
        verify(notificationService, never()).sendPartnerProposal(any(), any(), any());
        verify(chatService, never()).sendGuideMessage(any());
        verify(notificationService, never()).sendChat(any(), any(), any(), any());
    }

    // ===== updatePartnership =====

    private WritePartnershipRequestDTO updateRequest() {
        return new WritePartnershipRequestDTO(
                PAPER_ID, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), List.of());
    }

    private Paper activePaper() {
        return Paper.builder()
                .id(PAPER_ID)
                .admin(admin())
                .partner(partner())
                .store(Store.builder().id(500L).name("역전할머니 맥주").build())
                .isActivated(ActivationStatus.ACTIVE)
                .build();
    }

    @Test
    void updatePartnership_whenPaperAdmin_thenUpdates() {
        // given
        Paper paper = activePaper();
        when(paperRepository.findById(PAPER_ID)).thenReturn(Optional.of(paper));
        when(paperContentRepository.findByPaperIdOrderByIdAsc(PAPER_ID)).thenReturn(List.of());

        // when
        partnershipService.updatePartnership(updateRequest(), ADMIN_ID, UserRole.ADMIN);

        // then
        assertEquals(LocalDate.of(2026, 12, 31), paper.getPartnershipPeriodEnd());
        assertEquals(ActivationStatus.SUSPEND, paper.getIsActivated());
    }

    @Test
    void updatePartnership_whenPaperPartner_thenUpdates() {
        // given
        Paper paper = activePaper();
        when(paperRepository.findById(PAPER_ID)).thenReturn(Optional.of(paper));
        when(paperContentRepository.findByPaperIdOrderByIdAsc(PAPER_ID)).thenReturn(List.of());

        // when
        partnershipService.updatePartnership(updateRequest(), PARTNER_ID, UserRole.PARTNER);

        // then
        assertEquals(LocalDate.of(2026, 12, 31), paper.getPartnershipPeriodEnd());
        assertEquals(ActivationStatus.SUSPEND, paper.getIsActivated());
    }

    @Test
    void updatePartnership_whenUnrelatedAdmin_thenForbiddenAndNothingModified() {
        assertUpdateForbidden(999L, UserRole.ADMIN);
    }

    @Test
    void updatePartnership_whenUnrelatedPartner_thenForbiddenAndNothingModified() {
        assertUpdateForbidden(999L, UserRole.PARTNER);
    }

    private void assertUpdateForbidden(Long memberId, UserRole role) {
        // given
        Paper paper = activePaper();
        when(paperRepository.findById(PAPER_ID)).thenReturn(Optional.of(paper));

        // when
        GeneralException exception = assertThrows(
                GeneralException.class, () -> partnershipService.updatePartnership(updateRequest(), memberId, role));

        // then
        assertEquals(ErrorStatus._FORBIDDEN, exception.getCode());
        assertNull(paper.getPartnershipPeriodEnd());
        assertEquals(ActivationStatus.ACTIVE, paper.getIsActivated());
        verifyNoInteractions(paperContentRepository, goodsRepository);
    }

    // ===== checkPartnershipWithPartner =====

    @Test
    @DisplayName("존재하지 않는 파트너와의 제휴 여부를 확인하면 NO_SUCH_PARTNER 예외가 발생한다")
    void checkPartnershipWithPartner_PartnerNotFound_ThrowsException() {
        // 1. Given
        when(partnerRepository.findById(PARTNER_ID)).thenReturn(Optional.empty());

        // 2. When
        DatabaseException exception = assertThrows(
                DatabaseException.class, () -> partnershipService.checkPartnershipWithPartner(ADMIN_ID, PARTNER_ID));

        // 3. Then
        assertEquals(ErrorStatus.NO_SUCH_PARTNER, exception.getCode());
    }

    @Test
    @DisplayName("제휴 이력이 없으면 isPartnered=false, 상태 NONE으로 반환한다")
    void checkPartnershipWithPartner_NotPartnered_ReturnsNone() {
        // 1. Given
        when(partnerRepository.findById(PARTNER_ID)).thenReturn(Optional.of(partner()));
        when(paperRepository.existsByAdmin_IdAndPartner_IdAndIsActivatedIn(eq(ADMIN_ID), eq(PARTNER_ID), anyList()))
                .thenReturn(false);

        // 2. When
        AdminPartnershipCheckResponseDTO response =
                partnershipService.checkPartnershipWithPartner(ADMIN_ID, PARTNER_ID);

        // 3. Then
        assertFalse(response.isPartnered());
        assertEquals("NONE", response.status());
        assertNull(response.paperId());
    }

    @Test
    @DisplayName("제휴 중이면 최신 제안서의 ID와 상태를 반환한다")
    void checkPartnershipWithPartner_Partnered_ReturnsLatestPaper() {
        // 1. Given
        when(partnerRepository.findById(PARTNER_ID)).thenReturn(Optional.of(partner()));
        when(paperRepository.existsByAdmin_IdAndPartner_IdAndIsActivatedIn(eq(ADMIN_ID), eq(PARTNER_ID), anyList()))
                .thenReturn(true);

        Paper latest = Paper.builder()
                .id(PAPER_ID)
                .isActivated(ActivationStatus.ACTIVE)
                .build();
        when(paperRepository.findTopByAdmin_IdAndPartner_IdAndIsActivatedInOrderByIdDesc(
                        eq(ADMIN_ID), eq(PARTNER_ID), anyList()))
                .thenReturn(Optional.of(latest));

        // 2. When
        AdminPartnershipCheckResponseDTO response =
                partnershipService.checkPartnershipWithPartner(ADMIN_ID, PARTNER_ID);

        // 3. Then
        assertTrue(response.isPartnered());
        assertEquals(PAPER_ID, response.paperId());
        assertEquals("ACTIVE", response.status());
    }

    // ===== deletePartnership =====

    @Test
    @DisplayName("파트너 없는 수기 제휴를 삭제할 때 임시 매장을 참조하는 제안서가 없으면 매장도 함께 삭제된다")
    void deletePartnership_TempStoreWithoutRefs_DeletesStore() {
        // 1. Given (partner가 null인 수기 제휴)
        Store tempStore = Store.builder().id(500L).name("임시매장").build();
        Paper paper = Paper.builder()
                .id(PAPER_ID)
                .admin(admin())
                .partner(null)
                .store(tempStore)
                .build();
        when(paperRepository.findById(PAPER_ID)).thenReturn(Optional.of(paper));
        when(paperContentRepository.findByPaperIdOrderByIdAsc(PAPER_ID)).thenReturn(List.of());
        when(paperRepository.countByStore_Id(500L)).thenReturn(0L);

        // 2. When
        partnershipService.deletePartnership(PAPER_ID, ADMIN_ID, UserRole.ADMIN);

        // 3. Then
        verify(paperRepository, times(1)).delete(paper);
        verify(storeRepository, times(1)).delete(tempStore);
    }

    @Test
    @DisplayName("임시 매장을 다른 제안서가 참조 중이면 매장은 삭제하지 않는다")
    void deletePartnership_TempStoreStillReferenced_KeepsStore() {
        // 1. Given
        Store tempStore = Store.builder().id(500L).name("임시매장").build();
        Paper paper = Paper.builder()
                .id(PAPER_ID)
                .admin(admin())
                .partner(null)
                .store(tempStore)
                .build();
        when(paperRepository.findById(PAPER_ID)).thenReturn(Optional.of(paper));
        when(paperContentRepository.findByPaperIdOrderByIdAsc(PAPER_ID)).thenReturn(List.of());
        when(paperRepository.countByStore_Id(500L)).thenReturn(1L);

        // 2. When
        partnershipService.deletePartnership(PAPER_ID, ADMIN_ID, UserRole.ADMIN);

        // 3. Then
        verify(paperRepository, times(1)).delete(paper);
        verify(storeRepository, never()).delete(any(Store.class));
    }

    @Test
    @DisplayName("제안서 삭제 시 연결된 제휴 내용과 상품이 먼저 삭제된다")
    void deletePartnership_WithContents_DeletesContentsAndGoods() {
        // 1. Given
        Partner partner = partner();
        Store store = Store.builder().id(500L).partner(partner).build();
        Paper paper = Paper.builder()
                .id(PAPER_ID)
                .admin(admin())
                .partner(partner)
                .store(store)
                .build();
        when(paperRepository.findById(PAPER_ID)).thenReturn(Optional.of(paper));

        PaperContent content = PaperContent.builder().id(1000L).paper(paper).build();
        when(paperContentRepository.findByPaperIdOrderByIdAsc(PAPER_ID)).thenReturn(List.of(content));

        // 2. When
        partnershipService.deletePartnership(PAPER_ID, ADMIN_ID, UserRole.ADMIN);

        // 3. Then
        verify(goodsRepository, times(1)).deleteAllByContentIds(List.of(1000L));
        verify(paperContentRepository, times(1)).deleteAll(List.of(content));
        verify(paperRepository, times(1)).delete(paper);
        // partner가 있는 제휴이므로 매장은 삭제되지 않음
        verify(storeRepository, never()).delete(any(Store.class));
    }

    // ===== createManualPartnership =====

    private ManualPartnershipRequestDTO manualRequest() {
        SelectedPlacePayloadDTO place = SelectedPlacePayloadDTO.builder()
                .roadAddress("서울특별시 동작구 상도로 369")
                .address("서울특별시 동작구 상도동 1")
                .build();
        return new ManualPartnershipRequestDTO(
                "역전할머니맥주", place, "2층", LocalDate.of(2024, 1, 1), LocalDate.of(2024, 12, 31), List.of());
    }

    @Test
    @DisplayName("같은 가게 등록 락을 얻지 못하면 STORE_REGISTRATION_IN_PROGRESS 예외가 발생하고 가게를 조회하거나 생성하지 않는다")
    void createManualPartnership_whenStoreLockNotAcquired_thenThrowsWithoutCreatingStore() {
        // given
        doThrow(new GeneralException(ErrorStatus.STORE_REGISTRATION_IN_PROGRESS))
                .when(storeRegistrationLock)
                .acquire("역전할머니맥주", "서울특별시 동작구 상도로 369", "2층");

        // when
        GeneralException exception = assertThrows(
                GeneralException.class,
                () -> partnershipService.createManualPartnership(manualRequest(), ADMIN_ID, null));

        // then
        assertEquals(ErrorStatus.STORE_REGISTRATION_IN_PROGRESS, exception.getCode());
        verifyNoInteractions(adminRepository, storeRepository, paperRepository);
    }

    @Test
    @DisplayName("수동 제휴 등록 시 어떤 DB 조회보다 먼저 가게 등록 락을 획득한 뒤 가게를 조회·생성한다")
    void createManualPartnership_whenStoreAbsent_thenAcquiresLockBeforeAnyLookupAndCreatesStore() {
        // given
        when(adminRepository.findById(ADMIN_ID)).thenReturn(Optional.of(admin()));
        when(storeRepository.findByNameAndAddressAndDetailAddress("역전할머니맥주", "서울특별시 동작구 상도로 369", "2층"))
                .thenReturn(Optional.empty());
        when(storeRepository.save(any(Store.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(paperRepository.save(any(Paper.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // when
        partnershipService.createManualPartnership(manualRequest(), ADMIN_ID, null);

        // then
        InOrder inOrder = inOrder(storeRegistrationLock, adminRepository, storeRepository);
        inOrder.verify(storeRegistrationLock).acquire("역전할머니맥주", "서울특별시 동작구 상도로 369", "2층");
        inOrder.verify(adminRepository).findById(ADMIN_ID);
        inOrder.verify(storeRepository).findByNameAndAddressAndDetailAddress("역전할머니맥주", "서울특별시 동작구 상도로 369", "2층");
        inOrder.verify(storeRepository).save(any(Store.class));
    }
}
