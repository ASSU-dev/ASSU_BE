package com.assu.server.domain.student.repository;

import com.assu.server.domain.student.entity.RecommendationSchedule;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecommendationScheduleRepository extends JpaRepository<RecommendationSchedule, Long> {

    @Query("""
        SELECT s FROM RecommendationSchedule s
        WHERE s.isEnabled = true AND s.startDate <= :date AND s.endDate >= :date
    """)
    List<RecommendationSchedule> findAllEnabledOn(@Param("date") LocalDate date);

    List<RecommendationSchedule> findAllByOrderByIdDesc();

    // 발송 중 관리자가 바꾼 일정 값을 덮어쓰지 않도록 발송 기록 컬럼만 갱신한다
    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE RecommendationSchedule s
        SET s.lastSentAt = :sentAt, s.lastSentCount = :sentCount
        WHERE s.id = :scheduleId
    """)
    int updateSentRecord(
            @Param("scheduleId") Long scheduleId,
            @Param("sentAt") LocalDateTime sentAt,
            @Param("sentCount") int sentCount);
}
