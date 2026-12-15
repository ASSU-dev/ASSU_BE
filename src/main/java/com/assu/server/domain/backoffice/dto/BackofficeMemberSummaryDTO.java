package com.assu.server.domain.backoffice.dto;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.partner.entity.Partner;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "백오피스 회원 목록 요약")
public record BackofficeMemberSummaryDTO(
        @Schema(description = "회원 ID") Long memberId,
        @Schema(description = "회원 역할") UserRole role,
        @Schema(description = "활성화 상태") ActivationStatus status,
        @Schema(description = "이름/업체명/단체명") String name,
        @Schema(description = "이메일 (CommonAuth)") String email,
        @Schema(description = "학번 (SSUAuth, Student만)") String studentNumber,
        @Schema(description = "탈퇴 시각") LocalDateTime deletedAt,
        @Schema(description = "가입 시각") LocalDateTime createdAt,
        @Schema(description = "사업자등록증 검증 여부 (Partner)") Boolean isLicenseVerified,
        @Schema(description = "인감 검증 여부 (Admin)") Boolean isSignVerified,

        @Schema(description = "가게 ID (Partner만, 푸시 가게 상세 deeplink에 넣는 값)", example = "66")
        Long storeId) {
    public static BackofficeMemberSummaryDTO of(
            Member member,
            String name,
            String email,
            String studentNumber,
            Partner partner,
            Admin admin,
            Long storeId) {
        Boolean isLicenseVerified = partner != null ? partner.getIsLicenseVerified() : null;
        Boolean isSignVerified = admin != null ? admin.getIsSignVerified() : null;

        return new BackofficeMemberSummaryDTO(
                member.getId(),
                member.getRole(),
                member.getIsActivated(),
                name,
                email,
                studentNumber,
                member.getDeletedAt(),
                member.getCreatedAt(),
                isLicenseVerified,
                isSignVerified,
                storeId);
    }
}
