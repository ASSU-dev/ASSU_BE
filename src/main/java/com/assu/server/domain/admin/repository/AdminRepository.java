package com.assu.server.domain.admin.repository;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.common.entity.enums.Department;
import com.assu.server.domain.common.entity.enums.Major;
import com.assu.server.domain.common.entity.enums.University;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdminRepository extends JpaRepository<Admin, Long> {

    // 엔티티는 제거됐지만 레거시 admin_user 테이블이 admin을 FK로 참조하므로 학생회 삭제 전에 비운다
    @Modifying(flushAutomatically = true)
    @Query(value = "DELETE FROM admin_user WHERE admin_id = :adminId", nativeQuery = true)
    void deleteLegacyAdminUserByAdminId(@Param("adminId") Long adminId);

    boolean existsByPhoneNum(String phoneNum);

    boolean existsByPhoneNumAndMember_DeletedAtIsNull(String phoneNum);

    Optional<Admin> findByIdAndMember_DeletedAtIsNull(Long id);

    @Query("""
		SELECT a FROM Admin a
		WHERE a.university = :university
		  AND a.member.deletedAt IS NULL
		  AND (
		    (a.department IS NULL AND a.major IS NULL) OR
		    (a.department = :department AND a.major IS NULL) OR
		    (a.department = :department AND a.major = :major)
		  )
		""")
    List<Admin> findMatchingAdmins(
            @Param("university") University university,
            @Param("department") Department department,
            @Param("major") Major major);

    // 후보 수 카운트
    @Query("""
        SELECT COUNT(a)
        FROM Admin a
        WHERE a.member.deletedAt IS NULL
          AND NOT EXISTS (
            SELECT 1 FROM Paper pa
            WHERE pa.admin = a
              AND pa.partner.id = :partnerId
              AND pa.isActivated = com.assu.server.domain.common.enums.ActivationStatus.ACTIVE
        )
        """)
    long countPartner(@Param("partnerId") Long partnerId);

    // 랜덤 오프셋 조회
    @Query("""
        SELECT a
        FROM Admin a
        WHERE a.member.deletedAt IS NULL
          AND NOT EXISTS (
            SELECT 1 FROM Paper pa
            WHERE pa.admin = a
              AND pa.partner.id = :partnerId
              AND pa.isActivated = com.assu.server.domain.common.enums.ActivationStatus.ACTIVE
        )
        """)
    List<Admin> findPartnerWithOffset(@Param("partnerId") Long partnerId, Pageable pageable);

    @Query("""
        SELECT a
        FROM Admin a
        LEFT JOIN FETCH a.member m
        WHERE m.deletedAt IS NULL
          AND a.point IS NOT NULL
      AND ST_Contains(ST_GeomFromText(:wkt, 4326), a.point) = true
    """)
    List<Admin> findAllWithinViewportWithMember(@Param("wkt") String wkt, Pageable pageable);

    @Query("""
        SELECT a
        FROM Admin a
        LEFT JOIN FETCH a.member m
        WHERE m.deletedAt IS NULL
          AND a.name LIKE CONCAT('%', :keyword, '%')
        """)
    List<Admin> searchAdminByKeywordWithMember(@Param("keyword") String keyword, Pageable pageable);
}
