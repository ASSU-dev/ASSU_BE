package com.assu.server.domain.certification.service;

import com.assu.server.domain.certification.dto.PartnershipFinalRequestDTO;
import com.assu.server.domain.certification.dto.PartnershipUsageResponseDTO;

public interface PartnershipUsageRecordService {

    PartnershipUsageResponseDTO recordPartnershipUsage(PartnershipFinalRequestDTO dto, Long memberId);
}
