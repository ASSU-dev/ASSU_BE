package com.assu.server.domain.partnership.service;

import com.assu.server.domain.partnership.dto.AdminResponseDTO;

public interface PartnerRecommendService {

    AdminResponseDTO suggestRandomPartner(Long adminId);
}
