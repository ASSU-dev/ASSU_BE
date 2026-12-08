package com.assu.server.domain.backoffice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "추천 알림 일정 목록")
public record BackofficeRecommendationScheduleListResponseDTO(
        @Schema(description = "이 서버 환경에서 추천 알림 스케줄러가 켜져 있는지 여부. false면 일정이 있어도 발송되지 않습니다.", example = "false")
        boolean isSchedulerEnabled,

        @Schema(description = "학생 한 명이 하루에 받는 추천 알림 최대 건수", example = "1")
        long dailyLimit,

        @Schema(description = "학생 한 명이 최근 7일 동안 받는 추천 알림 최대 건수", example = "2")
        int weeklyLimit,

        @Schema(description = "최근 며칠 안에 앱에 접속한 학생에게만 보내는지", example = "14")
        int activeWithinDays,

        @Schema(description = "추천 알림 일정 목록 (최근 등록순)") List<BackofficeRecommendationScheduleResponseDTO> schedules) {}
