package com.assu.server.domain.certification.service;

import com.assu.server.domain.certification.dto.PartnershipFinalRequestDTO;
import com.assu.server.domain.certification.dto.PartnershipUsageResponseDTO;
import com.assu.server.domain.member.entity.Member;

public interface PartnershipUsageRecordService {

    PartnershipUsageResponseDTO recordPartnershipUsage(PartnershipFinalRequestDTO dto, Member member);
}
