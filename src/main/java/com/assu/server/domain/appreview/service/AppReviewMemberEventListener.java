package com.assu.server.domain.appreview.service;

import com.assu.server.domain.appreview.repository.AppReviewRepository;
import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AppReviewMemberEventListener {

    private final AppReviewRepository appReviewRepository;

    @EventListener
    @Order(MemberHardDeletionEvent.CLEAN_UP_RELATED_DATA)
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteAppReviews(MemberHardDeletionEvent event) {
        appReviewRepository.deleteAllByMemberId(event.memberId());
    }
}
