package com.assu.server.domain.partner.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.auth.dto.profile.PartnerProfileDTO;
import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PartnerMemberProfileServiceTest {

    private static final String PHONE = "01012345678";
    private static final String ADDRESS = "서울특별시 동작구 상도로 369";
    private static final Point POINT = new GeometryFactory().createPoint(new Coordinate(126.96, 37.5));
    private static final PartnerProfileDTO PROFILE =
            new PartnerProfileDTO("숭실카페", PHONE, true, ADDRESS, "101호", "license-url", POINT, 37.5, 126.96);

    @Mock
    private PartnerRepository partnerRepository;

    @InjectMocks
    private PartnerMemberProfileService partnerMemberProfileService;

    @Test
    @DisplayName("탈퇴 업체 프로필을 복구하면 재가입 요청의 사업자 정보로 갱신한다")
    void restore_whenWithdrawnPartner_thenUpdatesBusinessInfo() {
        // given
        Partner partner = mock(Partner.class);
        when(partner.getName()).thenReturn("숭실카페");
        when(partnerRepository.findById(1L)).thenReturn(Optional.of(partner));

        // when
        partnerMemberProfileService.restore(1L, PROFILE);

        // then
        verify(partner).updateBusinessInfo("숭실카페", PHONE, ADDRESS, "101호", "license-url", POINT, 37.5, 126.96);
        verify(partnerRepository).save(partner);
    }

    @Test
    @DisplayName("업체 프로필이 없으면 NO_SUCH_MEMBER 예외가 발생한다")
    void restore_whenProfileMissing_thenThrowsNoSuchMember() {
        // given
        when(partnerRepository.findById(1L)).thenReturn(Optional.empty());

        // when
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> partnerMemberProfileService.restore(1L, PROFILE));

        // then
        assertEquals(ErrorStatus.NO_SUCH_MEMBER, exception.getCode());
    }

    @Test
    @DisplayName("복구 본인 확인용 번호 조회는 프로필이 없으면 NO_SUCH_MEMBER, 번호가 없으면 null을 돌려준다")
    void getRegisteredPhoneNum_whenProfileMissingOrPhoneNull_thenThrowsOrReturnsNull() {
        // given
        Partner batchPartner = mock(Partner.class);
        when(batchPartner.getPhoneNum()).thenReturn(null);
        when(partnerRepository.findById(1L)).thenReturn(Optional.of(batchPartner));
        when(partnerRepository.findById(2L)).thenReturn(Optional.empty());

        // when & then
        assertEquals(null, partnerMemberProfileService.getRegisteredPhoneNum(1L));
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> partnerMemberProfileService.getRegisteredPhoneNum(2L));
        assertEquals(ErrorStatus.NO_SUCH_MEMBER, exception.getCode());
    }
}
