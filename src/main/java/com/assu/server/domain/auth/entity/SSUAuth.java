package com.assu.server.domain.auth.entity;

import com.assu.server.domain.common.entity.BaseEntity;
import com.assu.server.domain.member.entity.Member;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(
        name = "ssu_auth",
        indexes = {
                @Index(name = "ux_ssu_auth_student_id", columnList = "student_number", unique = true)
        }
)
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SSUAuth extends BaseEntity {

    @Id
    @Column(name = "member_id")
    @NotNull
    private Long id;

    @OneToOne @MapsId
    @JoinColumn(name = "member_id", referencedColumnName = "id")
    @NotNull
    private Member member;

    @Column(name = "student_number", length = 20, nullable = false)
    @NotNull
    private String studentNumber;

    @Column(name = "is_authenticated", nullable = false)
    @NotNull
    private Boolean isAuthenticated = Boolean.FALSE;

    @Column(name = "authenticated_at")
    @NotNull
    private LocalDateTime authenticatedAt;

    public void recordAuthentication(LocalDateTime authenticatedAt) {
        this.authenticatedAt = authenticatedAt;
    }
}
