package com.assu.server.domain.backoffice.controller;

import com.assu.server.domain.backoffice.annotation.BackofficeAudited;
import com.assu.server.domain.backoffice.dto.BackofficeRecommendationScheduleListResponseDTO;
import com.assu.server.domain.backoffice.dto.BackofficeRecommendationScheduleRequestDTO;
import com.assu.server.domain.backoffice.dto.BackofficeRecommendationScheduleResponseDTO;
import com.assu.server.domain.backoffice.service.BackofficeRecommendationScheduleService;
import com.assu.server.global.apiPayload.BaseResponse;
import com.assu.server.global.apiPayload.code.status.SuccessStatus;
import com.assu.server.global.apiPayload.code.status.SwaggerErrorCodes;
import com.assu.server.global.exception.annotation.ApiErrorCodeExamples;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Backoffice", description = "백오피스 운영 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/backoffice/recommendation-schedules")
@PreAuthorize("hasRole('BACKOFFICE')")
public class BackofficeRecommendationScheduleController {

    private final BackofficeRecommendationScheduleService backofficeRecommendationScheduleService;

    @Operation(
            summary = "추천 알림 일정 목록 조회 API",
            description = "# [v1.0 (2026-12-06)]\n" + "- 등록된 추천 알림 일정을 최근 등록순으로 조회합니다.\n"
                    + "- `isSchedulerEnabled`가 false면 이 환경에서는 일정이 있어도 발송되지 않습니다.\n\n"
                    + "**Response:**\n"
                    + "- 200(OK): 스케줄러 사용 여부와 일정 목록 반환\n"
                    + "- 401(UNAUTHORIZED): 인증 실패 또는 audience 불일치\n"
                    + "- 403(FORBIDDEN): BACKOFFICE 권한 없음")
    @GetMapping
    public BaseResponse<BackofficeRecommendationScheduleListResponseDTO> getSchedules() {
        return BaseResponse.onSuccess(SuccessStatus._OK, backofficeRecommendationScheduleService.getSchedules());
    }

    @BackofficeAudited(action = "RECOMMENDATION_SCHEDULE_CREATE")
    @ApiErrorCodeExamples(SwaggerErrorCodes.BACKOFFICE_RECOMMENDATION_SCHEDULE_CREATE)
    @Operation(
            summary = "추천 알림 일정 등록 API",
            description = "# [v1.0 (2026-12-06)]\n" + "- 기간 동안 하루 한 번, 학생별로 이용 가능한 제휴 가게 하나를 골라 추천 푸시를 보냅니다.\n"
                    + "- 수신 대상은 마케팅 수신에 동의하고 추천 알림을 끄지 않았으며 최근에 앱에 접속한 학생입니다.\n"
                    + "- 학생 한 명이 하루에 받는 추천 알림은 서버 설정의 상한(기본 1건)을 넘지 않습니다.\n"
                    + "- 제목·본문의 `{storeName}`은 학생별 추천 가게명으로 바뀝니다.\n\n"
                    + "**Request Body:**\n"
                    + "- `name` (required): 일정 이름\n"
                    + "- `startDate`, `endDate` (required): 발송 기간 (종료일 포함)\n"
                    + "- `sendHour` (optional): 발송 시각 9~20. 비우면 날마다 9~20시 정각 중 임의 시각\n"
                    + "- `notificationTitle`, `notificationBody` (required): 푸시 제목·본문\n"
                    + "- `storeCategory` (optional): 추천할 가게 카테고리, 비우면 전체\n"
                    + "- `isEnabled` (required): 발송 사용 여부\n\n"
                    + "**Response:**\n"
                    + "- 200(OK): 등록된 일정 반환\n"
                    + "- 400(BAD_REQUEST): 필수 값 누락, 발송 시각 범위 초과, 종료일이 시작일보다 빠름\n"
                    + "- 401(UNAUTHORIZED): 인증 실패 또는 audience 불일치\n"
                    + "- 403(FORBIDDEN): BACKOFFICE 권한 없음")
    @PostMapping
    public BaseResponse<BackofficeRecommendationScheduleResponseDTO> createSchedule(
            @RequestBody @Valid BackofficeRecommendationScheduleRequestDTO request) {
        return BaseResponse.onSuccess(
                SuccessStatus._OK, backofficeRecommendationScheduleService.createSchedule(request));
    }

    @BackofficeAudited(action = "RECOMMENDATION_SCHEDULE_UPDATE", targetId = "#scheduleId")
    @ApiErrorCodeExamples(SwaggerErrorCodes.BACKOFFICE_RECOMMENDATION_SCHEDULE_UPDATE)
    @Operation(
            summary = "추천 알림 일정 수정 API",
            description = "# [v1.0 (2026-12-06)]\n" + "- 일정 정보를 요청 값으로 전체 교체합니다. 사용 여부만 바꿀 때도 전체 값을 보냅니다.\n\n"
                    + "**Path Variable:**\n"
                    + "- `scheduleId` (Long, required): 수정할 일정 ID\n\n"
                    + "**Response:**\n"
                    + "- 200(OK): 수정된 일정 반환\n"
                    + "- 400(BAD_REQUEST): 필수 값 누락, 발송 시각 범위 초과, 종료일이 시작일보다 빠름\n"
                    + "- 401(UNAUTHORIZED): 인증 실패 또는 audience 불일치\n"
                    + "- 403(FORBIDDEN): BACKOFFICE 권한 없음\n"
                    + "- 404(NOT_FOUND): 존재하지 않는 일정 ID")
    @PutMapping("/{scheduleId}")
    public BaseResponse<BackofficeRecommendationScheduleResponseDTO> updateSchedule(
            @PathVariable("scheduleId") Long scheduleId,
            @RequestBody @Valid BackofficeRecommendationScheduleRequestDTO request) {
        return BaseResponse.onSuccess(
                SuccessStatus._OK, backofficeRecommendationScheduleService.updateSchedule(scheduleId, request));
    }

    @BackofficeAudited(action = "RECOMMENDATION_SCHEDULE_DELETE", targetId = "#scheduleId")
    @ApiErrorCodeExamples(SwaggerErrorCodes.BACKOFFICE_RECOMMENDATION_SCHEDULE_DELETE)
    @Operation(
            summary = "추천 알림 일정 삭제 API",
            description = "# [v1.0 (2026-12-06)]\n" + "- 일정을 삭제합니다. 다음 발송 조회부터 제외되며, 이미 시작된 발송과 저장된 알림은 취소되지 않습니다.\n\n"
                    + "**Path Variable:**\n"
                    + "- `scheduleId` (Long, required): 삭제할 일정 ID\n\n"
                    + "**Response:**\n"
                    + "- 200(OK): 삭제 성공\n"
                    + "- 401(UNAUTHORIZED): 인증 실패 또는 audience 불일치\n"
                    + "- 403(FORBIDDEN): BACKOFFICE 권한 없음\n"
                    + "- 404(NOT_FOUND): 존재하지 않는 일정 ID")
    @DeleteMapping("/{scheduleId}")
    public BaseResponse<Void> deleteSchedule(@PathVariable("scheduleId") Long scheduleId) {
        backofficeRecommendationScheduleService.deleteSchedule(scheduleId);
        return BaseResponse.onSuccess(SuccessStatus._OK, null);
    }
}
