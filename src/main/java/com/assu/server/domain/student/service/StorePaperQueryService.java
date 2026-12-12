package com.assu.server.domain.student.service;

import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.partnership.dto.PaperResponseDTO;

public interface StorePaperQueryService {

    PaperResponseDTO getStorePaperContent(Long storeId, Member member);
}
