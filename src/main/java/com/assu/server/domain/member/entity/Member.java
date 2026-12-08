package com.assu.server.domain.member.entity;

import com.assu.server.domain.common.entity.BaseEntity;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@DynamicUpdate
@DynamicInsert
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(indexes = @Index(name = "idx_member_deleted_at", columnList = "deleted_at"))
public class Member extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    private Boolean isLocationTermAgreed;

    @NotNull
    private Boolean isMarketingTermAgreed;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @NotNull
    private UserRole role; // STUDENT, ADMIN, PARTNER, BACKOFFICE

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @NotNull
    private ActivationStatus isActivated; // ACTIVE, INACTIVE, SUSPEND

    private String profileUrl;

    // 소프트 삭제를 위한 삭제 시점
    private LocalDateTime deletedAt;

    // 로그인·토큰 갱신 시점. 앱을 쓰는 동안 액세스 토큰 만료 주기마다 갱신된다
    private LocalDateTime lastActiveAt;

    @Column(nullable = false, columnDefinition = "BOOLEAN DEFAULT FALSE")
    @Builder.Default
    private Boolean chatBlocked = false;

    public void recordActivity(LocalDateTime activeAt) {
        this.lastActiveAt = activeAt;
    }

    public boolean isWithdrawn() {
        return deletedAt != null;
    }

    public void withdraw() {
        this.deletedAt = LocalDateTime.now();
    }

    public void restore() {
        this.deletedAt = null;
    }

    public void updateTermAgreements(Boolean locationAgreed, Boolean marketingAgreed) {
        if (locationAgreed != null) {
            this.isLocationTermAgreed = locationAgreed;
        }
        if (marketingAgreed != null) {
            this.isMarketingTermAgreed = marketingAgreed;
        }
    }

    public void changeActivationStatus(ActivationStatus activationStatus) {
        this.isActivated = activationStatus;
    }

    public void changeProfileUrl(String profileUrl) {
        this.profileUrl = profileUrl;
    }

    public void clearProfileUrl() {
        this.profileUrl = null;
    }

    public void blockChat() {
        this.chatBlocked = true;
    }

    public void unblockChat() {
        this.chatBlocked = false;
    }
}
