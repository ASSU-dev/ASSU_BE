package com.assu.server.domain.auth.service;

import com.assu.server.domain.auth.dto.common.TokensDTO;
import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.auth.dto.login.CommonLoginRequestDTO;
import com.assu.server.domain.auth.dto.login.LoginResponseDTO;
import com.assu.server.domain.auth.dto.login.RefreshResponseDTO;
import com.assu.server.domain.auth.dto.ssu.USaintAuthResponseDTO;
import com.assu.server.domain.auth.entity.enums.AuthRealm;
import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.domain.auth.security.adapter.RealmAuthAdapter;
import com.assu.server.domain.auth.security.jwt.JwtUtil;
import com.assu.server.domain.auth.security.token.LoginUsernamePasswordAuthenticationToken;
import com.assu.server.domain.auth.security.userdetails.CommonUserDetails;
import com.assu.server.domain.common.entity.enums.EnrollmentStatus;
import com.assu.server.domain.common.entity.enums.Major;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.domain.student.entity.Student;
import com.assu.server.domain.student.repository.StudentRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.GeneralException;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
// BCrypt·외부 호출 동안 DB 커넥션을 잡지 않도록 클래스 레벨 트랜잭션을 두지 않고 필요한 구간만 트랜잭션으로 감싼다
@Slf4j
@RequiredArgsConstructor
public class LoginServiceImpl implements LoginService {

    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final StudentRepository studentRepository;
    private final MemberRepository memberRepository;
    private final UserBasicInfoReader userBasicInfoReader;
    private final MeterRegistry meterRegistry;
    private final LoginAttemptLimiter loginAttemptLimiter;

    private final List<RealmAuthAdapter> realmAuthAdapters;
    private final TransactionTemplate transactionTemplate;

