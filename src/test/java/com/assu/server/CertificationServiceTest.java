package com.assu.server;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.admin.service.AdminService;
import com.assu.server.domain.certification.component.CertificationSessionManager;
import com.assu.server.domain.certification.dto.CertificationPersonalRequestDTO;
import com.assu.server.domain.certification.dto.CertificationProgressResponseDTO;
import com.assu.server.domain.certification.dto.GroupSessionRequestDTO;
import com.assu.server.domain.certification.entity.AssociateCertification;
import com.assu.server.domain.certification.entity.enums.SessionJoinStatus;
import com.assu.server.domain.certification.entity.enums.SessionStatus;
import com.assu.server.domain.certification.repository.AssociateCertificationRepository;
import com.assu.server.domain.certification.service.CertificationServiceImpl;
import com.assu.server.domain.common.entity.enums.Department;
import com.assu.server.domain.common.entity.enums.Major;
import com.assu.server.domain.common.entity.enums.University;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.domain.student.entity.Student;
import com.assu.server.domain.student.repository.StudentRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.GeneralException;
import com.assu.server.global.util.WebSocketBroadcaster;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CertificationServiceImplTest {

    @InjectMocks
    private CertificationServiceImpl certificationService;

    @Mock
    private StoreRepository storeRepository;

    @Mock
    private AssociateCertificationRepository associateCertificationRepository;

    @Mock
    private CertificationSessionManager sessionManager;

    @Mock
    private AdminService adminService;

    @Mock
    private WebSocketBroadcaster webSocketBroadcaster;

    @Mock
    private StudentRepository studentRepository;

    @Spy
    private MeterRegistry meterRegistry = new SimpleMeterRegistry();

    private double count(String name, String result, String reason) {
        Counter counter = meterRegistry
                .find(name)
                .tags("result", result, "reason", reason)
                .counter();
        return counter == null ? 0 : counter.count();
    }

    @Test
    @DisplayName("마지막 인원이 인증을 완료하면 DB 저장 및 완료 메시지가 전송된다")
    void handleCertification_Complete_Success() {
        // 1. Given (준비)
        Long sessionId = 100L;
        Long userId = 1L;
        Long storeId = 500L;
        int targetPeople = 2;

        // 빌더를 사용하여 필요한 정보만 담은 실제 Student 객체 생성
        Student studentProfile = Student.builder()
                .university(University.SSU) // Enum 상수를 직접 사용
                .major(Major.COMPUTER_SCIENCE)
                .department(Department.IT) // 필요한 경우 추가
                .build();

        Member mockMember = mock(Member.class);
        when(mockMember.getId()).thenReturn(userId);
        when(studentRepository.findById(mockMember.getId())).thenReturn(Optional.of(studentProfile));

        // DTO: adminId=77L, sessionId=100L
        GroupSessionRequestDTO dto = new GroupSessionRequestDTO(77L, sessionId);

        // 세션 매니저 설정
        when(sessionManager.exists(sessionId)).thenReturn(true);
        when(sessionManager.getSessionInfo(sessionId, "storeId")).thenReturn(String.valueOf(storeId));
        when(sessionManager.getSessionInfo(sessionId, "peopleNumber")).thenReturn(String.valueOf(targetPeople));

        // 학적 매칭 성공 설정
        Admin matchingAdmin = Admin.builder().id(77L).isPhoneVerified(false).build();
        when(adminService.findMatchingAdmins(eq(University.SSU), any(), eq(Major.COMPUTER_SCIENCE)))
                .thenReturn(List.of(matchingAdmin));

        // 중복 체크 및 인원 상태 설정
        when(sessionManager.joinSession(sessionId, userId, targetPeople)).thenReturn(joined(1L, 2L)); // 본인 포함 2명
        when(sessionManager.removeSession(sessionId)).thenReturn(true);

        // Store 객체 (Partner 포함 여부에 따라 Mock 혹은 Builder 사용)
        Store mockStore = Store.builder().id(storeId).build();
        when(storeRepository.findById(storeId)).thenReturn(Optional.of(mockStore));

        // 2. When (실행)
        assertDoesNotThrow(() -> certificationService.handleCertification(dto, mockMember.getId()));

        // 3. Then (검증)
        // - AssociateCertification 저장 확인
        verify(associateCertificationRepository, times(1)).saveAll(any());

        // - Redis 세션 삭제 확인
        verify(sessionManager, times(1)).removeSession(sessionId);

        // - 메시지 전송 확인 (DTO 필드명 type과 status 혼동 주의, 현재 DTO상 type이 'completed'여야 함)
        verify(webSocketBroadcaster)
                .sendAfterCommit(
                        eq("/certification/progress/" + sessionId),
                        argThat((CertificationProgressResponseDTO resp) -> "completed".equals(resp.type())));

        assertEquals(1, count("certification.group.result", "completed", "none"));
    }

    @Test
    @DisplayName("참여자가 인증하면 대표자가 구독 중인 경로로 실시간 진행 상태가 전송된다")
    void verify_websocket_message_destination_and_data() {
        // 1. Given (상황 설정)
        Long sessionId = 100L;
        Long participantId = 2L; // 참여자 ID
        GroupSessionRequestDTO dto = new GroupSessionRequestDTO(77L, sessionId);

        // 가짜 참여자 멤버 설정
        Member participantMember = mock(Member.class);
        Student mockStudent = mock(Student.class);
        when(participantMember.getId()).thenReturn(participantId);
        when(studentRepository.findById(participantMember.getId())).thenReturn(Optional.of(mockStudent));

        // 세션 정보 설정 (정원 4명인 방이라고 가정)
        when(sessionManager.exists(sessionId)).thenReturn(true);
        when(sessionManager.getSessionInfo(sessionId, "storeId")).thenReturn("500");
        when(sessionManager.getSessionInfo(sessionId, "peopleNumber")).thenReturn("4");

        // 학적 인증 통과 설정
        Admin matchingAdmin = Admin.builder().id(77L).isPhoneVerified(false).build();
        when(adminService.findMatchingAdmins(any(), any(), any())).thenReturn(List.of(matchingAdmin));

        // 현재 인증된 유저 리스트 (이미 1명 있고, 이번에 참여자가 추가되어 총 2명이 된 상황)
        when(sessionManager.joinSession(sessionId, participantId, 4)).thenReturn(joined(1L, participantId));

        // 2. When (실행)
        certificationService.handleCertification(dto, participantMember.getId());

        // 3. Then (구독 경로 및 데이터 검증)
        // - 첫 번째 인자: 구독 경로가 "/certification/progress/100"인지 확인
        // - 두 번째 인자: 전달된 DTO의 내용이 'progress'이고 인원수가 2명인지 확인
        verify(webSocketBroadcaster)
                .sendAfterCommit(
                        eq("/certification/progress/" + sessionId), argThat((CertificationProgressResponseDTO resp) -> {
                            return resp.type().equals("progress")
                                    && resp.count() == 2
                                    && resp.userIds().contains(participantId);
                        }));

        assertEquals(1, count("certification.group.result", "success", "none"));
    }

    @Test
    @DisplayName("정원이 충족되면 세션을 삭제하고, 상태가 COMPLETED인 인증 정보를 저장한다")
    void handleCertification_SessionClose_And_SaveEntity() {
        // 1. Given (준비)
        Long sessionId = 100L;
        Long storeId = 500L;
        int targetPeople = 2;

        // Student 및 Member 설정
        Student studentProfile = Student.builder()
                .university(University.SSU)
                .major(Major.COMPUTER_SCIENCE)
                .build();
        Member mockMember = mock(Member.class);
        when(mockMember.getId()).thenReturn(1L);
        when(studentRepository.findById(mockMember.getId())).thenReturn(Optional.of(studentProfile));

        // DTO 설정
        GroupSessionRequestDTO dto = new GroupSessionRequestDTO(77L, sessionId);

        // 서비스 내부 로직 흐름 Mocking
        when(sessionManager.exists(sessionId)).thenReturn(true);
        when(sessionManager.getSessionInfo(sessionId, "storeId")).thenReturn(String.valueOf(storeId));
        when(sessionManager.getSessionInfo(sessionId, "peopleNumber")).thenReturn(String.valueOf(targetPeople));

        Admin matchingAdmin = Admin.builder().id(77L).isPhoneVerified(false).build();
        when(adminService.findMatchingAdmins(any(), any(), any())).thenReturn(List.of(matchingAdmin));

        // 마지막 인원이 참여하여 정원이 찬 상황 가정
        when(sessionManager.joinSession(sessionId, 1L, targetPeople)).thenReturn(joined(1L, 2L));
        when(sessionManager.removeSession(sessionId)).thenReturn(true);

        Store mockStore = Store.builder().id(storeId).build();
        when(storeRepository.findById(storeId)).thenReturn(Optional.of(mockStore));

        Student participant1 = Student.builder().id(1L).build();
        Student participant2 = Student.builder().id(2L).build();
        when(studentRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(participant1, participant2));

        // 2. When (실행)
        certificationService.handleCertification(dto, mockMember.getId());

        // 3. Then (상세 검증)

        // A. 세션 매니저의 removeSession이 호출되었는지 (세션 종료 확인)
        verify(sessionManager, times(1)).removeSession(sessionId);

        // B. 참여자별 AssociateCertification 저장 내용 검증 (ArgumentCaptor 활용)
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<AssociateCertification>> captor = ArgumentCaptor.forClass(List.class);
        verify(associateCertificationRepository).saveAll(captor.capture());

        List<AssociateCertification> savedEntities = captor.getValue();
        assertEquals(2, savedEntities.size());
        assertEquals(
                List.of(participant1, participant2),
                savedEntities.stream().map(AssociateCertification::getStudent).toList());

        for (AssociateCertification savedEntity : savedEntities) {
            assertEquals(SessionStatus.COMPLETED, savedEntity.getStatus());
            assertTrue(savedEntity.getIsCertified());
            assertEquals(targetPeople, savedEntity.getPeopleNumber());
            assertEquals(mockStore, savedEntity.getStore());
            assertEquals(sessionId, savedEntity.getSessionId());
            assertNull(savedEntity.getUsedAt());
        }
    }

    @Test
    void certificatePersonal_whenStoreExists_thenSuccessCounted() {
        // given
        Long storeId = 500L;
        Member member = mock(Member.class);
        Store store = Store.builder().id(storeId).build();
        when(storeRepository.findById(storeId)).thenReturn(Optional.of(store));
        when(studentRepository.findById(member.getId())).thenReturn(Optional.of(mock(Student.class)));
        CertificationPersonalRequestDTO dto = new CertificationPersonalRequestDTO(storeId, 77L, 3);

        // when
        certificationService.certificatePersonal(dto, member.getId());

        // then
        assertEquals(1, count("certification.personal.result", "success", "none"));
    }

    @Test
    void certificatePersonal_whenStoreNotFound_thenFailureCounted() {
        // given
        Long storeId = 999L;
        Member member = mock(Member.class);
        when(storeRepository.findById(storeId)).thenReturn(Optional.empty());
        CertificationPersonalRequestDTO dto = new CertificationPersonalRequestDTO(storeId, 77L, 3);

        // when
        assertThrows(GeneralException.class, () -> certificationService.certificatePersonal(dto, member.getId()));

        // then
        assertEquals(1, count("certification.personal.result", "failure", "store_not_found"));
        assertEquals(0, count("certification.personal.result", "success", "none"));
    }

    @Test
    void handleCertification_whenSessionNotExists_thenNoSuchSessionCounted() {
        // given
        Long sessionId = 100L;
        Member member = mock(Member.class);
        when(sessionManager.exists(sessionId)).thenReturn(false);
        GroupSessionRequestDTO dto = new GroupSessionRequestDTO(77L, sessionId);

        // when
        GeneralException exception = assertThrows(
                GeneralException.class, () -> certificationService.handleCertification(dto, member.getId()));

        // then
        assertEquals(ErrorStatus.NO_SUCH_SESSION, exception.getCode());
        assertEquals(1, count("certification.group.result", "failure", "no_such_session"));
    }

    @Test
    void handleCertification_whenAdminMismatch_thenMismatchCounted() {
        // given
        Long sessionId = 100L;
        Member member = mock(Member.class);
        when(studentRepository.findById(member.getId())).thenReturn(Optional.of(mock(Student.class)));
        when(sessionManager.exists(sessionId)).thenReturn(true);
        when(sessionManager.getSessionInfo(sessionId, "storeId")).thenReturn("500");
        when(sessionManager.getSessionInfo(sessionId, "peopleNumber")).thenReturn("2");
        when(adminService.findMatchingAdmins(any(), any(), any())).thenReturn(List.of());
        when(sessionManager.snapshotUserIds(sessionId)).thenReturn(List.of());
        GroupSessionRequestDTO dto = new GroupSessionRequestDTO(77L, sessionId);

        // when
        CertificationProgressResponseDTO response = certificationService.handleCertification(dto, member.getId());

        // then
        assertEquals("mismatch", response.type());
        assertEquals(1, count("certification.group.result", "failure", "mismatch"));
    }

    @Test
    void handleCertification_whenDoubleCertified_thenDoubledCounted() {
        // given
        Long sessionId = 100L;
        Long userId = 1L;
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(userId);
        when(studentRepository.findById(member.getId())).thenReturn(Optional.of(mock(Student.class)));
        when(sessionManager.exists(sessionId)).thenReturn(true);
        when(sessionManager.getSessionInfo(sessionId, "storeId")).thenReturn("500");
        when(sessionManager.getSessionInfo(sessionId, "peopleNumber")).thenReturn("2");
        Admin matchingAdmin = Admin.builder().id(77L).isPhoneVerified(false).build();
        when(adminService.findMatchingAdmins(any(), any(), any())).thenReturn(List.of(matchingAdmin));
        when(sessionManager.joinSession(sessionId, userId, 2))
                .thenReturn(new CertificationSessionManager.JoinResult(SessionJoinStatus.DUPLICATE, List.of()));
        when(sessionManager.snapshotUserIds(sessionId)).thenReturn(List.of(userId));
        GroupSessionRequestDTO dto = new GroupSessionRequestDTO(77L, sessionId);

        // when
        assertThrows(GeneralException.class, () -> certificationService.handleCertification(dto, member.getId()));

        // then
        assertEquals(1, count("certification.group.result", "failure", "doubled"));
        verify(webSocketBroadcaster).send(eq("/certification/progress/" + sessionId), any());
    }

    @Test
    void handleCertification_whenStoreNotFoundOnComplete_thenStoreNotFoundCounted() {
        // given
        Long sessionId = 100L;
        Long storeId = 500L;
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(1L);
        when(studentRepository.findById(member.getId())).thenReturn(Optional.of(mock(Student.class)));
        when(sessionManager.exists(sessionId)).thenReturn(true);
        when(sessionManager.getSessionInfo(sessionId, "storeId")).thenReturn(String.valueOf(storeId));
        when(sessionManager.getSessionInfo(sessionId, "peopleNumber")).thenReturn("2");
        Admin matchingAdmin = Admin.builder().id(77L).isPhoneVerified(false).build();
        when(adminService.findMatchingAdmins(any(), any(), any())).thenReturn(List.of(matchingAdmin));
        when(sessionManager.joinSession(sessionId, 1L, 2)).thenReturn(joined(1L, 2L));
        when(storeRepository.findById(storeId)).thenReturn(Optional.empty());
        GroupSessionRequestDTO dto = new GroupSessionRequestDTO(77L, sessionId);

        // when
        assertThrows(GeneralException.class, () -> certificationService.handleCertification(dto, member.getId()));

        // then
        assertEquals(1, count("certification.group.result", "failure", "store_not_found"));
    }

    @Test
    void handleCertification_whenSessionFull_thenRejectedWithoutSaving() {
        // given
        Long sessionId = 100L;
        Member member = givenMatchedMember(sessionId, 3L, 2);
        when(sessionManager.joinSession(sessionId, 3L, 2))
                .thenReturn(new CertificationSessionManager.JoinResult(SessionJoinStatus.FULL, List.of()));
        GroupSessionRequestDTO dto = new GroupSessionRequestDTO(77L, sessionId);

        // when
        GeneralException exception = assertThrows(
                GeneralException.class, () -> certificationService.handleCertification(dto, member.getId()));

        // then
        assertEquals(ErrorStatus.SESSION_NOT_OPENED, exception.getCode());
        assertEquals(1, count("certification.group.result", "failure", "full"));
        verify(associateCertificationRepository, never()).saveAll(any());
        verify(webSocketBroadcaster, never()).sendAfterCommit(any(), any());
    }

    @Test
    void handleCertification_whenSessionRemovedBeforeJoin_thenNoSuchSession() {
        // given
        Long sessionId = 100L;
        Member member = givenMatchedMember(sessionId, 3L, 2);
        when(sessionManager.joinSession(sessionId, 3L, 2))
                .thenReturn(new CertificationSessionManager.JoinResult(SessionJoinStatus.NO_SESSION, List.of()));
        GroupSessionRequestDTO dto = new GroupSessionRequestDTO(77L, sessionId);

        // when
        GeneralException exception = assertThrows(
                GeneralException.class, () -> certificationService.handleCertification(dto, member.getId()));

        // then
        assertEquals(ErrorStatus.NO_SUCH_SESSION, exception.getCode());
        verify(associateCertificationRepository, never()).saveAll(any());
    }

    @Test
    void handleCertification_whenCompletionAlreadyClaimed_thenDoesNotSaveOrSendCompleted() {
        // given (정원은 채웠지만 세션 키 삭제는 다른 요청이 먼저 수행)
        Long sessionId = 100L;
        Long storeId = 500L;
        Member member = givenMatchedMember(sessionId, 2L, 2);
        when(sessionManager.joinSession(sessionId, 2L, 2)).thenReturn(joined(1L, 2L));
        when(storeRepository.findById(storeId))
                .thenReturn(Optional.of(Store.builder().id(storeId).build()));
        when(sessionManager.removeSession(sessionId)).thenReturn(false);
        GroupSessionRequestDTO dto = new GroupSessionRequestDTO(77L, sessionId);

        // when
        GeneralException exception = assertThrows(
                GeneralException.class, () -> certificationService.handleCertification(dto, member.getId()));

        // then
        assertEquals(ErrorStatus.NO_SUCH_SESSION, exception.getCode());
        verify(associateCertificationRepository, never()).saveAll(any());
        verify(webSocketBroadcaster, never()).sendAfterCommit(any(), any());
        assertEquals(0, count("certification.group.result", "completed", "none"));
    }

    private CertificationSessionManager.JoinResult joined(Long... userIds) {
        return new CertificationSessionManager.JoinResult(SessionJoinStatus.JOINED, List.of(userIds));
    }

    private Member givenMatchedMember(Long sessionId, Long userId, int targetPeople) {
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(userId);
        when(studentRepository.findById(member.getId())).thenReturn(Optional.of(mock(Student.class)));
        when(sessionManager.exists(sessionId)).thenReturn(true);
        when(sessionManager.getSessionInfo(sessionId, "storeId")).thenReturn("500");
        when(sessionManager.getSessionInfo(sessionId, "peopleNumber")).thenReturn(String.valueOf(targetPeople));
        Admin matchingAdmin = Admin.builder().id(77L).isPhoneVerified(false).build();
        when(adminService.findMatchingAdmins(any(), any(), any())).thenReturn(List.of(matchingAdmin));
        return member;
    }
}
