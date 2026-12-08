package com.assu.server.domain.student.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "assu.recommendation.enabled", havingValue = "true")
public class RecommendationScheduler {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final RecommendationNotificationService recommendationNotificationService;

    @Scheduled(cron = "0 0 9-20 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "recommendation-notification", lockAtMostFor = "PT30M", lockAtLeastFor = "PT5M")
    public void sendDueRecommendations() {
        recommendationNotificationService.sendDueRecommendations(LocalDateTime.now(KST));
    }
}
