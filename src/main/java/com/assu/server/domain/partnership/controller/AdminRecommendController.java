package com.assu.server.domain.partnership.controller;

import com.assu.server.domain.partnership.dto.PartnerResponseDTO;
import com.assu.server.domain.partnership.service.AdminRecommendService;
import com.assu.server.global.apiPayload.BaseResponse;
import com.assu.server.global.apiPayload.code.status.SuccessStatus;
import com.assu.server.global.apiPayload.code.status.SwaggerErrorCodes;
import com.assu.server.global.exception.annotation.ApiErrorCodeExamples;
import com.assu.server.global.util.PrincipalDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Partner", description = "제휴업체 API")
@RestController
@RequestMapping("/partner")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PARTNER')")
public class AdminRecommendController {

    private final AdminRecommendService adminRecommendService;

    @Operation(
            summary = "관리자 추천 API",
            description =
                    "# [v1.3 (2026-01-04)](https://clumsy-seeder-416.notion.site/2591197c19ed80368a9edf1f6e92ea38)\n"
                            + "- 현재 로그인 한 제휴업체와 제휴하지 않은 관리자 중 최대 두 곳을 랜덤으로 조회합니다.\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 200(OK)과 `RandomAdminResponse` 객체(최대 두 개) 반환\n"
                            + "  - `adminId` (Long): 관리자 ID\n"
                            + "  - `adminAddress` (String): 관리자 주소\n"
                            + "  - `adminDetailAddress` (String): 관리자 상세주소\n"
                            + "  - `adminName` (String): 관리자 상호명\n"
                            + "  - `adminUrl` (String): 관리자 프로필 이미지 URL (S3 주소)\n"
                            + "  - `adminPhone` (String): 관리자 전화번호\n")
    @ApiErrorCodeExamples(SwaggerErrorCodes.PARTNER_RANDOM_ADMIN_RECOMMEND)
    @GetMapping("/admin-recommend")
    public BaseResponse<PartnerResponseDTO> randomAdminRecommend(@AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(SuccessStatus._OK, adminRecommendService.getRandomAdmin(pd.getId()));
    }
}
