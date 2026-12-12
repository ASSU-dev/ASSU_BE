package com.assu.server.domain.certification.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.assu.server.domain.certification.dto.PartnershipFinalRequestDTO;
import com.assu.server.domain.certification.dto.PartnershipUsageResponseDTO;
import com.assu.server.domain.common.entity.enums.University;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.notification.service.NotificationCommandService;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partnership.entity.Paper;
import com.assu.server.domain.partnership.entity.PaperContent;
import com.assu.server.domain.partnership.repository.PaperContentRepository;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.domain.student.entity.PartnershipUsage;
import com.assu.server.domain.student.entity.Student;
import com.assu.server.domain.student.repository.PartnershipUsageRepository;
import com.assu.server.domain.student.repository.StudentRepository;
import com.assu.server.domain.student.service.StudentService;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.GeneralException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PartnershipUsageRecordServiceImplTest {

    @InjectMocks
    private PartnershipUsageRecordServiceImpl partnershipUsageRecordService;

    @Mock
    private PaperContentRepository contentRepository;

    @Mock
    private StoreRepository storeRepository;

    @Mock
    private CertificationService certificationService;

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private StudentService studentService;

    @Mock
    private PartnershipUsageRepository partnershipUsageRepository;

    @Mock
    private NotificationCommandService notificationService;

    private static final Long ADMIN_ID = 10L;
    private static final Long PARTNER_ID = 20L;
    private static final Long PAPER_ID = 100L;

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
        GeneralException exception = assertThrows(
                GeneralException.class, () -> partnershipUsageRecordService.recordPartnershipUsage(request, member));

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
        partnershipUsageRecordService.recordPartnershipUsage(usageRequest(List.of(1L, 2L, 3L), null), requester());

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
                partnershipUsageRecordService.recordPartnershipUsage(usageRequest(List.of(1L, 2L), null), requester());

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
                partnershipUsageRecordService.recordPartnershipUsage(usageRequest(List.of(1L, 2L), null), requester());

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
        partnershipUsageRecordService.recordPartnershipUsage(usageRequest(null, 123L), requester());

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
                partnershipUsageRecordService.recordPartnershipUsage(usageRequest(List.of(1L, 2L), null), requester());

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
                () -> partnershipUsageRecordService.recordPartnershipUsage(usageRequest(null, null), requester()));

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
                () -> partnershipUsageRecordService.recordPartnershipUsage(
                        usageRequest(null, null), mock(Member.class)));

        // then
        assertEquals(ErrorStatus.NO_SUCH_CONTENT, exception.getCode());
        verifyNoInteractions(certificationService);
        verify(partnershipUsageRepository, never()).saveAll(any());
    }
}
