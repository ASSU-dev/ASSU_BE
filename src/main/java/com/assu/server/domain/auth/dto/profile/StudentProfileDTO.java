package com.assu.server.domain.auth.dto.profile;

import com.assu.server.domain.auth.dto.ssu.USaintAuthResponseDTO;
import com.assu.server.domain.common.entity.enums.EnrollmentStatus;
import com.assu.server.domain.common.entity.enums.Major;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "유세인트 인증 결과로 만든 학생 프로필")
public record StudentProfileDTO(
        @Schema(description = "이름", example = "홍길동") String name,
        @Schema(description = "전공/학과", example = "SOFTWARE") Major major,
        @Schema(description = "학적 상태", example = "ENROLLED") EnrollmentStatus enrollmentStatus,
        @Schema(description = "학년/학기", example = "4학년 1학기") String yearSemester) {

    public static StudentProfileDTO from(USaintAuthResponseDTO authResponse) {
        return new StudentProfileDTO(
                authResponse.name(),
                Major.fromDisplayName(authResponse.majorStr()),
                parseEnrollmentStatus(authResponse.enrollmentStatus()),
                authResponse.yearSemester());
    }

    // 유세인트 학적 문구가 바뀌어도 가입·로그인이 막히지 않도록 알 수 없는 값은 재학으로 본다
    private static EnrollmentStatus parseEnrollmentStatus(String status) {
        if (status == null || status.isBlank()) {
            return EnrollmentStatus.ENROLLED;
        }
        if (status.contains("재학")) {
            return EnrollmentStatus.ENROLLED;
        }
        if (status.contains("휴학")) {
            return EnrollmentStatus.LEAVE;
        }
        if (status.contains("졸업")) {
            return EnrollmentStatus.GRADUATED;
        }
        return EnrollmentStatus.ENROLLED;
    }
}
