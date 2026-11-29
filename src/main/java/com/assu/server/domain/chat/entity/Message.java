package com.assu.server.domain.chat.entity;

import com.assu.server.domain.chat.entity.enums.MessageType;
import com.assu.server.domain.common.entity.BaseEntity;
import com.assu.server.domain.member.entity.Member;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(indexes = @Index(name = "idx_message_room_receiver_read", columnList = "room_id, receiver_id, is_read"))
@Getter
@NoArgsConstructor
@Builder
@AllArgsConstructor
public class Message extends BaseEntity {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "room_id")
	private ChattingRoom chattingRoom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id")
    private Member sender;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "receiver_id")
    private Member receiver;


    @Enumerated(EnumType.STRING)
	private MessageType type;

	private String message;

    private Integer unreadCount;

//	private LocalDateTime sendTime;
//	private LocalDateTime readTime;

    @Column(nullable = false)
	private boolean isRead = false;

    @Builder.Default
    private Boolean deleted = false;

    public void markAsRead() {
        this.isRead = true;
        this.unreadCount = 0;
    }

    public static Message toMessageEntity(
            String content,
            ChattingRoom room,
            Member sender,
            Member receiver,
            int unreadForSender
    ) {
        return Message.builder()
                .chattingRoom(room)
                .sender(sender)
                .receiver(receiver)
                .message(content)
                .unreadCount(unreadForSender)
                .isRead(unreadForSender == 0)
                .type(MessageType.TEXT)
                .build();
    }

    public static Message toGuideMessageEntity(
            String content,
            ChattingRoom room,
            Member sender,
            Member receiver
    ) {
        return Message.builder()
                .chattingRoom(room)
                .sender(sender)
                .receiver(receiver)
                .message(content)
                .unreadCount(0)
                .type(MessageType.GUIDE)
                .build();
    }
}