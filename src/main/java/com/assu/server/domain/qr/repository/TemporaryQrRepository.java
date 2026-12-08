package com.assu.server.domain.qr.repository;

import com.assu.server.domain.qr.entity.Qr;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TemporaryQrRepository extends JpaRepository<Qr, Long> {
    List<Qr> findByUserIdOrderByCreatedAtDesc(Long userId);
}
