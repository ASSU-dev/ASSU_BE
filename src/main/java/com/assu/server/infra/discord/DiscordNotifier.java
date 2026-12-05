package com.assu.server.infra.discord;

import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.http.MediaType;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Slf4j
@Component
public class DiscordNotifier {

    static final String WEBHOOK_PATH_TEMPLATE = "/api/webhooks/{id}/{token}";
    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    static final Duration READ_TIMEOUT = Duration.ofSeconds(3);
    static final int QUEUE_CAPACITY = 100;

    private static final Pattern WEBHOOK_URL = Pattern.compile("^(https?://[^/]+)/api/webhooks/([^/]+)/([^/?#]+)/?$");

    private final RestClient restClient;
    private final WebhookTarget webhookTarget;
    private final ThreadPoolTaskExecutor executor;

    public DiscordNotifier(
            RestClient.Builder builder, @Value("${discord.webhook.service-alert:}") String serviceAlertWebhookUrl) {
        ClientHttpRequestFactorySettings settings = ClientHttpRequestFactorySettings.defaults()
                .withConnectTimeout(CONNECT_TIMEOUT)
                .withReadTimeout(READ_TIMEOUT);
        this.restClient = builder.requestFactory(
                        ClientHttpRequestFactoryBuilder.detect().build(settings))
                .build();
        this.webhookTarget = WebhookTarget.parse(serviceAlertWebhookUrl);
        this.executor = createExecutor();
    }

    public void send(String message) {
        if (webhookTarget == null) {
            return;
        }
        executor.execute(() -> post(message));
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }

    private void post(String message) {
        try {
            restClient
                    .post()
                    .uri(webhookTarget.origin() + WEBHOOK_PATH_TEMPLATE, webhookTarget.id(), webhookTarget.token())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("content", message))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("[Discord] 알림 전송 실패 message={}", message, e);
        }
    }

    private static ThreadPoolTaskExecutor createExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(QUEUE_CAPACITY);
        executor.setThreadNamePrefix("discord-notifier-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(5);
        executor.setRejectedExecutionHandler(
                (task, pool) -> log.warn("[Discord] 전송 대기열이 가득 차 알림을 버립니다 capacity={}", QUEUE_CAPACITY));
        executor.initialize();
        return executor;
    }

    private record WebhookTarget(String origin, String id, String token) {

        static WebhookTarget parse(String url) {
            if (url == null || url.isBlank()) {
                return null;
            }
            Matcher matcher = WEBHOOK_URL.matcher(url.strip());
            if (!matcher.matches()) {
                log.warn("[Discord] 웹훅 URL 형식이 올바르지 않아 알림을 보내지 않습니다");
                return null;
            }
            return new WebhookTarget(matcher.group(1), matcher.group(2), matcher.group(3));
        }
    }
}
