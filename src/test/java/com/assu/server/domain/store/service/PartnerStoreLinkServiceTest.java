package com.assu.server.domain.store.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.auth.dto.profile.PartnerProfileDTO;
import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PartnerStoreLinkServiceTest {

    private static final Long PARTNER_ID = 1L;
    private static final String ADDRESS = "서울특별시 동작구 상도로 369";
    private static final Point POINT = new GeometryFactory().createPoint(new Coordinate(126.96, 37.5));
    private static final PartnerProfileDTO PROFILE =
            new PartnerProfileDTO("숭실카페", "01012345678", true, ADDRESS, "101호", "license-url", POINT, 37.5, 126.96);

    @Mock
    private StoreRepository storeRepository;

    @Mock
    private PartnerRepository partnerRepository;

    @InjectMocks
    private PartnerStoreLinkService partnerStoreLinkService;

    @Test
    @DisplayName("업체 소유 가게와 같은 주소 가게가 모두 없으면 승인 대기 가게를 새로 만든다")
    void linkStore_whenNoStoreExists_thenCreatesSuspendedStore() {
        // given
        Partner partner = givenPartner();
        when(storeRepository.findBySameAddress(ADDRESS, "101호")).thenReturn(Optional.empty());
        when(storeRepository.findByPartner(partner)).thenReturn(Optional.empty());

        // when
        partnerStoreLinkService.linkStore(PARTNER_ID, PROFILE);

        // then
        ArgumentCaptor<Store> captor = ArgumentCaptor.forClass(Store.class);
        verify(storeRepository).save(captor.capture());
        assertEquals(partner, captor.getValue().getPartner());
        assertEquals(ActivationStatus.SUSPEND, captor.getValue().getIsActivate());
        assertEquals("숭실카페", captor.getValue().getName());
    }

    @Test
    @DisplayName("재가입 업체가 이미 가게를 가지고 있으면 새 가게를 만들지 않고 기존 가게를 새 주소로 옮긴다")
    void linkStore_whenPartnerOwnsStore_thenRelocatesExistingStore() {
        // given
        Partner partner = givenPartner();
        Store ownedStore = mock(Store.class);
        when(storeRepository.findBySameAddress(ADDRESS, "101호")).thenReturn(Optional.empty());
        when(storeRepository.findByPartner(partner)).thenReturn(Optional.of(ownedStore));

        // when
        partnerStoreLinkService.linkStore(PARTNER_ID, PROFILE);

        // then
        verify(ownedStore).linkPartner(partner);
        verify(ownedStore).rename("숭실카페");
        verify(ownedStore).relocate(eq(ADDRESS), eq("101호"), eq(37.5), eq(126.96), eq(POINT));
        verify(storeRepository, times(1)).save(any(Store.class));
        verify(storeRepository).save(ownedStore);
    }

    @Test
    @DisplayName("다른 업체에 연결된 가게 주소로 연결하면 STORE_ALREADY_LINKED 예외가 발생한다")
    void linkStore_whenAddressLinkedToOtherPartner_thenThrowsStoreAlreadyLinked() {
        // given
        Partner partner = givenPartner();
        when(partner.getId()).thenReturn(PARTNER_ID);
        Partner otherPartner = mock(Partner.class);
        when(otherPartner.getId()).thenReturn(2L);
        Store otherStore = mock(Store.class);
        when(otherStore.getPartner()).thenReturn(otherPartner);
        when(storeRepository.findBySameAddress(ADDRESS, "101호")).thenReturn(Optional.of(otherStore));

        // when
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> partnerStoreLinkService.linkStore(PARTNER_ID, PROFILE));

        // then
        assertEquals(ErrorStatus.STORE_ALREADY_LINKED, exception.getCode());
        verify(otherStore, never()).linkPartner(any());
        verify(storeRepository, never()).save(any());
    }

    private Partner givenPartner() {
        Partner partner = mock(Partner.class);
        when(partnerRepository.findById(PARTNER_ID)).thenReturn(Optional.of(partner));
        return partner;
    }
}
