package com.assu.server.domain.member.entity;

import com.assu.server.domain.backoffice.entity.BackofficeUser;
import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.auth.entity.CommonAuth;
import com.assu.server.domain.auth.entity.SSUAuth;
import com.assu.server.domain.common.entity.BaseEntity;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.student.entity.Student;
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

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
    private ActivationStatus isActivated;  // ACTIVE, INACTIVE, SUSPEND

    private String profileUrl;

    // 소프트 삭제를 위한 삭제 시점
    private LocalDateTime deletedAt;

    @Column(nullable = false, columnDefinition = "BOOLEAN DEFAULT FALSE")
    @Builder.Default
    private Boolean chatBlocked = false;

    // 역할별 프로필 - 선택적으로 연관
    @OneToOne(mappedBy = "member", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    private Student studentProfile;

    @OneToOne(mappedBy = "member", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    private Admin adminProfile;

    @OneToOne(mappedBy = "member", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    private Partner partnerProfile;

    @OneToOne(mappedBy = "member", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    private BackofficeUser backofficeProfile;

    // 연관관계 (1:1) — 양방향 필요 없으면 아래 필드 제거해도 됨
    @OneToOne(mappedBy = "member", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    private SSUAuth ssuAuth;

    @OneToOne(mappedBy = "member", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    private CommonAuth commonAuth;

    // 역할별 프로필에서 이름(이름/업체명/단체명)을 반환
    public String resolveName() {
        return switch (role) {
            case STUDENT -> studentProfile != null ? studentProfile.getName() : null;
            case ADMIN -> adminProfile != null ? adminProfile.getName() : null;
            case PARTNER -> partnerProfile != null ? partnerProfile.getName() : null;
            case BACKOFFICE -> backofficeProfile != null ? backofficeProfile.getName() : null;
        };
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

    public void linkProfile(Object profile) {
        if (profile instanceof Student s) {
            this.studentProfile = s;
        } else if (profile instanceof Partner p) {
            this.partnerProfile = p;
        } else if (profile instanceof Admin a) {
            this.adminProfile = a;
        } else if (profile instanceof BackofficeUser b) {
            this.backofficeProfile = b;
        }
    }

    public void linkCommonAuth(CommonAuth commonAuth) {
        this.commonAuth = commonAuth;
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
