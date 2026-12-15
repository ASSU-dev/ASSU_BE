package com.assu.server.domain.certification.controller;

import com.assu.server.domain.certification.service.StampRankingService;
import com.assu.server.domain.store.dto.StoreResponseDTO;
import com.assu.server.global.apiPayload.BaseResponse;
import com.assu.server.global.apiPayload.code.status.SuccessStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Store", description = "가게 API")
@RequestMapping("/store")
@PreAuthorize("hasAnyRole('STUDENT', 'ADMIN', 'BACKOFFICE')")
public class StampRankingController {

    private final StampRankingService stampRankingService;

    @GetMapping("/stamp-ranking")
    @Operation(
            summary = "스탬프 기준 인기 매장 랭킹 조회 API",
            description =
                    "# [v1.0 (2026-02-09)](https://clumsy-seeder-416.notion.site/API-3001197c19ed806a99a8fa3e795aba8e?source=copy_link)\n"
                            + "- 하루 동안 스탬프가 많이 적립된 매장 순위를 조회합니다.\n"
                            + "- 최대 10개까지 반환\n"
                            + "- 로그인 필요 없음\n"
                            + "\n**Response:**\n"
                            + "  - `rankings` (List): 매장 랭킹 목록\n"
                            + "  - `storeId` (Long): 매장 ID\n"
                            + "  - `storeName` (String): 매장 이름\n"
                            + "  - `stampCount` (Long): 스탬프 적립 횟수")
    public ResponseEntity<BaseResponse<StoreResponseDTO.StampRankingListDTO>> getStampRanking() {
        StoreResponseDTO.StampRankingListDTO result = stampRankingService.getStampRanking();
        return ResponseEntity.ok(BaseResponse.onSuccess(SuccessStatus._OK, result));
    }
}
