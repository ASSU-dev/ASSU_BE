package com.assu.server.domain.store.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.certification.repository.QRCertificationRepository;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.domain.store.dto.StoreResponseDTO;
import com.assu.server.domain.store.dto.TodayBestResponseDTO;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.entity.enums.StoreCategory;
import com.assu.server.domain.store.exception.CustomStoreException;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.domain.student.repository.PartnershipUsageRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.infra.s3.ImageCdnManager;
import com.assu.server.infra.s3.ImageSize;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StoreServiceImplTest {

    @InjectMocks
    private StoreServiceImpl storeService;

    @Mock
    private StoreRepository storeRepository;

    @Mock
    private PartnerRepository partnerRepository;

    @Mock
    private PartnershipUsageRepository partnershipUsageRepository;

    @Mock
    private QRCertificationRepository qrCertificationRepository;

    @Mock
    private ImageCdnManager imageCdnManager;

    private static final Long PARTNER_ID = 20L;
    private static final Long STORE_ID = 500L;

    // ===== getStoreDetails =====

    @Test
    @DisplayName("존재하지 않는 storeId로 조회하면 NO_SUCH_STORE 예외가 발생한다")
    void getStoreDetails_StoreNotFound_ThrowsException() {
        // given
        when(storeRepository.findById(STORE_ID)).thenReturn(Optional.empty());

        // when
        CustomStoreException exception =
                assertThrows(CustomStoreException.class, () -> storeService.getStoreDetails(STORE_ID));

        // then
        assertEquals(ErrorStatus.NO_SUCH_STORE, exception.getCode());
    }

    @Test
    @DisplayName("파트너와 프로필 이미지가 있으면 상세용(LARGE) 이미지 URL을 반환한다")
    void getStoreDetails_WithPartnerAndProfileUrl_ReturnsLargeImageUrl() {
        // given
        Member member = mock(Member.class);
        when(member.getProfileUrl()).thenReturn("partners/42/profile.jpg");

        Partner partner = mock(Partner.class);
        when(partner.getMember()).thenReturn(member);
        when(partner.getPhoneNum()).thenReturn("02-820-0114");

        Store store = Store.builder()
                .id(STORE_ID)
                .name("역할맥")
                .address("서울시 동작구 상도로 123")
                .detailAddress("1층")
                .latitude(37.50)
                .longitude(126.96)
                .storeCategory(StoreCategory.BAR)
                .rate(4)
                .partner(partner)
                .build();

        when(storeRepository.findById(STORE_ID)).thenReturn(Optional.of(store));
        when(imageCdnManager.generateUrl("partners/42/profile.jpg", ImageSize.LARGE))
                .thenReturn("https://cdn.url");

        // when
        StoreResponseDTO.GetStoreDetailsDTO result = storeService.getStoreDetails(STORE_ID);

        // then
        assertEquals(STORE_ID, result.storeId());
        assertEquals("역할맥", result.storeName());
        assertEquals("서울시 동작구 상도로 123", result.address());
        assertEquals("1층", result.detailAddress());
        assertEquals(37.50, result.latitude());
        assertEquals(126.96, result.longitude());
        assertEquals("BAR", result.storeCategory());
        assertEquals(4, result.rate());
        assertEquals("02-820-0114", result.phoneNumber());
        assertTrue(result.hasPartner());
        assertEquals("https://cdn.url", result.profileUrl());
    }

    @Test
    @DisplayName("파트너가 있지만 프로필 이미지가 없으면 profileUrl은 null이다")
    void getStoreDetails_WithPartnerButNoProfileUrl_ReturnsNullProfileUrl() {
        // given
        Member member = mock(Member.class);
        when(member.getProfileUrl()).thenReturn(null);

        Partner partner = mock(Partner.class);
        when(partner.getMember()).thenReturn(member);
        when(partner.getPhoneNum()).thenReturn("02-820-0114");

        Store store = Store.builder().id(STORE_ID).name("역할맥").partner(partner).build();
        when(storeRepository.findById(STORE_ID)).thenReturn(Optional.of(store));

        // when
        StoreResponseDTO.GetStoreDetailsDTO result = storeService.getStoreDetails(STORE_ID);

        // then
        assertTrue(result.hasPartner());
        assertNull(result.profileUrl());
        verify(imageCdnManager, never()).generateUrl(anyString(), any());
    }

    @Test
    @DisplayName("파트너가 없으면 hasPartner false, phoneNumber·profileUrl은 null이다")
    void getStoreDetails_WithoutPartner_ReturnsHasPartnerFalse() {
        // given
        Store store = Store.builder().id(STORE_ID).name("미제휴매장").partner(null).build();
        when(storeRepository.findById(STORE_ID)).thenReturn(Optional.of(store));

        // when
        StoreResponseDTO.GetStoreDetailsDTO result = storeService.getStoreDetails(STORE_ID);

        // then
        assertFalse(result.hasPartner());
        assertNull(result.phoneNumber());
        assertNull(result.profileUrl());
    }

    @Test
    @DisplayName("탈퇴한 파트너의 가게는 연결된 파트너가 없는 것처럼 전화번호·프로필 이미지를 숨긴다")
    void getStoreDetails_WithWithdrawnPartner_HidesPartnerInfo() {
        // given
        Partner partner = mock(Partner.class);
        when(partner.isWithdrawn()).thenReturn(true);

        Store store = Store.builder().id(STORE_ID).name("역할맥").partner(partner).build();
        when(storeRepository.findById(STORE_ID)).thenReturn(Optional.of(store));

        // when
        StoreResponseDTO.GetStoreDetailsDTO result = storeService.getStoreDetails(STORE_ID);

        // then
        assertFalse(result.hasPartner());
        assertNull(result.phoneNumber());
        assertNull(result.profileUrl());
        verify(partner, never()).getPhoneNum();
        verify(imageCdnManager, never()).generateUrl(any(), any());
    }

    // ===== getTodayBestStore =====

    @Test
    @DisplayName("오늘의 베스트 매장 이름 목록을 그대로 반환한다")
    void getTodayBestStore_ReturnsStoreNames() {
        // 1. Given
        when(storeRepository.findTodayBestStoreNames(any(), any())).thenReturn(List.of("역전할머니 맥주", "숭실분식"));

        // 2. When
        TodayBestResponseDTO response = storeService.getTodayBestStore();

        // 3. Then
        assertNotNull(response);
        assertEquals(List.of("역전할머니 맥주", "숭실분식"), response.bestStores());
        verify(storeRepository, times(1)).findTodayBestStoreNames(any(), any());
    }

    @Test
    @DisplayName("파트너에게 연결된 매장이 없으면 주간 순위 조회 시 NO_SUCH_STORE 예외가 발생한다")
    void getWeeklyRank_StoreNotFound_ThrowsException() {
        // 1. Given
        Partner partner = Partner.builder()
                .id(PARTNER_ID)
                .name("역전할머니 맥주")
                .isPhoneVerified(false)
                .build();
        when(partnerRepository.findById(PARTNER_ID)).thenReturn(Optional.of(partner));
        when(storeRepository.findByPartner(partner)).thenReturn(Optional.empty());

        // 2. When
        CustomStoreException exception =
                assertThrows(CustomStoreException.class, () -> storeService.getWeeklyRank(PARTNER_ID));

        // 3. Then
        assertEquals(ErrorStatus.NO_SUCH_STORE, exception.getCode());
    }

    @Test
    @DisplayName("이번 주 이용 데이터가 없으면 순위 null·이용 0건의 기본값을 반환한다")
    void getWeeklyRank_NoData_ReturnsDefault() {
        // 1. Given
        Partner partner = Partner.builder()
                .id(PARTNER_ID)
                .name("역전할머니 맥주")
                .isPhoneVerified(false)
                .build();
        Store store = Store.builder().id(500L).partner(partner).build();
        when(partnerRepository.findById(PARTNER_ID)).thenReturn(Optional.of(partner));
        when(storeRepository.findByPartner(partner)).thenReturn(Optional.of(store));
        when(storeRepository.findGlobalWeeklyRankForStore(eq(500L), any(), any()))
                .thenReturn(List.of());

        // 2. When
        StoreResponseDTO.WeeklyRankResponseDTO response = storeService.getWeeklyRank(PARTNER_ID);

        // 3. Then
        assertNull(response.rank());
        assertEquals(0L, response.usageCount());
    }

    @Test
    void getWeeklyRank_whenCalled_thenQueriesFromMondayMidnightKstForOneWeek() {
        // given
        Partner partner = Partner.builder()
                .id(PARTNER_ID)
                .name("역전할머니 맥주")
                .isPhoneVerified(false)
                .build();
        Store store = Store.builder().id(500L).partner(partner).build();
        when(partnerRepository.findById(PARTNER_ID)).thenReturn(Optional.of(partner));
        when(storeRepository.findByPartner(partner)).thenReturn(Optional.of(store));
        ArgumentCaptor<LocalDateTime> weekStart = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> weekEnd = ArgumentCaptor.forClass(LocalDateTime.class);
        when(storeRepository.findGlobalWeeklyRankForStore(eq(500L), weekStart.capture(), weekEnd.capture()))
                .thenReturn(List.of());

        // when
        storeService.getWeeklyRank(PARTNER_ID);

        // then
        ZoneId kst = ZoneId.of("Asia/Seoul");
        ZonedDateTime startInKst =
                weekStart.getValue().atZone(ZoneId.systemDefault()).withZoneSameInstant(kst);
        ZonedDateTime endInKst =
                weekEnd.getValue().atZone(ZoneId.systemDefault()).withZoneSameInstant(kst);
        ZonedDateTime nowInKst = ZonedDateTime.now(kst);
        assertEquals(DayOfWeek.MONDAY, startInKst.getDayOfWeek());
        assertEquals(LocalTime.MIDNIGHT, startInKst.toLocalTime());
        assertEquals(startInKst.plusWeeks(1), endInKst);
        assertFalse(nowInKst.isBefore(startInKst));
        assertTrue(nowInKst.isBefore(endInKst));
    }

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
        StoreResponseDTO.StampRankingListDTO response = storeService.getStampRanking();

        // 3. Then
        assertEquals(2, response.rankings().size());
        assertEquals(500L, response.rankings().get(0).storeId());
        assertEquals("역전할머니 맥주", response.rankings().get(0).storeName());
        assertEquals(12L, response.rankings().get(0).stampCount());
        assertEquals(7L, response.rankings().get(1).stampCount());
    }
}
