package com.assu.server.domain.common.repository;

import com.assu.server.domain.common.entity.AdminUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdminUserRepository extends JpaRepository<AdminUser, Long> {

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM AdminUser a WHERE a.admin.id = :adminId")
    void deleteAllByAdminId(@Param("adminId") Long adminId);
}
