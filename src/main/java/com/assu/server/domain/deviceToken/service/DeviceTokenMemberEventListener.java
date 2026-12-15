package com.assu.server.domain.deviceToken.service;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.auth.event.MemberWithdrawnEvent;
import com.assu.server.domain.deviceToken.repository.DeviceTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class DeviceTokenMemberEventListener {

    private final DeviceTokenRepository deviceTokenRepository;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteTokensOnWithdrawal(MemberWithdrawnEvent event) {
        deviceTokenRepository.deleteAllByMemberId(event.memberId());
    }

    @EventListener
    @Order(MemberHardDeletionEvent.CLEAN_UP_RELATED_DATA)
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteTokensOnHardDeletion(MemberHardDeletionEvent event) {
        deviceTokenRepository.deleteAllByMemberId(event.memberId());
    }
}
