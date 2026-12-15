package com.assu.server.domain.partnership.service;

import com.assu.server.domain.partnership.dto.PartnerResponseDTO;

public interface AdminRecommendService {

    PartnerResponseDTO getRandomAdmin(Long partnerId);
}
