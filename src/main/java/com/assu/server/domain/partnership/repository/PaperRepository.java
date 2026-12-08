package com.assu.server.domain.partnership.repository;

import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.partnership.entity.Paper;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaperRepository extends JpaRepository<Paper, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Paper p WHERE p.id = :paperId")
    Optional<Paper> findWithLockById(@Param("paperId") Long paperId);

    @Query("SELECT p FROM Paper p " + "WHERE p.store.id = :storeId "
            + "AND p.admin.id = :adminId "
            + "AND p.isActivated = :status")
    List<Paper> findByStoreIdAndAdminIdAndStatus(
            @Param("storeId") Long storeId, @Param("adminId") Long adminId, @Param("status") ActivationStatus status);

    // Admin 기준 (ACTIVE)
    List<Paper> findByAdmin_IdAndIsActivated(Long adminId, ActivationStatus status, Sort sort);

    @Query(value = """
        SELECT p FROM Paper p
        JOIN FETCH p.admin a
        JOIN FETCH p.store s
        WHERE a.id = :adminId
          AND p.isActivated = :status
        """, countQuery = """
        SELECT COUNT(p) FROM Paper p
        WHERE p.admin.id = :adminId
          AND p.isActivated = :status
          AND p.store IS NOT NULL
        """)
    Page<Paper> findWithStoreByAdminIdAndStatus(
            @Param("adminId") Long adminId, @Param("status") ActivationStatus status, Pageable pageable);

    boolean existsByAdmin_IdAndPartner_IdAndIsActivatedIn(
            Long adminId, Long partnerId, List<ActivationStatus> statuses);

    Optional<Paper> findTopByAdmin_IdAndPartner_IdAndIsActivatedInOrderByIdDesc(
            Long adminId, Long partnerId, List<ActivationStatus> statuses);

    // Admin 기준 (SUSPEND)
    @Query(
            " select p from Paper p left join fetch p.partner pt left join fetch p.store s where p.isActivated = :status and p.admin.id = :adminId and p.partner is null order by p.createdAt desc")
    List<Paper> findAllSuspendedByAdminWithNoPartner(
            @Param("status") ActivationStatus status, @Param("adminId") Long adminId);

    // Partner 기준 (ACTIVE)
    List<Paper> findByPartner_IdAndIsActivated(Long partnerId, ActivationStatus status, Sort sort);

    @Query(value = """
        SELECT p FROM Paper p
        JOIN FETCH p.admin a
        LEFT JOIN FETCH p.store s
        WHERE p.partner.id = :partnerId
          AND p.isActivated = :status
        """, countQuery = """
        SELECT COUNT(p) FROM Paper p
        WHERE p.partner.id = :partnerId
          AND p.isActivated = :status
          AND p.admin IS NOT NULL
        """)
    Page<Paper> findWithAdminByPartnerIdAndStatus(
            @Param("partnerId") Long partnerId, @Param("status") ActivationStatus status, Pageable pageable);

    long countByStore_Id(Long storeId);

    @Query(value = """
        SELECT p FROM Paper p
        JOIN FETCH p.admin a
        JOIN FETCH p.store s
        WHERE s.id = :storeId
          AND p.isActivated = :status
        """, countQuery = """
        SELECT COUNT(p) FROM Paper p
        WHERE p.store.id = :storeId
          AND p.isActivated = :status
          AND p.admin IS NOT NULL
        """)
    Page<Paper> findWithAdminByStoreIdAndStatus(
            @Param("storeId") Long storeId, @Param("status") ActivationStatus status, Pageable pageable);

    @Query(value = """
        SELECT p FROM Paper p
        JOIN FETCH p.admin a
        JOIN FETCH p.store s
        """, countQuery = """
        SELECT COUNT(p) FROM Paper p
        WHERE p.admin IS NOT NULL
          AND p.store IS NOT NULL
        """)
    Page<Paper> findAllWithAdminAndStore(Pageable pageable);

    @Query("""
        SELECT p FROM Paper p
        WHERE p.admin.id IN :adminIds
          AND p.isActivated = :status
          AND p.partnershipPeriodStart <= :today
          AND p.partnershipPeriodEnd >= :today
    """)
    List<Paper> findActivePapersByAdminIds(
            @Param("adminIds") List<Long> adminIds,
            @Param("today") LocalDate today,
            @Param("status") ActivationStatus status);

    @Query("""
        SELECT p FROM Paper p
        WHERE p.admin.id = :adminId
          AND p.partner.id IN :partnerIds
          AND p.isActivated = :status
        """)
    List<Paper> findByAdminIdAndPartnerIdInAndIsActivated(
            @Param("adminId") Long adminId,
            @Param("partnerIds") List<Long> partnerIds,
            @Param("status") ActivationStatus status);

    @Query("""
        SELECT p FROM Paper p
        WHERE p.admin.id IN :adminIds
          AND p.partner.id = :partnerId
          AND p.isActivated = :status
        """)
    List<Paper> findByAdminIdInAndPartnerIdAndIsActivated(
            @Param("adminIds") List<Long> adminIds,
            @Param("partnerId") Long partnerId,
            @Param("status") ActivationStatus status);

    @Modifying
    @Query("""
        UPDATE Paper p
        SET p.isActivated = :inactiveStatus
        WHERE p.partnershipPeriodEnd < :today
          AND p.isActivated = :activeStatus
    """)
    void updatePaperStatus(
            @Param("today") LocalDate today,
            @Param("inactiveStatus") ActivationStatus inactiveStatus,
            @Param("activeStatus") ActivationStatus activeStatus);

    String RESTORABLE_AFTER_WITHDRAWAL = """
          AND p.statusBeforeWithdrawal IS NOT NULL
          AND (p.admin IS NULL
               OR p.admin.id NOT IN (SELECT am.id FROM Member am WHERE am.deletedAt IS NOT NULL))
          AND (p.partner IS NULL
               OR p.partner.id NOT IN (SELECT pm.id FROM Member pm WHERE pm.deletedAt IS NOT NULL))
          AND (p.store IS NULL
               OR p.store.id NOT IN (SELECT ws.id FROM Store ws JOIN ws.partner wp JOIN wp.member wm
                                     WHERE wm.deletedAt IS NOT NULL))
        """;

    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE Paper p
        SET p.statusBeforeWithdrawal = COALESCE(p.statusBeforeWithdrawal, p.isActivated),
            p.isActivated = :inactiveStatus
        WHERE (p.partner.id = :partnerId
               OR p.store.id IN (SELECT s.id FROM Store s WHERE s.partner.id = :partnerId))
          AND p.isActivated IN :targetStatuses
    """)
    void deactivateByPartnerWithdrawal(
            @Param("partnerId") Long partnerId,
            @Param("targetStatuses") List<ActivationStatus> targetStatuses,
            @Param("inactiveStatus") ActivationStatus inactiveStatus);

    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE Paper p
        SET p.statusBeforeWithdrawal = COALESCE(p.statusBeforeWithdrawal, p.isActivated),
            p.isActivated = :inactiveStatus
        WHERE p.admin.id = :adminId
          AND p.isActivated IN :targetStatuses
    """)
    void deactivateByAdminWithdrawal(
            @Param("adminId") Long adminId,
            @Param("targetStatuses") List<ActivationStatus> targetStatuses,
            @Param("inactiveStatus") ActivationStatus inactiveStatus);

    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE Paper p
        SET p.isActivated = CASE
                WHEN p.statusBeforeWithdrawal = :activeStatus AND p.partnershipPeriodEnd < :today
                    THEN :inactiveStatus
                ELSE p.statusBeforeWithdrawal
            END,
            p.statusBeforeWithdrawal = null
        WHERE (p.partner.id = :partnerId
               OR p.store.id IN (SELECT s.id FROM Store s WHERE s.partner.id = :partnerId))
        """ + RESTORABLE_AFTER_WITHDRAWAL)
    void restoreByPartnerRestoration(
            @Param("partnerId") Long partnerId,
            @Param("today") LocalDate today,
            @Param("activeStatus") ActivationStatus activeStatus,
            @Param("inactiveStatus") ActivationStatus inactiveStatus);

    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE Paper p
        SET p.isActivated = CASE
                WHEN p.statusBeforeWithdrawal = :activeStatus AND p.partnershipPeriodEnd < :today
                    THEN :inactiveStatus
                ELSE p.statusBeforeWithdrawal
            END,
            p.statusBeforeWithdrawal = null
        WHERE p.admin.id = :adminId
        """ + RESTORABLE_AFTER_WITHDRAWAL)
    void restoreByAdminRestoration(
            @Param("adminId") Long adminId,
            @Param("today") LocalDate today,
            @Param("activeStatus") ActivationStatus activeStatus,
            @Param("inactiveStatus") ActivationStatus inactiveStatus);

    @Query("""
        SELECT p.id FROM Paper p
        WHERE p.partner.id = :partnerId
           OR p.store.id IN (SELECT s.id FROM Store s WHERE s.partner.id = :partnerId)
    """)
    List<Long> findIdsByPartnerParty(@Param("partnerId") Long partnerId);

    @Query("SELECT p.id FROM Paper p WHERE p.admin.id = :adminId")
    List<Long> findIdsByAdminId(@Param("adminId") Long adminId);

    @Query("SELECT p.contractImageKey FROM Paper p WHERE p.id IN :paperIds AND p.contractImageKey IS NOT NULL")
    List<String> findContractImageKeysByIdIn(@Param("paperIds") Collection<Long> paperIds);

    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE Paper p
        SET p.admin = null,
            p.isActivated = :inactiveStatus,
            p.statusBeforeWithdrawal = null,
            p.contractImageKey = null
        WHERE p.id IN :paperIds
    """)
    void detachDeletedAdmin(
            @Param("paperIds") Collection<Long> paperIds, @Param("inactiveStatus") ActivationStatus inactiveStatus);

    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE Paper p
        SET p.partner = null,
            p.isActivated = :inactiveStatus,
            p.statusBeforeWithdrawal = null,
            p.contractImageKey = null
        WHERE p.id IN :paperIds
    """)
    void detachDeletedPartner(
            @Param("paperIds") Collection<Long> paperIds, @Param("inactiveStatus") ActivationStatus inactiveStatus);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM Paper p WHERE p.id IN :paperIds")
    void deleteAllByIdIn(@Param("paperIds") Collection<Long> paperIds);
}
