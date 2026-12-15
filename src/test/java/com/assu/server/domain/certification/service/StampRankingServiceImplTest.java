package com.assu.server.domain.certification.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.assu.server.domain.certification.repository.QRCertificationRepository;
import com.assu.server.domain.store.dto.StoreResponseDTO;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StampRankingServiceImplTest {

    @InjectMocks
    private StampRankingServiceImpl stampRankingService;

    @Mock
    private QRCertificationRepository qrCertificationRepository;

    @Test
    @DisplayName("일별 스탬프 랭킹을 매장 정보와 함께 DTO 리스트로 변환한다")
    void getStampRanking_MapsRowsToDto() {
        // 1. Given
        QRCertificationRepository.StampRankingRow row1 = mock(QRCertificationRepository.StampRankingRow.class);
        when(row1.getStoreId()).thenReturn(500L);
        when(row1.getStoreName()).thenReturn("역전할머니 맥주");
        when(row1.getStampCount()).thenReturn(12L);

        QRCertificationRepository.StampRankingRow row2 = mock(QRCertificationRepository.StampRankingRow.class);
        when(row2.getStoreId()).thenReturn(501L);
        when(row2.getStoreName()).thenReturn("숭실분식");
        when(row2.getStampCount()).thenReturn(7L);

        when(qrCertificationRepository.findDailyStampRanking()).thenReturn(List.of(row1, row2));

        // 2. When
        StoreResponseDTO.StampRankingListDTO response = stampRankingService.getStampRanking();

        // 3. Then
        assertEquals(2, response.rankings().size());
        assertEquals(500L, response.rankings().get(0).storeId());
        assertEquals("역전할머니 맥주", response.rankings().get(0).storeName());
        assertEquals(12L, response.rankings().get(0).stampCount());
        assertEquals(7L, response.rankings().get(1).stampCount());
    }
}
