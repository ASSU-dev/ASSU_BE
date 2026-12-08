package com.assu.server.domain.student.service;

import com.assu.server.domain.notification.entity.enums.NotificationType;
import com.assu.server.domain.notification.service.NotificationCommandService;
import com.assu.server.domain.student.dto.RecommendationCandidateDTO;
import com.assu.server.domain.student.entity.RecommendationSchedule;
import com.assu.server.domain.student.repository.RecommendationScheduleRepository;
import com.assu.server.domain.student.repository.UserPaperRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

// 수신자별로 알림 저장이 따로 커밋되도록 클래스에 트랜잭션을 걸지 않는다 (한 명 실패가 전체 롤백으로 번지지 않게)
@Slf4j
@Service
public class RecommendationNotificationService {

    private static final int DAYS_PER_WEEK = 7;

    private final UserPaperRepository userPaperRepository;
    private final RecommendationScheduleRepository recommendationScheduleRepository;
    private final NotificationCommandService notificationCommandService;
    private final TransactionTemplate transactionTemplate;
    private final long dailyLimit;
    private final int weeklyLimit;
    private final int activeWithinDays;

    public RecommendationNotificationService(
            UserPaperRepository userPaperRepository,
            RecommendationScheduleRepository recommendationScheduleRepository,
            NotificationCommandService notificationCommandService,
            TransactionTemplate transactionTemplate,
            @Value("${assu.recommendation.daily-limit:1}") long dailyLimit,
            @Value("${assu.recommendation.weekly-limit:2}") int weeklyLimit,
            @Value("${assu.recommendation.active-within-days:14}") int activeWithinDays) {
        this.userPaperRepository = userPaperRepository;
        this.recommendationScheduleRepository = recommendationScheduleRepository;
        this.notificationCommandService = notificationCommandService;
        this.transactionTemplate = transactionTemplate;
        this.dailyLimit = dailyLimit;
        this.weeklyLimit = weeklyLimit;
        this.activeWithinDays = activeWithinDays;
    }

    public int sendDueRecommendations(LocalDateTime now) {
        List<RecommendationSchedule> schedules = recommendationScheduleRepository.findAllEnabledOn(now.toLocalDate());
        int slotsPerWeek = schedules.size() * DAYS_PER_WEEK;
        int totalSentCount = 0;
        for (RecommendationSchedule schedule : schedules) {
            if (schedule.sendHourOn(now.toLocalDate()) != now.getHour()) {
                continue;
            }
            int sentCount = send(schedule, now, slotsPerWeek);
            transactionTemplate.executeWithoutResult(
                    status -> recommendationScheduleRepository.updateSentRecord(schedule.getId(), now, sentCount));
            log.info("[Recommendation] 추천 알림 발송 scheduleId={} count={}", schedule.getId(), sentCount);
            totalSentCount += sentCount;
        }
        return totalSentCount;
    }

    // 한 주의 발송 기회(일정 수 × 7일) 중 주간 상한만큼만 뽑히도록 학생·일정·날짜를 시드로 추첨한다.
    // 일정이 점심·저녁 두 개면 회차마다 2/14 확률이라 학생은 한 주에 평균 두 번, 점심이나 저녁 중 임의 회차에 받는다
    static boolean isPicked(Long memberId, Long scheduleId, LocalDate date, int slotsPerWeek, int weeklyLimit) {
        long seed = memberId * 1_000_003L + scheduleId * 31 + date.toEpochDay();
        return new SplittableRandom(seed).nextInt(slotsPerWeek) < weeklyLimit;
    }

    // ponytail: 후보(학생×가게)를 한 번에 메모리로 읽고 한 명씩 저장한다. 학생 수가 수만 명을 넘으면 페이지 단위 조회·배치 저장으로 바꾼다
    private int send(RecommendationSchedule schedule, LocalDateTime now, int slotsPerWeek) {
        Map<Long, List<RecommendationCandidateDTO>> candidatesByMember = userPaperRepository
                .findRecommendationCandidates(
                        schedule.getStoreCategory(),
                        NotificationType.RECOMMENDATION,
                        now.minusDays(activeWithinDays),
                        now.toLocalDate().atStartOfDay(),
                        dailyLimit,
                        now.minusDays(DAYS_PER_WEEK),
                        weeklyLimit)
                .stream()
                .collect(Collectors.groupingBy(RecommendationCandidateDTO::memberId));

        int sentCount = 0;
        for (Map.Entry<Long, List<RecommendationCandidateDTO>> entry : candidatesByMember.entrySet()) {
            if (!isPicked(entry.getKey(), schedule.getId(), now.toLocalDate(), slotsPerWeek, weeklyLimit)) {
                continue;
            }
            List<RecommendationCandidateDTO> candidates = entry.getValue();
            RecommendationCandidateDTO picked =
                    candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
            try {
                boolean sent = notificationCommandService.sendRecommendation(
                        picked.memberId(),
                        picked.storeId(),
                        schedule.titleFor(picked.storeName()),
                        schedule.bodyFor(picked.storeName()));
                if (sent) {
                    sentCount++;
                }
            } catch (RuntimeException e) {
                log.warn("[Recommendation] 추천 알림 저장 실패 memberId={}", picked.memberId(), e);
            }
        }
        return sentCount;
    }
}
