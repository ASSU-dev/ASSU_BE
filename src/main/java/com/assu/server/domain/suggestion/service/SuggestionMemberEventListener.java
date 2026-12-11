package com.assu.server.domain.suggestion.service;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.suggestion.repository.SuggestionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class SuggestionMemberEventListener {

    private final SuggestionRepository suggestionRepository;

    @EventListener
    @Order(MemberHardDeletionEvent.CLEAN_UP_RELATED_DATA)
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteSuggestions(MemberHardDeletionEvent event) {
        if (event.role() == UserRole.STUDENT) {
            suggestionRepository.deleteAllByStudentId(event.memberId());
        } else if (event.role() == UserRole.ADMIN) {
            suggestionRepository.deleteAllByAdminId(event.memberId());
        }
    }
}
