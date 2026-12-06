package com.assu.server.domain.student.repository;

import com.assu.server.domain.student.entity.RecommendationSchedule;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecommendationScheduleRepository extends JpaRepository<RecommendationSchedule, Long> {

    @Query("""
        SELECT s FROM RecommendationSchedule s
        WHERE s.isEnabled = true AND s.startDate <= :date AND s.endDate >= :date
    """)
    List<RecommendationSchedule> findAllEnabledOn(@Param("date") LocalDate date);

    List<RecommendationSchedule> findAllByOrderByIdDesc();
}
