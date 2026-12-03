package com.assu.server.domain.store.repository;

import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.domain.partnership.entity.Paper;
import com.assu.server.domain.partnership.repository.PaperRepository;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.support.CommonMockConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Import(CommonMockConfig.class)
class StoreRepositoryRecommendableTest {

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private PartnerRepository partnerRepository;

    @Autowired
    private PaperRepository paperRepository;

    @Test
    void findTopRatedRecommendable_whenPartnerWithdrawn_thenExcludesOnlyThatStore() {
        // given
        Store activePartnerStore = createStoreWithPaper(createPartner("01011112222", false), ActivationStatus.ACTIVE);
        Store withdrawnPartnerStore = createStoreWithPaper(createPartner("01033334444", true), ActivationStatus.ACTIVE);
        Store partnerlessStore = createStoreWithPaper(null, ActivationStatus.ACTIVE);

        // when
        List<Store> stores = storeRepository.findTopRatedRecommendable(PageRequest.of(0, 100));

        // then
        assertThat(stores)
                .contains(activePartnerStore, partnerlessStore)
                .doesNotContain(withdrawnPartnerStore);
    }

    @Test
    void findTopRatedRecommendable_whenStoreSuspended_thenExcludesStore() {
        // given
        Store activeStore = createStoreWithPaper(createPartner("01011112222", false), ActivationStatus.ACTIVE);
        Store suspendedStore = createStore(createPartner("01033334444", false), ActivationStatus.SUSPEND);
        createPaper(suspendedStore, ActivationStatus.ACTIVE);

        // when
        List<Store> stores = storeRepository.findTopRatedRecommendable(PageRequest.of(0, 100));

        // then
        assertThat(stores)
                .contains(activeStore)
                .doesNotContain(suspendedStore);
    }

    @Test
    void findTopRatedRecommendable_whenNoActivePaper_thenExcludesStore() {
        // given
        Store activePaperStore = createStoreWithPaper(createPartner("01011112222", false), ActivationStatus.ACTIVE);
        Store inactivePaperStore = createStoreWithPaper(createPartner("01033334444", false), ActivationStatus.INACTIVE);
        Store paperlessStore = createStore(createPartner("01055556666", false), ActivationStatus.ACTIVE);

        // when
        List<Store> stores = storeRepository.findTopRatedRecommendable(PageRequest.of(0, 100));

        // then
        assertThat(stores)
                .contains(activePaperStore)
                .doesNotContain(inactivePaperStore, paperlessStore);
    }

    @Test
    void findTopRatedRecommendable_whenStoreHasMultipleActivePapers_thenReturnsStoreOnce() {
        // given
        Store store = createStoreWithPaper(createPartner("01011112222", false), ActivationStatus.ACTIVE);
        createPaper(store, ActivationStatus.ACTIVE);

        // when
        List<Store> stores = storeRepository.findTopRatedRecommendable(PageRequest.of(0, 100));

        // then
        assertThat(stores).containsOnlyOnce(store);
    }

    private Partner createPartner(String phoneNum, boolean isWithdrawn) {
        Member member = Member.builder()
                .role(UserRole.PARTNER)
                .isActivated(ActivationStatus.ACTIVE)
                .isLocationTermAgreed(true)
                .isMarketingTermAgreed(false)
                .build();
        if (isWithdrawn) {
            member.withdraw();
        }
        memberRepository.save(member);

        return partnerRepository.save(Partner.builder()
                .member(member)
                .name("Test Partner")
                .phoneNum(phoneNum)
                .isPhoneVerified(true)
                .address("Seoul")
                .detailAddress("Detail")
                .licenseUrl("partners/1/license.png")
                .latitude(37.0)
                .longitude(127.0)
                .build());
    }

    private Store createStoreWithPaper(Partner partner, ActivationStatus paperStatus) {
        Store store = createStore(partner, ActivationStatus.ACTIVE);
        createPaper(store, paperStatus);
        return store;
    }

    private Store createStore(Partner partner, ActivationStatus storeStatus) {
        return storeRepository.save(Store.builder()
                .partner(partner)
                .rate(0)
                .isActivate(storeStatus)
                .name("Test Store")
                .address("Seoul")
                .detailAddress("Detail")
                .latitude(37.0)
                .longitude(127.0)
                .build());
    }

    private void createPaper(Store store, ActivationStatus paperStatus) {
        paperRepository.save(Paper.builder()
                .partner(store.getPartner())
                .store(store)
                .isActivated(paperStatus)
                .build());
    }
}
