package com.assu.server.domain.student.service;

import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.partnership.dto.PaperResponseDTO;

public interface StorePaperQueryService {

    PaperResponseDTO getStorePaperContent(Long storeId, Long memberId, UserRole role);
}
