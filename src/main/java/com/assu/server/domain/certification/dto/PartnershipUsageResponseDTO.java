package com.assu.server.domain.certification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "제휴 사용내역 기록 응답")
public record PartnershipUsageResponseDTO(
        @Schema(description = "이번 요청으로 요청자의 스탬프가 적립되었는지 여부", example = "true")
        boolean stampApplied) {
    public static PartnershipUsageResponseDTO of(boolean stampApplied) {
        return new PartnershipUsageResponseDTO(stampApplied);
    }
}
