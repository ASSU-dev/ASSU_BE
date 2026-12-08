package com.assu.server.domain.backoffice.service;

import com.assu.server.domain.backoffice.dto.BackofficeRecommendationScheduleListResponseDTO;
import com.assu.server.domain.backoffice.dto.BackofficeRecommendationScheduleRequestDTO;
import com.assu.server.domain.backoffice.dto.BackofficeRecommendationScheduleResponseDTO;
import com.assu.server.domain.student.entity.RecommendationSchedule;
import com.assu.server.domain.student.repository.RecommendationScheduleRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.GeneralException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class BackofficeRecommendationScheduleService {

    private final RecommendationScheduleRepository recommendationScheduleRepository;
    private final boolean isSchedulerEnabled;
    private final long dailyLimit;
    private final int weeklyLimit;
    private final int activeWithinDays;

    public BackofficeRecommendationScheduleService(
            RecommendationScheduleRepository recommendationScheduleRepository,
            @Value("${assu.recommendation.enabled:false}") boolean isSchedulerEnabled,
            @Value("${assu.recommendation.daily-limit:1}") long dailyLimit,
            @Value("${assu.recommendation.weekly-limit:2}") int weeklyLimit,
            @Value("${assu.recommendation.active-within-days:14}") int activeWithinDays) {
        this.recommendationScheduleRepository = recommendationScheduleRepository;
        this.isSchedulerEnabled = isSchedulerEnabled;
        this.dailyLimit = dailyLimit;
        this.weeklyLimit = weeklyLimit;
        this.activeWithinDays = activeWithinDays;
    }

    public BackofficeRecommendationScheduleListResponseDTO getSchedules() {
        return new BackofficeRecommendationScheduleListResponseDTO(
                isSchedulerEnabled,
                dailyLimit,
                weeklyLimit,
                activeWithinDays,
                recommendationScheduleRepository.findAllByOrderByIdDesc().stream()
                        .map(BackofficeRecommendationScheduleResponseDTO::from)
                        .toList());
    }

    @Transactional
    public BackofficeRecommendationScheduleResponseDTO createSchedule(
            BackofficeRecommendationScheduleRequestDTO request) {
        validatePeriod(request);
        RecommendationSchedule schedule = recommendationScheduleRepository.save(new RecommendationSchedule(
                request.name(),
                request.startDate(),
                request.endDate(),
                request.sendHour(),
                request.notificationTitle(),
                request.notificationBody(),
                request.storeCategory(),
                request.isEnabled()));
        return BackofficeRecommendationScheduleResponseDTO.from(schedule);
    }

    @Transactional
    public BackofficeRecommendationScheduleResponseDTO updateSchedule(
            Long scheduleId, BackofficeRecommendationScheduleRequestDTO request) {
        validatePeriod(request);
        RecommendationSchedule schedule = findSchedule(scheduleId);
        schedule.update(
                request.name(),
                request.startDate(),
                request.endDate(),
                request.sendHour(),
                request.notificationTitle(),
                request.notificationBody(),
                request.storeCategory(),
                request.isEnabled());
        return BackofficeRecommendationScheduleResponseDTO.from(schedule);
    }

    @Transactional
    public void deleteSchedule(Long scheduleId) {
        recommendationScheduleRepository.delete(findSchedule(scheduleId));
    }

    private RecommendationSchedule findSchedule(Long scheduleId) {
        return recommendationScheduleRepository
                .findById(scheduleId)
                .orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_RECOMMENDATION_SCHEDULE));
    }

    private void validatePeriod(BackofficeRecommendationScheduleRequestDTO request) {
        if (request.endDate().isBefore(request.startDate())) {
            throw new GeneralException(ErrorStatus.INVALID_RECOMMENDATION_SCHEDULE_PERIOD);
        }
    }
}
