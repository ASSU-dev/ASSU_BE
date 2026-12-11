package com.assu.server.domain.store.service;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.repository.StoreRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class StoreMemberEventListener {

    private final StoreRepository storeRepository;

    @EventListener
    @Order(MemberHardDeletionEvent.CLEAN_UP_RELATED_DATA)
    @Transactional(propagation = Propagation.MANDATORY)
    public void unlinkPartner(MemberHardDeletionEvent event) {
        if (event.role() != UserRole.PARTNER) {
            return;
        }
        storeRepository.findByPartnerId(event.memberId()).ifPresent(Store::unlinkWithdrawnPartner);
    }
}
