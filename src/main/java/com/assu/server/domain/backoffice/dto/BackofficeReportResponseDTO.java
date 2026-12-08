package com.assu.server.domain.backoffice.dto;

import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.report.entity.Report;
import java.time.LocalDateTime;

public record BackofficeReportResponseDTO(
        Long reportId,
        Long reporterId,
        String reporterName,
        String targetType,
        Long targetId,
        Long reportedId,
        String reportType,
        String status,
        LocalDateTime createdAt) {
    public static BackofficeReportResponseDTO from(Report report, String reporterProfileName) {
        return new BackofficeReportResponseDTO(
                report.getId(),
                report.getReporter() != null ? report.getReporter().getId() : null,
                extractName(report.getReporter(), reporterProfileName),
                report.getTargetType() != null ? report.getTargetType().name() : null,
                report.getTargetId(),
                report.getReported() != null ? report.getReported().getId() : null,
                report.getReportType() != null ? report.getReportType().name() : null,
                report.getStatus() != null ? report.getStatus().name() : null,
                report.getCreatedAt());
    }

    private static String extractName(Member member, String profileName) {
        if (member == null || member.getRole() == null) {
            return "탈퇴 사용자";
        }
        if (profileName != null) {
            return profileName;
        }
        return switch (member.getRole()) {
            case STUDENT -> "미등록 학생";
            case ADMIN -> "미등록 관리자";
            case PARTNER -> "미등록 파트너";
            case BACKOFFICE -> "백오피스 운영자";
        };
    }
}
