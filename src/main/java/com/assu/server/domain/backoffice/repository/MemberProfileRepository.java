package com.assu.server.domain.backoffice.repository;

import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberProfileRepository extends org.springframework.data.repository.Repository<Member, Long> {

    @Query("""
            SELECT new com.assu.server.domain.backoffice.repository.MemberProfileRow(m, s, a, p, b, sa, ca, st.id)
            FROM Member m
            LEFT JOIN Student s ON s.id = m.id
            LEFT JOIN Admin a ON a.id = m.id
            LEFT JOIN Partner p ON p.id = m.id
            LEFT JOIN BackofficeUser b ON b.id = m.id
            LEFT JOIN SSUAuth sa ON sa.id = m.id
            LEFT JOIN CommonAuth ca ON ca.id = m.id
            LEFT JOIN Store st ON st.partner.id = m.id
            WHERE m.id = :id
            """)
    Optional<MemberProfileRow> findByMemberId(@Param("id") Long id);

    @Query("""
            SELECT new com.assu.server.domain.backoffice.repository.MemberProfileRow(m, s, a, p, b, sa, ca, st.id)
            FROM Member m
            LEFT JOIN Student s ON s.id = m.id
            LEFT JOIN Admin a ON a.id = m.id
            LEFT JOIN Partner p ON p.id = m.id
            LEFT JOIN BackofficeUser b ON b.id = m.id
            LEFT JOIN SSUAuth sa ON sa.id = m.id
            LEFT JOIN CommonAuth ca ON ca.id = m.id
            LEFT JOIN Store st ON st.partner.id = m.id
            WHERE m.id IN :ids
            """)
    List<MemberProfileRow> findAllByMemberIdIn(@Param("ids") Collection<Long> ids);

    @Query(value = """
                    SELECT new com.assu.server.domain.backoffice.repository.MemberProfileRow(m, s, a, p, b, sa, ca, st.id)
                    FROM Member m
                    LEFT JOIN Student s ON s.id = m.id
                    LEFT JOIN Admin a ON a.id = m.id
                    LEFT JOIN Partner p ON p.id = m.id
                    LEFT JOIN BackofficeUser b ON b.id = m.id
                    LEFT JOIN SSUAuth sa ON sa.id = m.id
                    LEFT JOIN CommonAuth ca ON ca.id = m.id
                    LEFT JOIN Store st ON st.partner.id = m.id
                    WHERE m.role <> com.assu.server.domain.common.enums.UserRole.BACKOFFICE
                      AND (:role IS NULL OR m.role = :role)
                      AND (:status IS NULL OR m.isActivated = :status)
                      AND (
                        :deletedFilter IS NULL
                        OR (:deletedFilter = TRUE AND m.deletedAt IS NOT NULL)
                        OR (:deletedFilter = FALSE AND m.deletedAt IS NULL)
                      )
                    """, countQuery = """
                    SELECT COUNT(m) FROM Member m
                    WHERE m.role <> com.assu.server.domain.common.enums.UserRole.BACKOFFICE
                      AND (:role IS NULL OR m.role = :role)
                      AND (:status IS NULL OR m.isActivated = :status)
                      AND (
                        :deletedFilter IS NULL
                        OR (:deletedFilter = TRUE AND m.deletedAt IS NOT NULL)
                        OR (:deletedFilter = FALSE AND m.deletedAt IS NULL)
                      )
                    """)
    Page<MemberProfileRow> searchMemberSummaries(
            @Param("role") UserRole role,
            @Param("status") ActivationStatus status,
            @Param("deletedFilter") Boolean deletedFilter,
            Pageable pageable);
}
