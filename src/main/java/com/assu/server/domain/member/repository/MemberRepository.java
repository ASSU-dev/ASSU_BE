package com.assu.server.domain.member.repository;

import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface MemberRepository extends JpaRepository<Member, Long> {
    Optional<Member> findMemberById(Long id);

    List<Member> findByDeletedAtBefore(LocalDateTime deletedAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Member m WHERE m.id = :id")
    Optional<Member> findWithLockById(@Param("id") Long id);

    @Query("SELECT m.id FROM Member m")
    List<Long> findAllIds();

    @Modifying
    @Query("UPDATE Member m SET m.lastActiveAt = :activeAt WHERE m.id = :id")
    void updateLastActiveAt(@Param("id") Long id, @Param("activeAt") LocalDateTime activeAt);

    @Query("SELECT m.id FROM Member m WHERE m.role = :role")
    List<Long> findIdsByRole(@Param("role") UserRole role);
}
