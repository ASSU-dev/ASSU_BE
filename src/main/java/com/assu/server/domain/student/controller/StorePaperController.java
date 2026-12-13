package com.assu.server.domain.student.controller;

import com.assu.server.domain.partnership.dto.PaperResponseDTO;
import com.assu.server.domain.student.service.StorePaperQueryService;
import com.assu.server.global.apiPayload.BaseResponse;
import com.assu.server.global.apiPayload.code.status.SuccessStatus;
import com.assu.server.global.apiPayload.code.status.SwaggerErrorCodes;
import com.assu.server.global.exception.annotation.ApiErrorCodeExamples;
import com.assu.server.global.util.PrincipalDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Store", description = "가게 API")
@RequestMapping("/store")
@PreAuthorize("hasAnyRole('STUDENT', 'ADMIN', 'BACKOFFICE')")
public class StorePaperController {

    private final StorePaperQueryService storePaperQueryService;

    @GetMapping("/{storeId}/papers")
    @ApiErrorCodeExamples(SwaggerErrorCodes.STORE_GET_PAPER_CONTENT)
    @Operation(
            summary = "제휴 컨텐츠 조회 API",
            description =
                    "# [v1.1 (2026-11-21)](https://clumsy-seeder-416.notion.site/2361197c19ed8019b8b8cb054cd3135b?source=copy_link)\n"
                            + "- 유저가 속한 단과대 및 학부의 `admin_id`와 요청한 `store_id`를 매칭하여 적용 가능한 제휴 컨텐츠를 조회합니다.\n"
                            + "- QR 코드 스캔 후 유저에게 실제로 보여줄 혜택(Paper) 목록을 가져올 때 사용됩니다.\n\n"
                            + "**Path Variable:**\n"
                            + "  - `storeId` (Long, required): QR에서 추출한 제휴 매장 ID\n\n"
                            + "**Query Parameters:**\n"
                            + "  - (없음) - 유저 정보는 토큰(@AuthenticationPrincipal)을 통해 식별합니다.\n\n"
                            + "**Response (PaperResponseDTO):**\n"
                            + "  - `storeId` (Long): 매장 고유 ID\n"
                            + "  - `storeName` (String): 매장 이름\n"
                            + "  - `linkType` (LinkType): 외부 링크로 리다이렉트되어야 하는 매장인지 구분하는 타입 (해당 없으면 null)\n"
                            + "  - `partnershipContents` (List): 제휴 컨텐츠 상세 목록\n"
                            + "    - `adminId` (Long): 혜택 제공자 ID\n"
                            + "    - `adminName` (String): 혜택 제공자 이름 (예: OO대학 학생회)\n"
                            + "    - `paperContent` (String): 화면 표시용 전체 문구 (조건 + 혜택 (유의사항))\n"
                            + "    - `contentId` (Long): 컨텐츠 고유 ID\n"
                            + "    - `benefitCondition` (String): 혜택 조건\n"
                            + "    - `benefit` (String): 혜택 내용\n"
                            + "    - `caution` (String): 유의사항\n"
                            + "    - `minPeople` (Integer): 그룹 인증 최소 인원\n"
                            + "    - `partnershipPeriod` (String): 제휴기간 (예: \"제휴기간 2026.07.21 ~ 2026.12.31\", 기간 정보가 없으면 null)\n\n"
                            + "**Error Cases:**\n"
                            + "  - 성공: 200 OK, `isSuccess=true`, `result=PaperResponseDTO` (제휴 컨텐츠 상세 정보)\n"
                            + "  - 실패: \n"
                            + "    - 404 NOT_FOUND: 해당 매장을 찾을 수 없거나 유효한 제휴 컨텐츠가 없는 경우\n"
                            + "    - 403 FORBIDDEN: 유저 권한이 없거나 인증에 실패한 경우")
    @Parameters({@Parameter(name = "storeId", description = "QR에서 추출한 storeId를 입력해주세요")})
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<BaseResponse<PaperResponseDTO>> getStorePaperContent(
            @PathVariable Long storeId, @AuthenticationPrincipal PrincipalDetails pd) {
        PaperResponseDTO result = storePaperQueryService.getStorePaperContent(storeId, pd.getId(), pd.getRole());

        return ResponseEntity.ok(BaseResponse.onSuccess(SuccessStatus.PAPER_STORE_HISTORY_SUCCESS, result));
    }
}
