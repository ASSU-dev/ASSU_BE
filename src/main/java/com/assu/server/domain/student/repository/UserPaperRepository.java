package com.assu.server.domain.student.repository;

import com.assu.server.domain.notification.entity.enums.NotificationType;
import com.assu.server.domain.store.entity.enums.StoreCategory;
import com.assu.server.domain.student.dto.RecommendationCandidateDTO;
import com.assu.server.domain.student.entity.UserPaper;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserPaperRepository extends JpaRepository<UserPaper, Long> {

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM UserPaper u WHERE u.student.id = :studentId")
    void deleteAllByStudentId(@Param("studentId") Long studentId);

    @Modifying(flushAutomatically = true)
    @Query("""
        DELETE FROM UserPaper u
        WHERE u.paper.id IN :paperIds
           OR u.paperContent.id IN (SELECT pc.id FROM PaperContent pc WHERE pc.paper.id IN :paperIds)
    """)
    void deleteAllByPaperIdIn(@Param("paperIds") Collection<Long> paperIds);

    @Query("""
        SELECT up FROM UserPaper up
        JOIN FETCH up.paper p
        JOIN FETCH up.paperContent pc
        LEFT JOIN FETCH p.store s
        LEFT JOIN FETCH p.admin a
        LEFT JOIN FETCH p.partner pt
        LEFT JOIN FETCH pt.member pm
        WHERE up.student.id = :studentId
          AND p.isActivated = com.assu.server.domain.common.enums.ActivationStatus.ACTIVE
          AND (:storeCategory IS NULL OR s.storeCategory = :storeCategory)
          AND (:adminId IS NULL OR a.id = :adminId)
        ORDER BY p.id DESC, up.id ASC
    """)
    List<UserPaper> findActivePartnershipsByStudentId(
            @Param("studentId") Long studentId,
            @Param("storeCategory") StoreCategory storeCategory,
            @Param("adminId") Long adminId);

    @Query("""
        SELECT DISTINCT p.id FROM UserPaper up
        JOIN up.paper p
        JOIN up.paperContent pc
        LEFT JOIN p.store s
        LEFT JOIN p.admin a
        WHERE up.student.id = :studentId
          AND p.isActivated = com.assu.server.domain.common.enums.ActivationStatus.ACTIVE
          AND (:storeCategory IS NULL OR s.storeCategory = :storeCategory)
          AND (:adminId IS NULL OR a.id = :adminId)
        ORDER BY p.id DESC
    """)
    List<Long> findActivePaperIdsByStudentId(
            @Param("studentId") Long studentId,
            @Param("storeCategory") StoreCategory storeCategory,
            @Param("adminId") Long adminId,
            Pageable pageable);

    @Query("""
        SELECT up FROM UserPaper up
        JOIN FETCH up.paper p
        JOIN FETCH up.paperContent pc
        LEFT JOIN FETCH p.store s
        LEFT JOIN FETCH p.admin a
        LEFT JOIN FETCH p.partner pt
        LEFT JOIN FETCH pt.member pm
        WHERE up.student.id = :studentId
          AND p.id IN :paperIds
        ORDER BY p.id DESC, up.id ASC
    """)
    List<UserPaper> findByStudentIdAndPaperIdIn(
            @Param("studentId") Long studentId, @Param("paperIds") Collection<Long> paperIds);

    @Query("""
        SELECT up FROM UserPaper up
        JOIN FETCH up.paper p
        JOIN FETCH p.store s
        LEFT JOIN FETCH p.admin a
        WHERE up.student.id = :studentId
          AND s.id IN :storeIds
          AND p.isActivated = com.assu.server.domain.common.enums.ActivationStatus.ACTIVE
          AND (:storeCategory IS NULL OR s.storeCategory = :storeCategory)
          AND (:adminId IS NULL OR a.id = :adminId)
        ORDER BY p.id DESC, up.id ASC
    """)
    List<UserPaper> findActivePartnershipsByStudentIdAndStoreIds(
            @Param("studentId") Long studentId,
            @Param("storeCategory") StoreCategory storeCategory,
            @Param("adminId") Long adminId,
            @Param("storeIds") Collection<Long> storeIds);

    @Query("""
        SELECT up FROM UserPaper up
        JOIN FETCH up.paper p
        JOIN FETCH up.paperContent pc
        WHERE up.student.id = :studentId
    """)
    List<UserPaper> findByStudentId(@Param("studentId") Long studentId);

    @Query("""
        SELECT DISTINCT new com.assu.server.domain.student.dto.RecommendationCandidateDTO(m.id, s.id, s.name)
        FROM UserPaper up
        JOIN up.student st
        JOIN st.member m
        JOIN up.paper p
        JOIN p.store s
        WHERE p.isActivated = com.assu.server.domain.common.enums.ActivationStatus.ACTIVE
          AND s.isActivate = com.assu.server.domain.common.enums.ActivationStatus.ACTIVE
          AND (:storeCategory IS NULL OR s.storeCategory = :storeCategory)
          AND m.isMarketingTermAgreed = true
          AND m.isActivated = com.assu.server.domain.common.enums.ActivationStatus.ACTIVE
          AND m.deletedAt IS NULL
          AND m.lastActiveAt >= :activeSince
          AND NOT EXISTS (
              SELECT 1 FROM NotificationSetting ns
              WHERE ns.member = m AND ns.type = :notificationType AND ns.enabled = false
          )
          AND (
              SELECT COUNT(n) FROM Notification n
              WHERE n.receiver = m AND n.type = :notificationType AND n.createdAt >= :sentSince
          ) < :dailyLimit
          AND (
              SELECT COUNT(n) FROM Notification n
              WHERE n.receiver = m AND n.type = :notificationType AND n.createdAt >= :weekSince
          ) < :weeklyLimit
    """)
    List<RecommendationCandidateDTO> findRecommendationCandidates(
            @Param("storeCategory") StoreCategory storeCategory,
            @Param("notificationType") NotificationType notificationType,
            @Param("activeSince") LocalDateTime activeSince,
            @Param("sentSince") LocalDateTime sentSince,
            @Param("dailyLimit") long dailyLimit,
            @Param("weekSince") LocalDateTime weekSince,
            @Param("weeklyLimit") long weeklyLimit);
}
