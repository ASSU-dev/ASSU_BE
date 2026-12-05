package com.assu.server.domain.certification.controller;

import com.assu.server.domain.certification.dto.CertificationProgressResponseDTO;
import com.assu.server.domain.certification.dto.GroupSessionRequestDTO;
import com.assu.server.domain.certification.service.CertificationService;
import com.assu.server.global.exception.GeneralException;
import com.assu.server.global.util.PrincipalDetails;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.swagger.v3.oas.annotations.Operation;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

@Slf4j
@Controller // STOMP 메시지 처리를 위한 컨트롤러
@RequiredArgsConstructor
@Component
@RequestMapping("/app")
public class GroupCertificationController {

    private final CertificationService certificationService;
    private final MeterRegistry meterRegistry;

    @MessageMapping("/certify")
    @Operation(
            summary = "그룹 인증 요청 WebSocket API",
            description =
                    "# [v1.0 (2025-12-23)](https://clumsy-seeder-416.notion.site/x-22b1197c19ed801d99b1ddb7c5d7ee26?source=copy_link)\n"
                            + "- WebSocket을 통해 그룹 인증 요청을 보냅니다.\n"
                            + "- 로그인 필요\n"
                            + "- Payload는 JSON 형식입니다.\n\n"
                            + "**Request Payload:**\n"
                            + "  - `adminId` (Long, required): 인증하고자 하는 제휴의 관리자 ID\n"
                            + "  - `sessionId` (Long, required): 인증하고자 하는 그룹 세션 ID\n\n")
    public CertificationProgressResponseDTO certifyGroup(@Payload GroupSessionRequestDTO dto, Principal principal) {
        if (principal instanceof UsernamePasswordAuthenticationToken) {
            UsernamePasswordAuthenticationToken auth = (UsernamePasswordAuthenticationToken) principal;
            PrincipalDetails principalDetails = (PrincipalDetails) auth.getPrincipal();

            Timer.Sample sample = Timer.start(meterRegistry);
            try {
                log.info(
                        "### SUCCESS ### 인증 요청 메시지 수신 - user: {}, adminId: {}, sessionId: {}",
                        principalDetails.getUsername(),
                        dto.adminId(),
                        dto.sessionId());

                if (principalDetails != null) {
                    return certificationService.handleCertification(dto, principalDetails.getMember());
                }
            } catch (Exception e) {
                log.error("### ERROR ### 인증 처리 중 오류 발생: {}", e.getMessage(), e);
                if (isUnexpected(e)) {
                    meterRegistry
                            .counter("certification.group.result", "result", "failure", "reason", "unexpected")
                            .increment();
                }
            } finally {
                sample.stop(meterRegistry.timer("certification.group.duration"));
            }
        }
        return null;
    }

    // 4xx GeneralException은 서비스가 사유별로 이미 집계하므로, 그 외 예외와 5xx만 unexpected로 센다
    private boolean isUnexpected(Exception e) {
        if (e instanceof GeneralException generalException) {
            return generalException.getErrorReasonHttpStatus().getHttpStatus().is5xxServerError();
        }
        return true;
    }
}
