package com.assu.server.domain.certification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record CertificationGroupRequestDTO(
        @Schema(description = "1명 이상의 사람 수를 입력해주세요") @NotNull(message = "1명 이상의 사람 수를 입력해주세요")
        Integer people,

        @Schema(description = "storeId를 입력해주세요") @NotNull(message = "storeId를 입력해주세요")
        Long storeId,

        @Schema(description = "adminId를 입력해주세요") @NotNull(message = "adminId를 입력해주세요")
        Long adminId,

        @Schema(description = "00~99 사이의 tableNumber를 입력해주세요") @NotNull(message = "00~99 사이의 tableNumber를 입력해주세요")
        Integer tableNumber,

        @Schema(description = "인증하려는 제휴 내용(contentId). 미전달 시 세션 조회에서 혜택 정보가 비어 내려갑니다.", example = "3")
        Long contentId) {}
