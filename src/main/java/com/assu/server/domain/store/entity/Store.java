package com.assu.server.domain.store.entity;

import com.assu.server.domain.common.entity.BaseEntity;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.store.entity.enums.LinkType;
import com.assu.server.domain.store.entity.enums.StoreCategory;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Point;

@Entity
@Getter
@NoArgsConstructor
@Builder
@AllArgsConstructor
public class Store extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "partner_id")
    private Partner partner;

    private Integer rate;

    @Enumerated(EnumType.STRING)
    private ActivationStatus isActivate;

    private String name;

    private String address;

    private String detailAddress;

    @JdbcTypeCode(SqlTypes.GEOMETRY)
    private Point point;

    private double latitude;
    private double longitude;

    @Enumerated(EnumType.STRING)
    private StoreCategory storeCategory;

    @Enumerated(EnumType.STRING)
    private LinkType linkType;

    public void linkPartner(Partner partner) {
        this.partner = partner;
    }

    public void unlinkWithdrawnPartner() {
        this.partner = null;
        this.isActivate = ActivationStatus.INACTIVE;
    }

    public void relocate(String address, String detailAddress, Double lat, Double lng, Point point) {
        this.address = address;
        this.detailAddress = detailAddress;
        updateGeo(lat, lng, point);
    }

    private void updateGeo(Double lat, Double lng, Point point) {
        this.latitude = lat;
        this.longitude = lng;
        this.point = point;
    }

    public void rename(String name) {
        this.name = name;
    }

    public void changeStatus(ActivationStatus status) {
        this.isActivate = status;
    }

    public void updateRate(int rate) {
        this.rate = rate;
    }
}
