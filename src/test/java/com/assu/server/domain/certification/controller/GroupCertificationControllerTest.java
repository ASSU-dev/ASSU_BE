package com.assu.server.domain.certification.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.assu.server.domain.certification.dto.GroupSessionRequestDTO;
import com.assu.server.domain.certification.service.CertificationService;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.GeneralException;
import com.assu.server.global.util.PrincipalDetails;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class GroupCertificationControllerTest {

    private CertificationService certificationService;
    private SimpleMeterRegistry meterRegistry;
    private GroupCertificationController controller;
    private UsernamePasswordAuthenticationToken principal;

    @BeforeEach
    void setUp() {
        certificationService = mock(CertificationService.class);
        meterRegistry = new SimpleMeterRegistry();
        controller = new GroupCertificationController(certificationService, meterRegistry);

        Member member = mock(Member.class);
        when(member.getId()).thenReturn(1L);
        PrincipalDetails principalDetails =
                PrincipalDetails.builder().memberId(1L).member(member).build();
        principal = new UsernamePasswordAuthenticationToken(principalDetails, null);
    }

    @Test
    @DisplayName("5xx GeneralException은 unexpected 실패로 집계한다")
    void certifyGroup_whenServerErrorGeneralException_thenCountsUnexpected() {
        // given
        when(certificationService.handleCertification(any(), any()))
                .thenThrow(new GeneralException(ErrorStatus._INTERNAL_SERVER_ERROR, "인증 세션 참여 결과를 받지 못했습니다."));

        // when
        controller.certifyGroup(new GroupSessionRequestDTO(77L, 100L), principal);

        // then
        assertThat(unexpectedCount()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("4xx GeneralException은 서비스가 사유별로 집계하므로 unexpected로 세지 않는다")
    void certifyGroup_whenClientErrorGeneralException_thenDoesNotCountUnexpected() {
        // given
        when(certificationService.handleCertification(any(), any()))
                .thenThrow(new GeneralException(ErrorStatus.NO_SUCH_SESSION));

        // when
        controller.certifyGroup(new GroupSessionRequestDTO(77L, 100L), principal);

        // then
        assertThat(unexpectedCount()).isZero();
    }

    @Test
    @DisplayName("GeneralException이 아닌 예외는 unexpected 실패로 집계한다")
    void certifyGroup_whenOtherException_thenCountsUnexpected() {
        // given
        when(certificationService.handleCertification(any(), any())).thenThrow(new IllegalStateException("boom"));

        // when
        controller.certifyGroup(new GroupSessionRequestDTO(77L, 100L), principal);

        // then
        assertThat(unexpectedCount()).isEqualTo(1.0);
    }

    private double unexpectedCount() {
        Counter counter = meterRegistry
                .find("certification.group.result")
                .tags("result", "failure", "reason", "unexpected")
                .counter();
        return counter == null ? 0 : counter.count();
    }
}
