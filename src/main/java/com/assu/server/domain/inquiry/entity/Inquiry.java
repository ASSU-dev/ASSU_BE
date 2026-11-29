package com.assu.server.domain.inquiry.entity;

import com.assu.server.domain.common.entity.BaseEntity;
import com.assu.server.domain.member.entity.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Inquiry extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @NotNull
    @Column(nullable = false, length = 120)
    private String title;

    @NotNull
    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @NotNull
    @Column(nullable = false, length = 120)
    private String email;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Status status;

    @Column(nullable = true, columnDefinition = "TEXT")
    private String answer;

    private LocalDateTime answeredAt;

    public enum Status {
        WAITING,
        ANSWERED
    }

    public enum StatusFilter {
        WAITING,
        ANSWERED,
        ALL
    }

    public void answer(String answerText) {
        this.answer = answerText;
        this.status = Status.ANSWERED;
        this.answeredAt = LocalDateTime.now();
    }

    public static Inquiry create(Member member, String title, String content, String email) {
        return Inquiry.builder()
                .member(member)
                .title(title)
                .content(content)
                .email(email)
                .status(Status.WAITING)
                .build();
    }
}
