package com.assu.server.global.filter;

import com.assu.server.global.config.ApiStatementInspector;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class QueryCountLoggingFilter extends OncePerRequestFilter {

    private final int warnThreshold;

    public QueryCountLoggingFilter(@Value("${assu.query-observation.warn-threshold:20}") int warnThreshold) {
        this.warnThreshold = warnThreshold;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        long startedAt = System.currentTimeMillis();
        try {
            filterChain.doFilter(request, response);
        } finally {
            int queryCount = ApiStatementInspector.queryCount(request).get();
            String api = ApiStatementInspector.apiOf(request);
            long elapsedMs = System.currentTimeMillis() - startedAt;
            if (queryCount >= warnThreshold) {
                log.warn("[QUERY_COUNT] api={} queries={} elapsedMs={} suspect=N+1", api, queryCount, elapsedMs);
            } else if (queryCount > 0) {
                log.debug("[QUERY_COUNT] api={} queries={} elapsedMs={}", api, queryCount, elapsedMs);
            }
        }
    }
}
