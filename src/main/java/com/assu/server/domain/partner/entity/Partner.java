package com.assu.server.domain.partner.entity;

import com.assu.server.domain.member.entity.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Point;

@Entity
@Table(indexes = @Index(name = "idx_partner_phone_num", columnList = "phone_num"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class Partner {

    @Id
    private Long id; // member_id와 동일

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "id")
    private Member member;

    @Column(name = "name", length = 255, nullable = false)
    private String name;

    // Todo: 2학기 버전 출시시에 NotNull 처리
    private String phoneNum;

    @Column(name = "is_phone_verified", nullable = false)
    @NotNull
    private Boolean isPhoneVerified;

    @Column(name = "address", length = 255, nullable = false)
    private String address;

    @Column(name = "detail_address", length = 255)
    private String detailAddress;

    private String licenseUrl;

    private Boolean isLicenseVerified;

    private LocalDateTime licenseVerifiedAt;

    @JdbcTypeCode(SqlTypes.GEOMETRY)
    private Point point;

    private double latitude;
    private double longitude;

    public void updateBusinessInfo(
            String name,
            String phoneNum,
            String address,
            String detailAddress,
            String licenseUrl,
            Point point,
            Double latitude,
            Double longitude) {
        this.name = name;
        this.phoneNum = phoneNum;
        this.isPhoneVerified = true;
        this.address = address;
        this.detailAddress = detailAddress;
        this.licenseUrl = licenseUrl;
        this.point = point;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public void verifyLicense(LocalDateTime verifiedAt) {
        this.isLicenseVerified = true;
        this.licenseVerifiedAt = verifiedAt;
    }

    public boolean isWithdrawn() {
        return member != null && member.isWithdrawn();
    }
}
