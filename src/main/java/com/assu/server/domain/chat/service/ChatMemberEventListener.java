package com.assu.server.domain.chat.service;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.chat.repository.BlockRepository;
import com.assu.server.domain.chat.repository.ChatRepository;
import com.assu.server.domain.chat.repository.MessageRepository;
import com.assu.server.domain.common.enums.UserRole;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class ChatMemberEventListener {

    private final ChatRepository chatRepository;
    private final MessageRepository messageRepository;
    private final BlockRepository blockRepository;

    @EventListener
    @Order(MemberHardDeletionEvent.CLEAN_UP_RELATED_DATA)
    @Transactional(propagation = Propagation.MANDATORY)
    public void cleanUpChats(MemberHardDeletionEvent event) {
        Long memberId = event.memberId();
        messageRepository.anonymizeSenderByMemberId(memberId);
        messageRepository.anonymizeReceiverByMemberId(memberId);
        blockRepository.anonymizeBlockerByMemberId(memberId);
        blockRepository.anonymizeBlockedByMemberId(memberId);

        if (event.role() == UserRole.ADMIN) {
            messageRepository.deleteAllByRoomAdminId(memberId);
            chatRepository.deleteAllByAdminId(memberId);
        } else if (event.role() == UserRole.PARTNER) {
            messageRepository.deleteAllByRoomPartnerId(memberId);
            chatRepository.deleteAllByPartnerId(memberId);
        }
    }
}
