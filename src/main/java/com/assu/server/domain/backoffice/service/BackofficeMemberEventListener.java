package com.assu.server.domain.backoffice.service;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.backoffice.repository.BackofficeUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class BackofficeMemberEventListener {

    private final BackofficeUserRepository backofficeUserRepository;

    @EventListener
    @Order(MemberHardDeletionEvent.DELETE_PROFILE)
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteProfile(MemberHardDeletionEvent event) {
        backofficeUserRepository.findById(event.memberId()).ifPresent(backofficeUserRepository::delete);
    }
}
