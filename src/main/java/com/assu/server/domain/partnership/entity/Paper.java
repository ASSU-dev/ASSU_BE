package com.assu.server.domain.partnership.entity;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.common.entity.BaseEntity;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.DatabaseException;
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
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(indexes = @Index(name = "idx_paper_activated_period_end", columnList = "is_activated, partnership_period_end"))
@Getter
@NoArgsConstructor
@Builder
@AllArgsConstructor
public class Paper extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDate partnershipPeriodStart;

    private LocalDate partnershipPeriodEnd;

    @Enumerated(EnumType.STRING)
    private ActivationStatus isActivated;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "admin_id")
    private Admin admin;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "partner_id")
    private Partner partner;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_id")
    private Store store;

    @Column(name = "contract_image_key", length = 512)
    private String contractImageKey;

    // 학생회 탈퇴로 비활성화된 경우도 함께 기록하지만 스키마 변경을 피하려 기존 컬럼명을 유지한다
    @Enumerated(EnumType.STRING)
    @Column(name = "status_before_partner_withdrawal")
    private ActivationStatus statusBeforeWithdrawal;

    public void updateContractImageKey(String key) {
        this.contractImageKey = key;
    }

    // 탈퇴 당사자의 제휴는 종료만 허용하고, 수동 종료가 복구보다 우선하도록 기록을 지운다
    public void changeStatus(ActivationStatus nextStatus) {
        // 탈퇴 전 상태 기록이 없는 경우(탈퇴 당시 이미 종료, 탈퇴 기간 중 종료)도 막도록 당사자 탈퇴 여부를 직접 본다
        if (nextStatus != ActivationStatus.INACTIVE) {
            if (isOwnedByWithdrawnPartner()) {
                throw new DatabaseException(ErrorStatus.WITHDRAWN_PARTNER_PAPER);
            }
            if (isOwnedByWithdrawnAdmin()) {
                throw new DatabaseException(ErrorStatus.WITHDRAWN_ADMIN_PAPER);
            }
        }
        this.isActivated = nextStatus;
        this.statusBeforeWithdrawal = null;
    }

    private boolean isOwnedByWithdrawnPartner() {
        return isWithdrawn(partner) || (store != null && isWithdrawn(store.getPartner()));
    }

    private boolean isOwnedByWithdrawnAdmin() {
        return admin != null && admin.getMember() != null && admin.getMember().isWithdrawn();
    }

    private static boolean isWithdrawn(Partner owner) {
        return owner != null && owner.isWithdrawn();
    }

    public void changePartnershipPeriod(LocalDate start, LocalDate end) {
        this.partnershipPeriodStart = start;
        this.partnershipPeriodEnd = end;
    }
}
