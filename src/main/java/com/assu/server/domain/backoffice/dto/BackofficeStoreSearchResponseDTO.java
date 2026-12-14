package com.assu.server.domain.backoffice.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "백오피스 가게 검색 결과")
public record BackofficeStoreSearchResponseDTO(
        @Schema(description = "가게 ID (푸시 가게 상세 deeplink에 넣는 값)", example = "66")
        Long storeId,

        @Schema(description = "가게명", example = "먹돼지") String name,

        @Schema(description = "제휴업체 회원 ID (회원관리 탭 식별번호, 없으면 null)", example = "110")
        Long partnerId,

        @Schema(description = "주소", example = "서울 동작구 상도로67길 32")
        String address,

        @Schema(description = "활성 제휴 보유 여부 (false면 학생 앱 가게 상세에 혜택이 없음)", example = "true")
        Boolean hasActivePartnership) {}
