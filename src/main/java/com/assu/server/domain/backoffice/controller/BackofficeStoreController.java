package com.assu.server.domain.backoffice.controller;

import com.assu.server.domain.backoffice.dto.BackofficeStoreSearchResponseDTO;
import com.assu.server.domain.backoffice.service.BackofficeStoreService;
import com.assu.server.global.apiPayload.BaseResponse;
import com.assu.server.global.apiPayload.code.status.SuccessStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Backoffice", description = "백오피스 운영 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/backoffice/stores")
@PreAuthorize("hasRole('BACKOFFICE')")
public class BackofficeStoreController {

    private final BackofficeStoreService backofficeStoreService;

    @Operation(
            summary = "운영 중인 가게 검색 API (백오피스용)",
            description = "# [v1.0 (2026-12-14)]\n"
                    + "- 푸시 가게 상세 deeplink 등에서 가게를 이름으로 고를 때 사용합니다.\n"
                    + "- 운영 중(ACTIVE)인 가게만 가게명 오름차순으로 반환합니다. 같은 이름의 비활성 옛 가게는 나오지 않습니다.\n"
                    + "- `BACKOFFICE` 역할 및 `aud=backoffice` JWT가 필요합니다.\n\n"
                    + "**Query Parameters:**\n"
                    + "- `keyword` (String, optional): 가게명 부분 일치 검색어. 비우면 운영 중인 가게 전체\n\n"
                    + "**Response:**\n"
                    + "- 성공 시 200(OK)과 `BackofficeStoreSearchResponseDTO` 목록 반환\n"
                    + "  - `storeId` (Long): 가게 ID (deeplinkTargetId에 넣는 값)\n"
                    + "  - `name` (String): 가게명\n"
                    + "  - `partnerId` (Long): 제휴업체 회원 ID (회원관리 탭 식별번호)\n"
                    + "  - `address` (String): 주소\n"
                    + "  - `hasActivePartnership` (boolean): 활성 제휴 보유 여부\n"
                    + "- 401(UNAUTHORIZED): 인증되지 않았거나 audience 불일치\n"
                    + "- 403(FORBIDDEN): BACKOFFICE 권한 없음")
    @GetMapping
    public BaseResponse<List<BackofficeStoreSearchResponseDTO>> searchStores(
            @Parameter(description = "가게명 검색어 (부분 일치)", example = "먹돼지") @RequestParam(required = false)
                    String keyword) {
        return BaseResponse.onSuccess(SuccessStatus._OK, backofficeStoreService.searchActiveStores(keyword));
    }
}
