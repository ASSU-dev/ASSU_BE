package com.assu.server.domain.map.dto;

import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.infra.s3.ImageCdnManager;
import com.assu.server.infra.s3.ImageSize;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class StoreMapResponseDTOTest {

    @Test
    void ofWithPartnerships_whenPartnerWithdrawn_thenHidesPartnerInfo() {
        // given
        Member member = Member.builder()
                .profileUrl("public/profiles/partner.png")
                .deletedAt(LocalDateTime.now())
                .build();
        Partner partner = Partner.builder()
                .member(member)
                .name("탈퇴 업체")
                .phoneNum("01012345678")
                .isPhoneVerified(true)
                .build();
        Store store = Store.builder().id(1L).name("숭실카페").partner(partner).build();
        ImageCdnManager imageCdnManager = mock(ImageCdnManager.class);

        // when
        StoreMapResponseDTO result = StoreMapResponseDTO.ofWithPartnerships(store, List.of(), imageCdnManager);

        // then
        assertThat(result.hasPartner()).isFalse();
        assertThat(result.phoneNumber()).isEmpty();
        verify(imageCdnManager).generateUrl(isNull(), eq(ImageSize.THUMBNAIL));
    }
}
