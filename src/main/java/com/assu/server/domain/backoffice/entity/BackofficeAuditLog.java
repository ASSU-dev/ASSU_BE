package com.assu.server.domain.backoffice.entity;

import com.assu.server.domain.backoffice.entity.enums.BackofficeAuditStatus;
import com.assu.server.domain.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "backoffice_audit_log")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class BackofficeAuditLog extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long backofficeMemberId;

    @Column(nullable = false, length = 16)
    private String httpMethod;

    @Column(nullable = false, length = 512)
    private String requestUri;

    @Column(nullable = false, length = 255)
    private String handler;

    @Column(length = 64)
    private String action;

    @Column(length = 128)
    private String targetResourceId;

    @Column(length = 64)
    private String clientIp;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private BackofficeAuditStatus status;

    private Integer httpStatusCode;

    private Long durationMs;

    @Column(length = 500)
    private String errorMessage;
}
