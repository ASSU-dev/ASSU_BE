package com.assu.server.domain.certification.service;

import com.assu.server.domain.certification.dto.CertificationGroupRequestDTO;
import com.assu.server.domain.certification.dto.CertificationPersonalRequestDTO;
import com.assu.server.domain.certification.dto.CertificationProgressResponseDTO;
import com.assu.server.domain.certification.dto.CertificationResponseDTO;
import com.assu.server.domain.certification.dto.CertificationSessionResponseDTO;
import com.assu.server.domain.certification.dto.GroupSessionRequestDTO;
import java.util.List;

public interface CertificationService {

    CertificationResponseDTO getSessionId(CertificationGroupRequestDTO dto, Long memberId);

    CertificationSessionResponseDTO getSession(Long sessionId);

    void expireSession(Long sessionId, Long memberId);

    CertificationProgressResponseDTO handleCertification(GroupSessionRequestDTO dto, Long memberId);

    void certificatePersonal(CertificationPersonalRequestDTO dto, Long memberId);

    List<Long> claimCertifiedParticipants(Long requesterId, Long storeId, Long sessionId, List<Long> requestedUserIds);
}
