package com.assu.server.domain.backoffice.dto;

import com.assu.server.domain.store.entity.enums.StoreCategory;
import com.assu.server.domain.student.entity.RecommendationSchedule;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "추천 알림 일정")
public record BackofficeRecommendationScheduleResponseDTO(
        @Schema(description = "일정 ID", example = "1") Long id,
        @Schema(description = "일정 이름", example = "점심 식사 추천") String name,

        @Schema(description = "발송 시작일", example = "2026-12-08")
        LocalDate startDate,

        @Schema(description = "발송 종료일 (당일 포함)", example = "2026-12-19")
        LocalDate endDate,

        @Schema(description = "발송 시각 (null이면 날마다 9~20시 정각 중 임의 시각)", example = "11")
        Integer sendHour,

        @Schema(description = "푸시 제목", example = "오늘 점심은 여기 어때요? 🍚")
        String notificationTitle,

        @Schema(description = "푸시 본문", example = "{storeName}에서 제휴 혜택을 받을 수 있어요.")
        String notificationBody,

        @Schema(description = "추천할 가게 카테고리 (null이면 전체)", example = "RESTAURANT")
        StoreCategory storeCategory,

        @Schema(description = "발송 사용 여부", example = "true") Boolean isEnabled,

        @Schema(description = "마지막 발송 시각 (발송 전이면 null)", example = "2026-12-08T11:00:00")
        LocalDateTime lastSentAt,

        @Schema(description = "마지막 발송 수신자 수 (발송 전이면 null)", example = "128")
        Integer lastSentCount) {

    public static BackofficeRecommendationScheduleResponseDTO from(RecommendationSchedule schedule) {
        return new BackofficeRecommendationScheduleResponseDTO(
                schedule.getId(),
                schedule.getName(),
                schedule.getStartDate(),
                schedule.getEndDate(),
                schedule.getSendHour(),
                schedule.getNotificationTitle(),
                schedule.getNotificationBody(),
                schedule.getStoreCategory(),
                schedule.getIsEnabled(),
                schedule.getLastSentAt(),
                schedule.getLastSentCount());
    }
}
