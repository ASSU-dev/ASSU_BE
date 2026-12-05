package com.assu.server.domain.backoffice.dto;

import com.assu.server.domain.partnership.dto.PartnershipOptionRequestDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record BackofficePaperContentCreateRequestDTO(
        @NotNull(message = "제휴 옵션 목록은 필수입니다.") List<@Valid PartnershipOptionRequestDTO> options) {}
