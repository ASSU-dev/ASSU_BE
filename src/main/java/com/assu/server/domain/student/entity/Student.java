package com.assu.server.domain.student.entity;

import com.assu.server.domain.common.entity.enums.Department;
import com.assu.server.domain.common.entity.enums.EnrollmentStatus;
import com.assu.server.domain.common.entity.enums.Major;
import com.assu.server.domain.common.entity.enums.ReportedStatus;
import com.assu.server.domain.common.entity.enums.University;
import com.assu.server.domain.member.entity.Member;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class Student {
    @Id
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id") // member_id와 공유
    @MapsId
    private Member member;

    private String name;

    @Enumerated(EnumType.STRING)
    private Major major;

    @Enumerated(EnumType.STRING)
    private Department department;

    @Enumerated(EnumType.STRING)
    private University university;

    @Enumerated(EnumType.STRING)
    private EnrollmentStatus enrollmentStatus;

    private String yearSemester;

    private int stamp;

    private LocalDateTime lastStampedAt;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private ReportedStatus status = ReportedStatus.NORMAL;

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    public boolean isStampedToday() {
        return lastStampedAt != null && lastStampedAt.toLocalDate().isEqual(LocalDate.now(KST));
    }

    public void addStamp() {
        this.stamp++;
        this.lastStampedAt = LocalDateTime.now(KST);
    }

    public void resetStamp() {
        this.stamp = 0;
    }

    /**
     * 유세인트에서 크롤링한 최신 정보로 학생 정보를 업데이트합니다.
     *
     * @param name             학생 이름
     * @param major            전공
     * @param department       학부
     * @param enrollmentStatus 학적 상태
     * @param yearSemester     학년/학기
     */
    public void updateStudentInfo(
            String name, Major major, Department department, EnrollmentStatus enrollmentStatus, String yearSemester) {
        this.name = name;
        this.major = major;
        this.department = department;
        this.enrollmentStatus = enrollmentStatus;
        this.yearSemester = yearSemester;
    }

    // 신고 상태 업데이트 메서드
    public void updateReportedStatus(ReportedStatus status) {
        this.status = status;
    }
}
