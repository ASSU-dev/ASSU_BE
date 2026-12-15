package com.assu.server.domain.qr.service;

import com.assu.server.domain.qr.dto.TemporaryQrRequestDTO;
import com.assu.server.domain.qr.dto.TemporaryQrResponseDTO;
import java.util.List;

public interface TemporaryQrService {

    void insertData(TemporaryQrRequestDTO dto, Long memberId);

    List<TemporaryQrResponseDTO> getTemporaryQrData(Long memberId);
}
