package com.assu.server.domain.certification.service;

import com.assu.server.domain.certification.repository.QRCertificationRepository;
import com.assu.server.domain.store.dto.StoreResponseDTO;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StampRankingServiceImpl implements StampRankingService {

    private final QRCertificationRepository qrCertificationRepository;

    @Override
    public StoreResponseDTO.StampRankingListDTO getStampRanking() {
        List<QRCertificationRepository.StampRankingRow> rows = qrCertificationRepository.findDailyStampRanking();

        List<StoreResponseDTO.StampRankingDTO> rankings = rows.stream()
                .map(row ->
                        new StoreResponseDTO.StampRankingDTO(row.getStoreId(), row.getStoreName(), row.getStampCount()))
                .collect(Collectors.toList());

        return new StoreResponseDTO.StampRankingListDTO(rankings);
    }
}
