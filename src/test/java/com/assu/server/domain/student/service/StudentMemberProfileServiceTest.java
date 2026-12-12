package com.assu.server.domain.student.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.auth.dto.profile.StudentProfileDTO;
import com.assu.server.domain.auth.dto.ssu.USaintAuthResponseDTO;
import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.domain.common.entity.enums.EnrollmentStatus;
import com.assu.server.domain.common.entity.enums.Major;
import com.assu.server.domain.common.entity.enums.University;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.student.entity.Student;
import com.assu.server.domain.student.repository.StudentRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith(MockitoExtension.class)
class StudentMemberProfileServiceTest {

    private static final Major MAJOR = Major.fromDisplayName("컴퓨터학부");
    private static final StudentProfileDTO PROFILE =
            StudentProfileDTO.from(USaintAuthResponseDTO.of("20211438", "홍길동", "재학", "4학년 1학기", "컴퓨터학부"));

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private StudentService studentService;

    @InjectMocks
    private StudentMemberProfileService studentMemberProfileService;

    @BeforeEach
    void setUp() {
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    @DisplayName("학생 프로필을 만들면 SSU 소속·스탬프 0으로 저장하고 제휴 동기화는 커밋 이후 저장된 학생 ID로 호출한다")
    void register_whenNewStudent_thenSavesProfileAndSyncsUserPapersAfterCommit() {
        // given
        Student saved = stubStudent();
        when(studentRepository.save(any(Student.class))).thenReturn(saved);

        // when
        UserBasicInfoDTO basicInfo = studentMemberProfileService.register(mock(Member.class), PROFILE);

        // then
        ArgumentCaptor<Student> captor = ArgumentCaptor.forClass(Student.class);
        verify(studentRepository).save(captor.capture());
        assertEquals("홍길동", captor.getValue().getName());
        assertEquals(University.SSU, captor.getValue().getUniversity());
        assertEquals(MAJOR.getDepartment(), captor.getValue().getDepartment());
        assertEquals(0, captor.getValue().getStamp());
        assertEquals(MAJOR.getDisplayName(), basicInfo.major());
        verify(studentService, never()).syncUserPapersForStudent(any());

        triggerAfterCommit();

        verify(studentService, times(1)).syncUserPapersForStudent(99L);
    }

    @Test
    @DisplayName("커밋 이후 제휴 동기화가 실패해도 예외가 전파되지 않는다")
    void register_whenSyncFailsAfterCommit_thenDoesNotPropagateException() {
        // given
        Student saved = stubStudent();
        when(studentRepository.save(any(Student.class))).thenReturn(saved);
        doThrow(new RuntimeException("sync failed")).when(studentService).syncUserPapersForStudent(99L);
        studentMemberProfileService.register(mock(Member.class), PROFILE);

        // when & then
        assertDoesNotThrow(this::triggerAfterCommit);
        verify(studentService, times(1)).syncUserPapersForStudent(99L);
    }

    @Test
    @DisplayName("탈퇴 학생 프로필을 복구하면 유세인트 최신 학적 정보로 갱신하고 제휴 동기화는 커밋 이후 호출한다")
    void restore_whenWithdrawnStudent_thenUpdatesInfoAndSyncsUserPapersAfterCommit() {
        // given
        Student student = stubStudent();
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));
        when(studentRepository.save(student)).thenReturn(student);

        // when
        studentMemberProfileService.restore(1L, PROFILE);

        // then
        verify(student).updateStudentInfo("홍길동", MAJOR, MAJOR.getDepartment(), EnrollmentStatus.ENROLLED, "4학년 1학기");
        verify(studentService, never()).syncUserPapersForStudent(any());

        triggerAfterCommit();

        verify(studentService, times(1)).syncUserPapersForStudent(99L);
    }

    @Test
    @DisplayName("로그인 시 학생 정보를 갱신할 때는 제휴를 다시 동기화하지 않는다")
    void refresh_whenLogin_thenUpdatesInfoWithoutSync() {
        // given
        Student student = stubStudent();
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));
        when(studentRepository.save(student)).thenReturn(student);

        // when
        studentMemberProfileService.refresh(1L, PROFILE);
        triggerAfterCommit();

        // then
        verify(student).updateStudentInfo("홍길동", MAJOR, MAJOR.getDepartment(), EnrollmentStatus.ENROLLED, "4학년 1학기");
        verify(studentService, never()).syncUserPapersForStudent(any());
    }

    @Test
    @DisplayName("학생 프로필이 없으면 NO_SUCH_MEMBER 예외가 발생한다")
    void refresh_whenProfileMissing_thenThrowsNoSuchMember() {
        // given
        when(studentRepository.findById(1L)).thenReturn(Optional.empty());

        // when
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> studentMemberProfileService.refresh(1L, PROFILE));

        // then
        assertEquals(ErrorStatus.NO_SUCH_MEMBER, exception.getCode());
    }

    private Student stubStudent() {
        Student student = mock(Student.class);
        lenient().when(student.getId()).thenReturn(99L);
        lenient().when(student.getName()).thenReturn("홍길동");
        lenient().when(student.getUniversity()).thenReturn(University.SSU);
        lenient().when(student.getDepartment()).thenReturn(MAJOR.getDepartment());
        lenient().when(student.getMajor()).thenReturn(MAJOR);
        return student;
    }

    private void triggerAfterCommit() {
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
    }
}