    private RealmAuthAdapter pickAdapter(AuthRealm realm) {
        return realmAuthAdapters.stream()
                .filter(a -> a.supports(realm))
                .findFirst()
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.AUTHORIZATION_EXCEPTION));
    }

    /**
     * 공통(파트너/관리자) 로그인: 이메일/비밀번호 기반.
     * 1) 인증 성공 시 CommonAuth 조회 및 탈퇴 회원 복구
     * 2) JWT 발급: username=email, authRealm=COMMON
     */
    @Override
    public LoginResponseDTO loginCommon(CommonLoginRequestDTO request) {
        loginAttemptLimiter.checkAttempt(request.email());

        Authentication authentication = authenticationManager.authenticate(
                new LoginUsernamePasswordAuthenticationToken(AuthRealm.COMMON, request.email(), request.password()));

        RealmAuthAdapter adapter = pickAdapter(AuthRealm.COMMON);

        // 인증 시 조회한 principal에 status/role이 담겨 있어 추가 조회 없이 검사한다
        CommonUserDetails userDetails = (CommonUserDetails) authentication.getPrincipal();

        // 백오피스 계정은 이 경로에서 비밀번호가 맞아도 실패와 같은 응답을 주고 시도 횟수도 초기화하지 않는다
        if (userDetails.getRole() == UserRole.BACKOFFICE) {
            throw new BadCredentialsException("Backoffice account must use dedicated login");
        }
        loginAttemptLimiter.reset(request.email());

        if (userDetails.getStatus() == ActivationStatus.SUSPEND) {
            throw new CustomAuthException(ErrorStatus.MEMBER_PENDING_APPROVAL);
        }

        // BCrypt 검증 동안 DB 커넥션을 잡지 않도록 인증이 끝난 뒤에만 트랜잭션을 연다
        LoginResponseDTO response = transactionTemplate.execute(status -> {
            Member member = adapter.loadMember(authentication.getName());
            TokensDTO tokens = jwtUtil.issueTokens(
                    member.getId(), authentication.getName(), member.getRole(), adapter.authRealmValue());
            return LoginResponseDTO.from(member, tokens, userBasicInfoReader.read(member));
        });

        meterRegistry.counter("auth.login.result", "result", "success").increment();

        return response;
    }

    /**
     * 숭실대 학생 로그인: 유세인트 인증 결과 기반.
     * 유세인트 호출 동안 DB 커넥션을 잡지 않도록, 인증은 호출 측이 트랜잭션 밖에서 먼저 수행해 결과를 넘긴다.
     * 1) 기존 회원 확인 및 탈퇴 회원 복구
     * 2) Student 정보 업데이트 (유세인트에서 크롤링한 최신 정보로)
     * 3) JWT 발급: username=studentNumber, authRealm=SSU
     */
    @Override
    @Transactional
    public LoginResponseDTO loginSsuStudent(USaintAuthResponseDTO authResponse) {
        // 1) 기존 회원 확인
        RealmAuthAdapter adapter = pickAdapter(AuthRealm.SSU);

        Member member;
        try {
            member = adapter.loadMember(authResponse.studentNumber());
        } catch (CustomAuthException exception) {
            if (exception.getCode() == ErrorStatus.NO_SUCH_MEMBER) {
                throw new CustomAuthException(ErrorStatus.STUDENT_SIGNUP_REQUIRED);
            }
            throw exception;
        }

        // 2) Student 정보 업데이트
        Student student = studentRepository
                .findById(member.getId())
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER));

        Major major = Major.fromDisplayName(authResponse.majorStr());

        student.updateStudentInfo(
                authResponse.name(),
                major,
                major.getDepartment(),
                parseEnrollmentStatus(authResponse.enrollmentStatus()),
                authResponse.yearSemester());

        studentRepository.save(student);
        member.recordActivity(LocalDateTime.now());

        // 3) 토큰 발급
        TokensDTO tokens = jwtUtil.issueTokens(
                member.getId(), authResponse.studentNumber(), member.getRole(), adapter.authRealmValue());

        meterRegistry.counter("auth.login.result", "result", "success").increment();

        return LoginResponseDTO.from(member, tokens, UserBasicInfoDTO.from(student));
    }

    /**
     * Refresh 토큰 재발급(회전).
     * 전제: JwtAuthFilter가 /auth/refresh 에서 Access(만료 허용) 서명 검증 및 컨텍스트 세팅을 이미 수행.
     *
     * 절차:
     * 1) RT 서명/만료 검증(jwtUtil.validateRefreshToken)
     * 2) RT의 Claims 추출(만료 X), memberId/jti/username/role/authRealm 획득
     * 3) Redis 키 "refresh:{memberId}:{jti}" 값 대조와 삭제를 원자적으로 수행(중복 회전 차단)
     * 4) 새 토큰 발급, 짧은 유예 기간 동안 같은 RT 재시도에는 같은 토큰 반환
     */
    @Override
    public RefreshResponseDTO refresh(String refreshToken) {
        io.jsonwebtoken.Claims refreshClaims = jwtUtil.validateTokenOnlySignature(refreshToken);
        if (jwtUtil.isBackofficeAudience(refreshClaims)) {
            throw new GeneralException(ErrorStatus.BACKOFFICE_USE_DEDICATED_LOGIN);
        }

        TokensDTO rotated;
        try {
            rotated = jwtUtil.rotateRefreshToken(refreshToken);
        } catch (RuntimeException e) {
            meterRegistry
                    .counter("auth.refresh.rotate", "result", "failure", "stage", "service")
                    .increment();
            throw e;
        }
        meterRegistry
                .counter("auth.refresh.rotate", "result", "success", "stage", "service")
                .increment();

        Long memberId = ((Number) jwtUtil.validateTokenOnlySignature(rotated.accessToken())
                        .get("userId"))
                .longValue();

        recordActivity(memberId);

        return RefreshResponseDTO.from(memberId, rotated);
    }

    // 접속 시각 기록 실패가 이미 회전된 토큰 응답을 막지 않도록 예외를 삼킨다
    private void recordActivity(Long memberId) {
        try {
            transactionTemplate.executeWithoutResult(
                    status -> memberRepository.updateLastActiveAt(memberId, LocalDateTime.now()));
        } catch (RuntimeException e) {
            log.warn("[Auth] 접속 시각 기록 실패 memberId={}", memberId, e);
        }
    }

    private EnrollmentStatus parseEnrollmentStatus(String status) {
        if (status == null || status.isBlank()) {
            return EnrollmentStatus.ENROLLED;
        }
        if (status.contains("재학")) {
            return EnrollmentStatus.ENROLLED;
        } else if (status.contains("휴학")) {
            return EnrollmentStatus.LEAVE;
        } else if (status.contains("졸업")) {
            return EnrollmentStatus.GRADUATED;
        } else {
            // 기본값은 재학으로 설정
            return EnrollmentStatus.ENROLLED;
        }
    }
}
