package com.assu.server.domain.backoffice.dto;

import com.assu.server.domain.backoffice.entity.enums.PushDeeplinkRoute;
import com.assu.server.domain.backoffice.entity.enums.PushTargetType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record BackofficePushSendRequestDTO(
        @NotNull @Schema(description = "발송 대상 유형 (ALL / STUDENT / ADMIN / PARTNER / INDIVIDUAL)", example = "ALL")
        PushTargetType targetType,

        @Schema(description = "수신자 멤버 ID (targetType=INDIVIDUAL일 때만 필수)", example = "42")
        Long receiverId,

        @NotBlank @Schema(description = "푸시 제목", example = "공지사항")
        String title,

        @NotBlank @Schema(description = "푸시 본문", example = "안녕하세요, 공지사항입니다.")
        String body,

        @Schema(
                description = "알림 탭 시 이동할 화면 (선택, 비우면 HOME). STORE_DETAIL은 STUDENT 대상에만 의미가 있음",
                example = "STORE_DETAIL")
        PushDeeplinkRoute deeplinkRoute,

        @Positive @Schema(description = "이동 대상 ID (deeplinkRoute=STORE_DETAIL일 때만 필수, 가게 ID)", example = "34")
        Long deeplinkTargetId) {}
