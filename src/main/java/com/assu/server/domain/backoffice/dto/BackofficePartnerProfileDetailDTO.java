package com.assu.server.domain.backoffice.dto;

import com.assu.server.domain.partner.entity.Partner;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "백오피스 제휴업체 프로필 상세")
public record BackofficePartnerProfileDetailDTO(
        @Schema(description = "업체명") String name,
        @Schema(description = "이메일") String email,
        @Schema(description = "전화번호") String phoneNum,
        @Schema(description = "주소") String address,
        @Schema(description = "상세 주소") String detailAddress,
        @Schema(description = "사업자등록증 검증 여부") Boolean isLicenseVerified,
        @Schema(description = "사업자등록증 검증 시각") LocalDateTime licenseVerifiedAt,

        @Schema(description = "가게 ID (푸시 가게 상세 deeplink에 넣는 값, 가게가 없으면 null)", example = "66")
        Long storeId,

        @Schema(
                description = "프로필 이미지 presigned URL (없으면 null)",
                example = "https://bucket.s3.amazonaws.com/members/1/profile/image.png?X-Amz-Signature=...")
        String profileImageUrl) {
    public static BackofficePartnerProfileDetailDTO from(
            Partner partner, String email, String profileImageUrl, Long storeId) {
        if (partner == null) {
            return null;
        }

        return new BackofficePartnerProfileDetailDTO(
                partner.getName(),
                email,
                partner.getPhoneNum(),
                partner.getAddress(),
                partner.getDetailAddress(),
                partner.getIsLicenseVerified(),
                partner.getLicenseVerifiedAt(),
                storeId,
                profileImageUrl);
    }
}
