package com.assu.server.infra.discord;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.observation.DefaultMeterObservationHandler;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class DiscordNotifierTest {

    private static final String WEBHOOK_ID = "1234567890";
    private static final String WEBHOOK_TOKEN = "secret-webhook-token_ABC";

    private HttpServer server;
    private ExecutorService serverExecutor;
    private SimpleMeterRegistry meterRegistry;
    private ObservationRegistry observationRegistry;
    private final List<String> receivedPaths = new CopyOnWriteArrayList<>();
    private final List<String> receivedBodies = new CopyOnWriteArrayList<>();
    private final List<DiscordNotifier> notifiers = new CopyOnWriteArrayList<>();
    private volatile long responseDelayMillis;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serverExecutor = Executors.newCachedThreadPool();
        server.setExecutor(serverExecutor);
        server.createContext("/", this::handle);
        server.start();

        meterRegistry = new SimpleMeterRegistry();
        observationRegistry = ObservationRegistry.create();
        observationRegistry.observationConfig().observationHandler(new DefaultMeterObservationHandler(meterRegistry));
    }

    @AfterEach
    void tearDown() {
        notifiers.forEach(DiscordNotifier::shutdown);
        server.stop(0);
        serverExecutor.shutdownNow();
    }

    @Test
    @DisplayName("웹훅 호출 메트릭의 uri 태그에는 토큰 대신 템플릿이 남는다")
    void send_whenWebhookConfigured_thenUriTagExcludesToken() {
        DiscordNotifier notifier = notifier(webhookUrl());

        notifier.send("알림 메시지");

        await().atMost(Duration.ofSeconds(5))
                .until(() -> meterRegistry.find("http.client.requests").timer() != null);
        assertThat(receivedPaths).containsExactly("/api/webhooks/" + WEBHOOK_ID + "/" + WEBHOOK_TOKEN);
        assertThat(receivedBodies).singleElement().asString().contains("알림 메시지");
        Timer timer = meterRegistry.find("http.client.requests").timer();
        assertThat(timer).isNotNull();
        assertThat(timer.getId().getTag("uri")).isEqualTo(DiscordNotifier.WEBHOOK_PATH_TEMPLATE);
        assertThat(meterRegistry.getMeters())
                .allSatisfy(meter -> assertThat(meter.getId().toString()).doesNotContain(WEBHOOK_TOKEN));
    }

    @Test
    @DisplayName("Discord 응답이 지연되어도 호출 스레드는 바로 반환되고 전송은 read timeout으로 끊긴다")
    void send_whenDiscordResponseDelayed_thenReturnsImmediatelyAndTimesOut() {
        responseDelayMillis = 10_000;
        DiscordNotifier notifier = notifier(webhookUrl());

        long startedAt = System.nanoTime();
        notifier.send("알림 메시지");
        Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);

        assertThat(elapsed).isLessThan(Duration.ofMillis(500));
        await().atMost(DiscordNotifier.READ_TIMEOUT.plusSeconds(3))
                .until(() -> meterRegistry.find("http.client.requests").timer() != null);
        Timer timer = meterRegistry.find("http.client.requests").timer();
        assertThat(timer.getId().getTag("exception")).isNotEqualTo("none");
    }

    @Test
    @DisplayName("웹훅 URL이 비어 있거나 형식이 다르면 요청을 보내지 않는다")
    void send_whenWebhookBlankOrInvalid_thenSkipsRequest() {
        notifier("").send("알림 메시지");
        notifier("http://127.0.0.1:" + server.getAddress().getPort() + "/not-a-webhook")
                .send("알림 메시지");

        assertThat(receivedPaths).isEmpty();
        assertThat(meterRegistry.find("http.client.requests").timer()).isNull();
    }

    private DiscordNotifier notifier(String webhookUrl) {
        DiscordNotifier notifier =
                new DiscordNotifier(RestClient.builder().observationRegistry(observationRegistry), webhookUrl);
        notifiers.add(notifier);
        return notifier;
    }

    private String webhookUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/api/webhooks/" + WEBHOOK_ID + "/"
                + WEBHOOK_TOKEN;
    }

    private void handle(HttpExchange exchange) throws IOException {
        receivedPaths.add(exchange.getRequestURI().getPath());
        try (InputStream body = exchange.getRequestBody()) {
            receivedBodies.add(new String(body.readAllBytes(), StandardCharsets.UTF_8));
        }
        if (responseDelayMillis > 0) {
            try {
                Thread.sleep(responseDelayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        exchange.sendResponseHeaders(204, -1);
        exchange.close();
    }
}
