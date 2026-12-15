package com.assu.server.domain.auth.dto.profile;

import io.swagger.v3.oas.annotations.media.Schema;
import org.locationtech.jts.geom.Point;

@Schema(description = "가입·복구 시 저장할 제휴업체 프로필")
public record PartnerProfileDTO(
        @Schema(description = "업체명", example = "숭실카페") String name,

        @Schema(description = "휴대폰 번호 (일괄 등록은 null)", example = "01012345678")
        String phoneNum,

        @Schema(description = "휴대폰 인증 여부", example = "true") boolean isPhoneVerified,

        @Schema(description = "주소", example = "서울특별시 동작구 상도로 369")
        String address,

        @Schema(description = "상세 주소", example = "101호") String detailAddress,

        @Schema(description = "사업자등록증 S3 키", example = "partners/1/license/abc.png")
        String licenseUrl,

        @Schema(description = "좌표 (SRID 4326)") Point point,
        @Schema(description = "위도", example = "37.50") Double latitude,
        @Schema(description = "경도", example = "126.96") Double longitude) {}
