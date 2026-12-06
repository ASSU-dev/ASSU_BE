package com.assu.server.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.assu.server.global.filter.QueryCountLoggingFilter;
import com.assu.server.global.filter.RequestIdFilter;
import com.assu.server.support.CommonMockConfig;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.hibernate.SessionFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

@SpringBootTest
@ActiveProfiles("test")
@Import(CommonMockConfig.class)
@ExtendWith(OutputCaptureExtension.class)
class ApiStatementInspectorTest {

    private final ApiStatementInspector inspector = new ApiStatementInspector();

    @Autowired
    private EntityManager em;

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
        MDC.clear();
    }

    @Test
    void sessionFactory_usesApiStatementInspector() {
        SessionFactoryImplementor sessionFactory =
                em.getEntityManagerFactory().unwrap(SessionFactory.class).unwrap(SessionFactoryImplementor.class);

        assertThat(sessionFactory.getSessionFactoryOptions().getStatementInspector())
                .isInstanceOf(ApiStatementInspector.class);
    }

    @Test
    void inspect_inRequest_prependsApiPatternAndRequestIdAndCounts() {
        // given
        MockHttpServletRequest request = mappedRequest("GET", "/stores/{storeId}");
        MDC.put(RequestIdFilter.MDC_KEY, "req-123");

        // when
        String sql = inspector.inspect("select 1");
        inspector.inspect("select 2");

        // then
        assertThat(sql).isEqualTo("/* api=GET /stores/{storeId} reqId=req-123 */ select 1");
        assertThat(ApiStatementInspector.queryCount(request).get()).isEqualTo(2);
    }

    @Test
    void inspect_beforeHandlerMapping_omitsRawPath() {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/stores/42");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        // when
        String sql = inspector.inspect("select 1");

        // then
        assertThat(sql).startsWith("/* api=GET (unmapped) ").doesNotContain("42");
    }

    @Test
    void inspect_wildcardPattern_cannotCloseComment() {
        // given
        mappedRequest("GET", "/files/**/raw");

        // when
        String sql = inspector.inspect("select 1");

        // then
        assertThat(sql.substring(0, sql.indexOf(" select 1"))).containsOnlyOnce("*/");
    }

    @Test
    void inspect_outsideRequest_marksBackgroundThread() {
        RequestContextHolder.resetRequestAttributes();

        assertThat(inspector.inspect("select 1"))
                .isEqualTo("/* background=" + Thread.currentThread().getName() + " */ select 1");
    }

    @Test
    void filter_whenQueryCountReachesThreshold_logsWarn(CapturedOutput output) throws Exception {
        // given
        MockHttpServletRequest request = mappedRequest("GET", "/stores/{storeId}");
        QueryCountLoggingFilter filter = new QueryCountLoggingFilter(3);
        MockFilterChain chain = new MockFilterChain(new HttpServlet() {
            @Override
            protected void service(HttpServletRequest req, HttpServletResponse res) {
                for (int i = 0; i < 3; i++) {
                    inspector.inspect("select " + i);
                }
            }
        });

        // when
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        // then
        assertThat(output.getOut()).contains("[QUERY_COUNT] api=GET /stores/{storeId} queries=3");
    }

    private MockHttpServletRequest mappedRequest(String method, String pattern) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, "/actual/path");
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, pattern);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        return request;
    }
}
