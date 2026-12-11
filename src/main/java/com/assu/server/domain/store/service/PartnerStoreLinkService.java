package com.assu.server.domain.store.service;

import com.assu.server.domain.auth.dto.profile.PartnerProfileDTO;
import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.domain.auth.service.profile.PartnerStoreLinker;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PartnerStoreLinkService implements PartnerStoreLinker {

    private final StoreRepository storeRepository;
    private final PartnerRepository partnerRepository;

    @Override
    @Transactional
    public void linkStore(Long partnerId, PartnerProfileDTO profile) {
        Partner partner = partnerRepository
                .findById(partnerId)
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER));
        Optional<Store> sameAddressStore =
                storeRepository.findBySameAddress(profile.address(), profile.detailAddress());
        if (sameAddressStore.isPresent() && isLinkedToOtherPartner(sameAddressStore.get(), partner)) {
            throw new CustomAuthException(ErrorStatus.STORE_ALREADY_LINKED);
        }

        // 재가입 복구 업체는 이미 가게가 있으므로 새로 만들지 않고 그 가게를 옮긴다
        Optional<Store> storeOpt = storeRepository.findByPartner(partner).or(() -> sameAddressStore);
        if (storeOpt.isPresent()) {
            Store store = storeOpt.get();
            store.linkPartner(partner);
            store.rename(profile.name());
            store.relocate(
                    profile.address(),
                    profile.detailAddress(),
                    profile.latitude(),
                    profile.longitude(),
                    profile.point());
            storeRepository.save(store);
            return;
        }
        storeRepository.save(Store.builder()
                .partner(partner)
                .rate(0)
                .isActivate(ActivationStatus.SUSPEND)
                .name(profile.name())
                .address(profile.address())
                .detailAddress(profile.detailAddress())
                .latitude(profile.latitude())
                .longitude(profile.longitude())
                .point(profile.point())
                .build());
    }

    private boolean isLinkedToOtherPartner(Store store, Partner partner) {
        return store.getPartner() != null && !store.getPartner().getId().equals(partner.getId());
    }
}
