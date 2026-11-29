package com.assu.server.domain.chat.entity;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.common.entity.BaseEntity;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.partner.entity.Partner;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_chatting_room_admin_partner",
                        columnNames = {"admin_id", "partner_id"}))
@Getter
@NoArgsConstructor
@Builder
@AllArgsConstructor
public class ChattingRoom extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Enumerated(EnumType.STRING)
    private ActivationStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "admin_id")
    private Admin admin;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "partner_id")
    private Partner partner;

    @OneToMany(mappedBy = "chattingRoom", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<Message> messages;

    private String adminViewName;
    private String partnerViewName;

    private int memberCount;

    public void updateStatus(ActivationStatus status) {
        this.status = status;
    }

    public void updateName(String adminViewName, String partnerViewName) {
        this.adminViewName = adminViewName;
        this.partnerViewName = partnerViewName;
    }

    public void updateMemberCount(int memberCount) {
        this.memberCount = memberCount;
    }

    public void removeAdmin() {
        this.admin = null;
    }

    public void removePartner() {
        this.partner = null;
    }

    public static ChattingRoom of(Admin admin, Partner partner) {
        return ChattingRoom.builder().admin(admin).partner(partner).build();
    }
}
