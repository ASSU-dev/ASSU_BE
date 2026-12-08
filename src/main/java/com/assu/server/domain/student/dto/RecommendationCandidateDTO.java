package com.assu.server.domain.student.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "추천 알림 후보 (수신 학생과 이용 가능한 제휴 가게)")
public record RecommendationCandidateDTO(
        @Schema(description = "수신 학생 멤버 ID", example = "42") Long memberId,
        @Schema(description = "제휴 가게 ID", example = "7") Long storeId,
        @Schema(description = "제휴 가게명", example = "숭실식당") String storeName) {}
