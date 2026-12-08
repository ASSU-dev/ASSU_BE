package com.assu.server.domain.backoffice.dto;

import com.assu.server.domain.store.entity.enums.StoreCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

@Schema(description = "추천 알림 일정 등록/수정 요청")
public record BackofficeRecommendationScheduleRequestDTO(
        @NotBlank @Size(max = 50) @Schema(description = "일정 이름", example = "점심 식사 추천")
        String name,

        @NotNull @Schema(description = "발송 시작일", example = "2026-12-08")
        LocalDate startDate,

        @NotNull @Schema(description = "발송 종료일 (당일 포함)", example = "2026-12-19")
        LocalDate endDate,

        @Min(9) @Max(20) @Schema(description = "발송 시각 (9~20시 정각). 비우면 날마다 9~20시 정각 중 임의 시각", example = "11")
        Integer sendHour,

        @NotBlank
        @Size(max = 100)
        @Schema(description = "푸시 제목. {storeName}은 추천 가게명으로 바뀝니다.", example = "오늘 점심은 여기 어때요? 🍚")
        String notificationTitle,

        @NotBlank
        @Size(max = 500)
        @Schema(description = "푸시 본문. {storeName}은 추천 가게명으로 바뀝니다.", example = "{storeName}에서 제휴 혜택을 받을 수 있어요.")
        String notificationBody,

        @Schema(description = "추천할 가게 카테고리 (비우면 전체 카테고리)", example = "RESTAURANT")
        StoreCategory storeCategory,

        @NotNull @Schema(description = "발송 사용 여부", example = "true")
        Boolean isEnabled) {}
