package com.assu.server.domain.review.service;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.review.repository.ReviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class ReviewMemberEventListener {

    private final ReviewRepository reviewRepository;

    @EventListener
    @Order(MemberHardDeletionEvent.CLEAN_UP_RELATED_DATA)
    @Transactional(propagation = Propagation.MANDATORY)
    public void detachReviews(MemberHardDeletionEvent event) {
        if (event.role() == UserRole.STUDENT) {
            reviewRepository.anonymizeStudentByStudentId(event.memberId());
        } else if (event.role() == UserRole.PARTNER) {
            reviewRepository.unlinkPartnerByPartnerId(event.memberId());
        }
    }
}
