package com.assu.server.domain.store.controller;

import com.assu.server.domain.store.dto.StoreResponseDTO;
import com.assu.server.domain.store.dto.TodayBestResponseDTO;
import com.assu.server.domain.store.service.StoreService;
import com.assu.server.global.apiPayload.BaseResponse;
import com.assu.server.global.apiPayload.code.status.SuccessStatus;
import com.assu.server.global.apiPayload.code.status.SwaggerErrorCodes;
import com.assu.server.global.exception.annotation.ApiErrorCodeExamples;
import com.assu.server.global.util.PrincipalDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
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
public class StoreController {

    private final StoreService storeService;

    @GetMapping("/{storeId}")
    @ApiErrorCodeExamples(SwaggerErrorCodes.STORE_GET_DETAIL)
    @Operation(
            summary = "가게 상세 조회 API",
            description =
                    "# [v1.0 (2026-08-31)](https://clumsy-seeder-416.notion.site/3cd1197c19ed806eb1abce6ab4c5f4fb?source=copy_link)\n"
                            + "- 가게 ID로 가게 상세 정보를 조회합니다.\n\n"
                            + "**Path Variable:**\n"
                            + "  - `storeId` (Long, required): 조회할 가게 ID\n\n"
                            + "**Response (GetStoreDetailsDTO):**\n"
                            + "  - `storeId` (Long): 가게 고유 ID\n"
                            + "  - `storeName` (String): 가게 이름\n"
                            + "  - `address` (String): 가게 주소\n"
                            + "  - `detailAddress` (String): 가게 상세 주소\n"
                            + "  - `latitude` (Double): 위도\n"
                            + "  - `longitude` (Double): 경도\n"
                            + "  - `storeCategory` (String): 가게 카테고리\n"
                            + "  - `rate` (Integer): 가게 평점\n"
                            + "  - `phoneNumber` (String): 업체 전화번호\n"
                            + "  - `hasPartner` (Boolean): 제휴업체 여부\n"
                            + "  - `profileUrl` (String): 업체 프로필 이미지 presigned URL\n"
                            + "  - `linkType` (LinkType): 외부 링크로 리다이렉트되어야 하는 가게인지 구분하는 타입 (해당 없으면 null)\n\n"
                            + "**Error Cases:**\n"
                            + "  - 성공: 200 OK\n"
                            + "  - 404 NOT_FOUND: 해당 가게를 찾을 수 없는 경우")
    @Parameters({@Parameter(name = "storeId", description = "조회할 가게 ID를 입력해주세요")})
    public ResponseEntity<BaseResponse<StoreResponseDTO.GetStoreDetailsDTO>> getStoreDetails(
            @PathVariable Long storeId) {
        return ResponseEntity.ok(BaseResponse.onSuccess(SuccessStatus._OK, storeService.getStoreDetails(storeId)));
    }

    @GetMapping("/best")
    @Operation(
            summary = "오늘 인기 매장 조회 API",
            description =
                    "# [v1.0 (2025-12-23)](https://clumsy-seeder-416.notion.site/Today-22b1197c19ed80aebfc3e6b337d02ece?source=copy_link)\n"
                            + "- 오늘 기준 인기 매장 목록을 조회합니다.\n"
                            + "- 로그인 필요 없음\n"
                            + "\n**Response:**\n"
                            + "  - `bestStores` (List<String>): 오늘 가장 인기 있는 매장 이름 목록")
    public ResponseEntity<BaseResponse<TodayBestResponseDTO>> getTodayBestStore() {
        TodayBestResponseDTO result = storeService.getTodayBestStore();
        return ResponseEntity.ok(BaseResponse.onSuccess(SuccessStatus.BEST_STORE_SUCCESS, result));
    }

    @Operation(
            summary = "내 가게 순위 조회 API",
            description = "# [v1.0 (2025-12-23)](https://www.notion.so/내-가게-순위-API_문서)\n" + "- partnerId로 접근 가능합니다.\n"
                    + "- 로그인된 파트너만 조회 가능\n\n"
                    + "**Response:**\n"
                    + "  - `rank` (Long): 그 주 순위 (1부터)\n"
                    + "  - `usageCount` (Long): 그 주 사용 건수")
    @GetMapping("/ranking")
    @PreAuthorize("hasRole('PARTNER')")
    @ApiErrorCodeExamples(SwaggerErrorCodes.STORE_GET_WEEKLY_RANK)
    public ResponseEntity<BaseResponse<StoreResponseDTO.WeeklyRankResponseDTO>> getWeeklyRank(
            @AuthenticationPrincipal PrincipalDetails pd) {
        return ResponseEntity.ok(BaseResponse.onSuccess(SuccessStatus._OK, storeService.getWeeklyRank(pd.getId())));
    }

    @Operation(summary = "내 가게 순위 6주치 조회 API", description = "partnerId로 접근해주세요")
    @GetMapping("/ranking/weekly")
    @PreAuthorize("hasRole('PARTNER')")
    @ApiErrorCodeExamples(SwaggerErrorCodes.STORE_GET_WEEKLY_RANK_LIST)
    public BaseResponse<List<StoreResponseDTO.WeeklyRankResponseDTO>> getWeeklyRankByPartnerId(
            @AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(
                SuccessStatus._OK, storeService.getListWeeklyRank(pd.getId()).items());
    }
}
