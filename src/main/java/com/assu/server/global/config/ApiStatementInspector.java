package com.assu.server.global.config;

import com.assu.server.global.filter.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.concurrent.atomic.AtomicInteger;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.slf4j.MDC;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

public class ApiStatementInspector implements StatementInspector {

    public static final String QUERY_COUNT_ATTRIBUTE = ApiStatementInspector.class.getName() + ".queryCount";

    @Override
    public String inspect(String sql) {
        return "/* " + source().replace("*", "") + " */ " + sql;
    }

    private String source() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return "background=" + Thread.currentThread().getName();
        }
        HttpServletRequest request = attributes.getRequest();
        queryCount(request).incrementAndGet();
        return "api=" + apiOf(request) + " reqId=" + MDC.get(RequestIdFilter.MDC_KEY);
    }

    // 핸들러 매핑 전(인증 필터 등)에 나간 쿼리는 경로 패턴이 없어 메서드만 남긴다. 실제 경로 값은 넣지 않는다
    public static String apiOf(HttpServletRequest request) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return request.getMethod() + " " + (pattern != null ? pattern : "(unmapped)");
    }

    public static AtomicInteger queryCount(HttpServletRequest request) {
        if (request.getAttribute(QUERY_COUNT_ATTRIBUTE) instanceof AtomicInteger count) {
            return count;
        }
        AtomicInteger count = new AtomicInteger();
        request.setAttribute(QUERY_COUNT_ATTRIBUTE, count);
        return count;
    }
}
