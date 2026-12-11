package com.assu.server.domain.inquiry.service;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.inquiry.repository.InquiryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class InquiryMemberEventListener {

    private final InquiryRepository inquiryRepository;

    @EventListener
    @Order(MemberHardDeletionEvent.CLEAN_UP_RELATED_DATA)
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteInquiries(MemberHardDeletionEvent event) {
        inquiryRepository.deleteAllByMemberId(event.memberId());
    }
}
