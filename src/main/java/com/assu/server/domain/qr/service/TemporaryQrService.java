package com.assu.server.domain.qr.service;

import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.qr.dto.TemporaryQrRequestDTO;
import com.assu.server.domain.qr.dto.TemporaryQrResponseDTO;
import java.util.List;

public interface TemporaryQrService {

    void insertData(TemporaryQrRequestDTO dto, Member member);

    List<TemporaryQrResponseDTO> getTemporaryQrData(Member member);
}
