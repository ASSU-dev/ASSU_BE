package com.assu.server.domain.certification.controller;

import com.assu.server.domain.certification.dto.PartnershipFinalRequestDTO;
import com.assu.server.domain.certification.dto.PartnershipUsageResponseDTO;
import com.assu.server.domain.certification.service.PartnershipUsageRecordService;
import com.assu.server.global.apiPayload.BaseResponse;
import com.assu.server.global.apiPayload.code.status.SuccessStatus;
import com.assu.server.global.apiPayload.code.status.SwaggerErrorCodes;
import com.assu.server.global.exception.annotation.ApiErrorCodeExamples;
import com.assu.server.global.util.PrincipalDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Partnership", description = "제휴 제안 API")
@RequiredArgsConstructor
@RequestMapping("/partnership")
@PreAuthorize("hasAnyRole('STUDENT','ADMIN','PARTNER')")
public class PartnershipUsageController {

    private final PartnershipUsageRecordService partnershipUsageRecordService;

    @PostMapping("/usage")
    @ApiErrorCodeExamples(SwaggerErrorCodes.PARTNERSHIP_RECORD_USAGE)
    @Operation(
            summary = "제휴 사용내역 기록 API",
            description =
                    "# [v1.0 (2025-12-23)](https://clumsy-seeder-416.notion.site/2681197c19ed8052804eddd5a1f3ce96?source=copy_link)\n"
                            + "- 제휴 제공 화면 전에 호출되어 유저의 제휴 내역에 데이터를 기록합니다.\n"
                            + "- 인증 이후 제휴를 받았다는 때 서버의 데이터 기록을 요청하는 API \n"
                            + "- 개인 인증 케이스도 포함됩니다.\n\n"
                            + "**Request Body:**\n"
                            + "  - `storeId` (Long, required): 제휴 매장 ID\n"
                            + "  - `tableNumber` (String, required): 테이블 번호\n"
                            + "  - `adminName` (String, required): 관리자 이름\n"
                            + "  - `placeName` (String, required): 제휴 장소 이름\n"
                            + "  - `partnershipContent` (String, required): 제휴 내용\n"
                            + "  - `contentId` (Long, required): 제휴 컨텐츠 ID\n"
                            + "  - `discount` (Long, optional): 할인 금액\n"
                            + "  - `userIds` (List<Long>, optional): 인증 대상 유저 ID 목록. 요청자와 같은 그룹 인증 세션에서 인증한 유저만 기록됩니다.\n"
                            + "  - `sessionId` (Long, optional): 그룹 인증 세션 ID. 전달하면 세션 인증 완료자 전원을 기록하고 `userIds`는 무시합니다.\n\n"
                            + "**검증:**\n"
                            + "  - 요청자는 최근 30분 안에 해당 매장에서 개인/그룹 인증을 완료해야 합니다. 없으면 403(USAGE4005).\n"
                            + "  - 인증 한 건당 한 번만 기록됩니다. 같은 인증으로 다시 요청하면 기록·스탬프·주문 알림 없이 성공 응답합니다.\n"
                            + "  - 스탬프는 하루에 한 번만 적립되며, 오늘 이미 적립한 경우에도 제휴 이용은 기록됩니다.\n\n"
                            + "**Response:**\n"
                            + "  - 성공: 200 OK, `isSuccess=true`, `result.stampApplied`\n"
                            + "  - `stampApplied` (boolean): 이번 요청으로 요청자의 스탬프가 적립되면 true. 오늘 이미 적립했거나 같은 인증으로 다시 요청하면 false\n"
                            + "  - 실패: 적절한 에러 코드 및 메시지")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<BaseResponse<PartnershipUsageResponseDTO>> finalPartnershipRequest(
            @AuthenticationPrincipal PrincipalDetails pd, @RequestBody PartnershipFinalRequestDTO dto) {
        PartnershipUsageResponseDTO response =
                partnershipUsageRecordService.recordPartnershipUsage(dto, pd.getMember());

        return ResponseEntity.ok(BaseResponse.onSuccess(SuccessStatus.USER_PAPER_REQUEST_SUCCESS, response));
    }
}
