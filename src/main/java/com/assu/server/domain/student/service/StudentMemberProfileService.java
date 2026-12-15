package com.assu.server.domain.student.service;

import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.auth.dto.profile.StudentProfileDTO;
import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.domain.auth.service.profile.MemberProfileReader;
import com.assu.server.domain.auth.service.profile.StudentProfileWriter;
import com.assu.server.domain.common.entity.enums.University;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.student.entity.Student;
import com.assu.server.domain.student.repository.StudentRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.util.TransactionCallbacks;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudentMemberProfileService implements MemberProfileReader, StudentProfileWriter {

    private final StudentRepository studentRepository;
    private final StudentService studentService;

    @Override
    public UserRole role() {
        return UserRole.STUDENT;
    }

    @Override
    public Optional<UserBasicInfoDTO> readBasicInfo(Long memberId) {
        return studentRepository.findById(memberId).map(StudentMemberProfileService::toBasicInfo);
    }

    @Override
    @Transactional
    public UserBasicInfoDTO register(Member member, StudentProfileDTO profile) {
        Student student = studentRepository.save(Student.builder()
                .member(member)
                .name(profile.name())
                .department(profile.major().getDepartment())
                .major(profile.major())
                .enrollmentStatus(profile.enrollmentStatus())
                .yearSemester(profile.yearSemester())
                .university(University.SSU)
                .stamp(0)
                .build());
        syncUserPapersAfterCommit(student.getId());
        return toBasicInfo(student);
    }

    @Override
    @Transactional
    public UserBasicInfoDTO restore(Long studentId, StudentProfileDTO profile) {
        Student student = update(studentId, profile);
        // 탈퇴 기간 중 변동된 제휴를 갱신된 학과 정보 기준으로 반영한다
        syncUserPapersAfterCommit(student.getId());
        return toBasicInfo(student);
    }

    @Override
    @Transactional
    public UserBasicInfoDTO refresh(Long studentId, StudentProfileDTO profile) {
        return toBasicInfo(update(studentId, profile));
    }

    private Student update(Long studentId, StudentProfileDTO profile) {
        Student student = studentRepository
                .findById(studentId)
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER));
        student.updateStudentInfo(
                profile.name(),
                profile.major(),
                profile.major().getDepartment(),
                profile.enrollmentStatus(),
                profile.yearSemester());
        return studentRepository.save(student);
    }

    // 커밋 전 Student는 REQUIRES_NEW 트랜잭션에서 조회되지 않으므로 커밋 이후 실행한다
    private void syncUserPapersAfterCommit(Long studentId) {
        TransactionCallbacks.runAfterCommit(() -> {
            try {
                studentService.syncUserPapersForStudent(studentId);
            } catch (Exception e) {
                log.error("[SignUp] UserPaper 동기화 실패 studentId={}", studentId, e);
            }
        });
    }

    private static UserBasicInfoDTO toBasicInfo(Student student) {
        return UserBasicInfoDTO.of(
                student.getName(), student.getUniversity(), student.getDepartment(), student.getMajor());
    }
}
