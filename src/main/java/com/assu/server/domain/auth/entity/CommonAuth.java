package com.assu.server.domain.auth.entity;

import com.assu.server.domain.common.entity.BaseEntity;
import com.assu.server.domain.member.entity.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(
        name = "common_auth",
        uniqueConstraints = {
            @UniqueConstraint(
                    name = "ux_common_auth_email",
                    columnNames = {"email"})
        })
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CommonAuth extends BaseEntity {

    @Id
    @Column(name = "member_id")
    @NotNull
    private Long id;

    @OneToOne
    @MapsId
    @JoinColumn(name = "member_id", referencedColumnName = "id")
    @NotNull
    private Member member;

    @Column(name = "email", length = 255, nullable = false)
    @NotNull
    @Email
    private String email;

    @Column(name = "password", length = 255, nullable = false)
    @NotNull
    private String hashedPassword;

    @Column(name = "last_login_at")
    @NotNull
    private LocalDateTime lastLoginAt;

    public void updatePassword(String hashedPassword) {
        this.hashedPassword = hashedPassword;
    }

    public void changeEmail(String email) {
        this.email = email;
    }

    public void recordLogin(LocalDateTime loggedInAt) {
        this.lastLoginAt = loggedInAt;
    }
}
