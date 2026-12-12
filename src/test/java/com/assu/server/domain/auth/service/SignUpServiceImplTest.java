package com.assu.server.domain.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.auth.dto.common.TokensDTO;
import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.auth.dto.profile.AdminProfileDTO;
import com.assu.server.domain.auth.dto.profile.PartnerProfileDTO;
import com.assu.server.domain.auth.dto.profile.StudentProfileDTO;
import com.assu.server.domain.auth.dto.signup.AdminSignUpRequestDTO;
import com.assu.server.domain.auth.dto.signup.PartnerSignUpRequestDTO;
import com.assu.server.domain.auth.dto.signup.SignUpResponseDTO;
import com.assu.server.domain.auth.dto.signup.StudentTokenSignUpRequestDTO;
import com.assu.server.domain.auth.dto.signup.common.CommonAuthPayloadDTO;
import com.assu.server.domain.auth.dto.signup.common.CommonInfoPayloadDTO;
import com.assu.server.domain.auth.dto.signup.student.StudentTokenAuthPayloadDTO;
import com.assu.server.domain.auth.dto.ssu.USaintAuthResponseDTO;
import com.assu.server.domain.auth.entity.CommonAuth;
import com.assu.server.domain.auth.entity.SSUAuth;
import com.assu.server.domain.auth.entity.enums.AuthRealm;
import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.domain.auth.repository.CommonAuthRepository;
import com.assu.server.domain.auth.repository.SSUAuthRepository;
import com.assu.server.domain.auth.security.adapter.RealmAuthAdapter;
import com.assu.server.domain.auth.security.jwt.JwtUtil;
import com.assu.server.domain.auth.service.profile.AdminProfileWriter;
import com.assu.server.domain.auth.service.profile.MemberPhoneReader;
import com.assu.server.domain.auth.service.profile.PartnerProfileWriter;
import com.assu.server.domain.auth.service.profile.PartnerStoreLinker;
import com.assu.server.domain.auth.service.profile.StudentProfileWriter;
import com.assu.server.domain.common.dto.SelectedPlacePayloadDTO;
import com.assu.server.domain.common.entity.enums.EnrollmentStatus;
import com.assu.server.domain.common.entity.enums.Major;
import com.assu.server.domain.common.entity.enums.University;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.infra.discord.DiscordNotifier;
import com.assu.server.infra.s3.AmazonS3Manager;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.GeometryFactory;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith(MockitoExtension.class)
class SignUpServiceImplTest {

    private SignUpServiceImpl signUpService;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private StudentProfileWriter studentProfileWriter;

    @Mock
    private PartnerProfileWriter partnerProfileWriter;

    @Mock
    private PartnerStoreLinker partnerStoreLinker;

    @Mock
    private AdminProfileWriter adminProfileWriter;

    @Mock
    private MemberPhoneReader partnerPhoneReader;

    @Mock
    private MemberPhoneReader adminPhoneReader;

    @Mock
    private RealmAuthAdapter realmAuthAdapter;

    @Mock
    private AmazonS3Manager amazonS3Manager;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private SSUAuthRepository ssuAuthRepository;

    @Mock
    private PhoneAuthService phoneAuthService;

    @Mock
    private CommonAuthRepository commonAuthRepository;

    @Mock
    private DiscordNotifier discordNotifier;

    @Mock
    private CommonAuth commonAuth;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private WithdrawalService withdrawalService;

    private static final String PHONE = "01012345678";
    private static final String MASTER_PHONE = "01000000000";
    private static final String EMAIL = "partner@assu.site";
    private static final USaintAuthResponseDTO AUTH_RESPONSE =
            USaintAuthResponseDTO.of("20211438", "홍길동", "재학", "4학년 1학기", "컴퓨터학부");
    private static final UserBasicInfoDTO STUDENT_INFO = UserBasicInfoDTO.of(
            "홍길동", University.SSU, Major.fromDisplayName("컴퓨터학부").getDepartment(), Major.fromDisplayName("컴퓨터학부"));

    @BeforeEach
    void setUp() {
        lenient().when(partnerPhoneReader.role()).thenReturn(UserRole.PARTNER);
        lenient().when(adminPhoneReader.role()).thenReturn(UserRole.ADMIN);
        signUpService = new SignUpServiceImpl(
                memberRepository,
                studentProfileWriter,
                partnerProfileWriter,
                partnerStoreLinker,
                adminProfileWriter,
                List.of(partnerPhoneReader, adminPhoneReader),
                List.of(realmAuthAdapter),
                amazonS3Manager,
                jwtUtil,
                new GeometryFactory(),
                ssuAuthRepository,
                phoneAuthService,
                commonAuthRepository,
                discordNotifier,
                withdrawalService);
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("이미 가입된 학번으로 학생 회원가입을 시도하면 EXISTED_STUDENT 예외가 발생한다")
    void signupSsuStudent_ExistingStudent_ThrowsException() {
        // 1. Given
        StudentTokenSignUpRequestDTO request = studentSignUpRequest(true, true);

        Member member = mock(Member.class);
        when(member.isWithdrawn()).thenReturn(false);

        SSUAuth ssuAuth = mock(SSUAuth.class);
        when(ssuAuth.getMember()).thenReturn(member);
        when(ssuAuthRepository.findByStudentNumber("20211438")).thenReturn(Optional.of(ssuAuth));

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> signUpService.signupSsuStudent(request, AUTH_RESPONSE));

        // 3. Then
        assertEquals(ErrorStatus.EXISTED_STUDENT, exception.getCode());
        verify(member, never()).restore();
        verify(memberRepository, never()).save(any());
        verify(studentProfileWriter, never()).register(any(), any());
    }

    @Test
    @DisplayName("정상적인 학생 회원가입 시 유세인트 학적 정보로 학생 프로필을 만들고 JWT를 발급한다")
    void signupSsuStudent_Success_RegistersProfileFromUSaintAndIssuesTokens() {
        // 1. Given
        when(ssuAuthRepository.findByStudentNumber("20211438")).thenReturn(Optional.empty());
        when(realmAuthAdapter.supports(AuthRealm.SSU)).thenReturn(true);

        Member member = mock(Member.class);
        when(member.getId()).thenReturn(1L);
        when(member.getRole()).thenReturn(UserRole.STUDENT);
        when(memberRepository.save(any())).thenReturn(member);
        when(studentProfileWriter.register(eq(member), any())).thenReturn(STUDENT_INFO);
        when(jwtUtil.issueTokens(1L, "20211438", UserRole.STUDENT, "SSU"))
                .thenReturn(TokensDTO.of("access-token", "refresh-token"));

        // 2. When
        SignUpResponseDTO response = signUpService.signupSsuStudent(studentSignUpRequest(true, true), AUTH_RESPONSE);

        // 3. Then
        ArgumentCaptor<StudentProfileDTO> profileCaptor = ArgumentCaptor.forClass(StudentProfileDTO.class);
        verify(studentProfileWriter).register(eq(member), profileCaptor.capture());
        assertStudentProfileFromUSaint(profileCaptor.getValue());
        verify(realmAuthAdapter).registerCredentials(member, "20211438", "");
        assertEquals("access-token", response.tokens().accessToken());
        assertEquals(STUDENT_INFO, response.basicInfo());
    }

    @Test
    @DisplayName("탈퇴한 학생이 동일 학번으로 재가입하면 기존 계정과 프로필을 복구하고 JWT를 발급한다")
    void signupSsuStudent_WithdrawnStudent_RestoresAccountAndIssuesTokens() {
        // 1. Given
        Member member = stubWithdrawnStudentAccount();

        // 2. When
        SignUpResponseDTO response = signUpService.signupSsuStudent(studentSignUpRequest(true, true), AUTH_RESPONSE);

        // 3. Then
        ArgumentCaptor<StudentProfileDTO> profileCaptor = ArgumentCaptor.forClass(StudentProfileDTO.class);
        verify(member, times(1)).restore();
        verify(memberRepository, times(1)).save(member);
        verify(studentProfileWriter).restore(eq(1L), profileCaptor.capture());
        assertStudentProfileFromUSaint(profileCaptor.getValue());
        verify(studentProfileWriter, never()).register(any(), any());
        verify(realmAuthAdapter, never()).registerCredentials(any(), anyString(), anyString());

        assertEquals(1L, response.memberId());
        assertEquals("access-token", response.tokens().accessToken());
        assertEquals(STUDENT_INFO.major(), response.basicInfo().major());
    }

    @Test
    @DisplayName("탈퇴한 학생이 재가입하면 재가입 요청의 약관 동의값으로 갱신한다")
    void signupSsuStudent_WithdrawnStudent_UpdatesTermAgreements() {
        // 1. Given (마케팅 미동의, 위치 동의)
        Member member = stubWithdrawnStudentAccount();

        // 2. When
        signUpService.signupSsuStudent(studentSignUpRequest(false, true), AUTH_RESPONSE);

        // 3. Then
        verify(member, times(1)).updateTermAgreements(true, false);
    }

    @Test
    @DisplayName("이미 가입된 전화번호로 파트너 회원가입을 시도하면 EXISTED_PHONE 예외가 발생한다")
    void signupPartner_ExistingPhone_ThrowsException() {
        // 1. Given (전화번호 중복 검사에서 걸리므로 나머지 필드는 사용되지 않음)
        PartnerSignUpRequestDTO request = new PartnerSignUpRequestDTO(PHONE, true, true, null, null);
        doThrow(new CustomAuthException(ErrorStatus.EXISTED_PHONE))
                .when(phoneAuthService)
                .assertPhoneNotInUse(PHONE);

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> signUpService.signupPartner(request, null));

        // 3. Then
        assertEquals(ErrorStatus.EXISTED_PHONE, exception.getCode());
        verify(memberRepository, never()).save(any());
        verify(partnerProfileWriter, never()).register(any(), any());
    }

    @Test
    @DisplayName("이미 가입된 전화번호로 관리자 회원가입을 시도하면 EXISTED_PHONE 예외가 발생한다")
    void signupAdmin_ExistingPhone_ThrowsException() {
        // 1. Given
        AdminSignUpRequestDTO request = new AdminSignUpRequestDTO(PHONE, true, true, null, null);
        doThrow(new CustomAuthException(ErrorStatus.EXISTED_PHONE))
                .when(phoneAuthService)
                .assertPhoneNotInUse(PHONE);

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> signUpService.signupAdmin(request, null));

        // 3. Then
        assertEquals(ErrorStatus.EXISTED_PHONE, exception.getCode());
        verify(memberRepository, never()).save(any());
        verify(adminProfileWriter, never()).register(any(), any());
    }

    @Test
    @DisplayName("마스터 번호로 파트너 회원가입하면 즉시 ACTIVE 상태로 가입되고 요청 정보로 업체 프로필을 만든다")
    void signupPartner_MasterPhoneNumber_ActivatesImmediately() {
        // 1. Given
        PartnerSignUpRequestDTO request = partnerSignUpRequest(MASTER_PHONE);
        when(phoneAuthService.isMasterPhoneNumber(MASTER_PHONE)).thenReturn(true);
        when(commonAuthRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        Member savedMember = mock(Member.class);
        when(savedMember.getId()).thenReturn(1L);
        when(savedMember.getRole()).thenReturn(UserRole.PARTNER);
        when(savedMember.getIsActivated()).thenReturn(ActivationStatus.ACTIVE);

        ArgumentCaptor<Member> memberCaptor = ArgumentCaptor.forClass(Member.class);
        when(memberRepository.save(memberCaptor.capture())).thenReturn(savedMember);

        when(realmAuthAdapter.supports(AuthRealm.COMMON)).thenReturn(true);
        when(amazonS3Manager.generateKeyName("partners/1/license", "png")).thenReturn("key");
        when(amazonS3Manager.uploadFile(anyString(), any())).thenReturn("license-url");
        when(partnerProfileWriter.register(eq(savedMember), any())).thenReturn(UserBasicInfoDTO.nameOnly("숭실카페"));

        // 2. When
        SignUpResponseDTO response = signUpService.signupPartner(request, licenseImage());

        // 3. Then
        assertEquals(ActivationStatus.ACTIVE, memberCaptor.getValue().getIsActivated());
        assertEquals(ActivationStatus.ACTIVE, response.status());
        assertEquals("숭실카페", response.basicInfo().name());

        ArgumentCaptor<PartnerProfileDTO> profileCaptor = ArgumentCaptor.forClass(PartnerProfileDTO.class);
        verify(partnerProfileWriter).register(eq(savedMember), profileCaptor.capture());
        PartnerProfileDTO profile = profileCaptor.getValue();
        assertEquals("숭실카페", profile.name());
        assertEquals(MASTER_PHONE, profile.phoneNum());
        assertEquals(true, profile.isPhoneVerified());
        assertEquals("서울특별시 동작구 상도로 369", profile.address());
        assertEquals("101호", profile.detailAddress());
        assertEquals("license-url", profile.licenseUrl());
        assertNotNull(profile.point());
        assertEquals(4326, profile.point().getSRID());
        verify(partnerStoreLinker).linkStore(1L, profile);
    }

    @Test
    @DisplayName("마스터 번호로 관리자 회원가입하면 즉시 ACTIVE 상태로 가입되고 요청 정보로 학생회 프로필을 만든다")
    void signupAdmin_MasterPhoneNumber_ActivatesImmediately() {
        // 1. Given
        SelectedPlacePayloadDTO place = selectedPlace();
        AdminSignUpRequestDTO request = new AdminSignUpRequestDTO(
                MASTER_PHONE,
                true,
                true,
                new CommonAuthPayloadDTO(EMAIL, "P@ssw0rd!", null, null, null),
                new CommonInfoPayloadDTO("숭실대 학생회", "101호", place));

        when(phoneAuthService.isMasterPhoneNumber(MASTER_PHONE)).thenReturn(true);
        when(commonAuthRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        Member savedMember = mock(Member.class);
        when(savedMember.getId()).thenReturn(1L);
        when(savedMember.getRole()).thenReturn(UserRole.ADMIN);
        when(savedMember.getIsActivated()).thenReturn(ActivationStatus.ACTIVE);

        ArgumentCaptor<Member> memberCaptor = ArgumentCaptor.forClass(Member.class);
        when(memberRepository.save(memberCaptor.capture())).thenReturn(savedMember);

        when(realmAuthAdapter.supports(AuthRealm.COMMON)).thenReturn(true);
        when(amazonS3Manager.generateKeyName("admins/1/sign", "png")).thenReturn("key");
        when(amazonS3Manager.uploadFile(anyString(), any())).thenReturn("sign-url");
        when(adminProfileWriter.register(eq(savedMember), any())).thenReturn(UserBasicInfoDTO.nameOnly("숭실대 학생회"));

        MockMultipartFile signImage = new MockMultipartFile("signImage", "sign.png", "image/png", new byte[] {1});

        // 2. When
        SignUpResponseDTO response = signUpService.signupAdmin(request, signImage);

        // 3. Then
        assertEquals(ActivationStatus.ACTIVE, memberCaptor.getValue().getIsActivated());
        assertEquals(ActivationStatus.ACTIVE, response.status());

        ArgumentCaptor<AdminProfileDTO> profileCaptor = ArgumentCaptor.forClass(AdminProfileDTO.class);
        verify(adminProfileWriter).register(eq(savedMember), profileCaptor.capture());
        AdminProfileDTO profile = profileCaptor.getValue();
        assertEquals("숭실대 학생회", profile.name());
        assertEquals(MASTER_PHONE, profile.phoneNum());
        assertEquals("서울특별시 동작구 상도로 369", profile.officeAddress());
        assertEquals("sign-url", profile.signImageUrl());
        assertEquals(37.5, profile.latitude());
    }

    @Test
    @DisplayName("휴대폰 인증을 거치지 않은 번호로 파트너 회원가입을 시도하면 예외가 발생한다")
    void signupPartner_PhoneNotVerified_ThrowsException() {
        // 1. Given
        PartnerSignUpRequestDTO request = new PartnerSignUpRequestDTO(PHONE, true, true, null, null);
        doThrow(new CustomAuthException(ErrorStatus.NOT_VERIFIED_PHONE_NUMBER))
                .when(phoneAuthService)
                .consumeVerification(PHONE);

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> signUpService.signupPartner(request, null));

        // 3. Then
        assertEquals(ErrorStatus.NOT_VERIFIED_PHONE_NUMBER, exception.getCode());
        verify(memberRepository, never()).save(any());
        verify(phoneAuthService, never()).assertPhoneNotInUse(anyString());
    }

    @Test
    @DisplayName("탈퇴한 파트너가 동일 이메일로 재가입하면 승인 상태를 유지한 채 기존 계정과 업체 프로필을 복구한다")
    void signupPartner_WithdrawnPartner_RestoresAccountKeepingActivationStatus() {
        // 1. Given
        Member member = stubWithdrawnCommonAccount(UserRole.PARTNER);
        when(partnerPhoneReader.getRegisteredPhoneNum(1L)).thenReturn(PHONE);
        when(realmAuthAdapter.supports(AuthRealm.COMMON)).thenReturn(true);
        when(realmAuthAdapter.passwordEncoder()).thenReturn(passwordEncoder);
        when(passwordEncoder.encode("P@ssw0rd!")).thenReturn("hashed");
        when(amazonS3Manager.generateKeyName(anyString(), eq("png"))).thenReturn("key");
        when(amazonS3Manager.uploadFile(anyString(), any())).thenReturn("license-url");
        when(partnerProfileWriter.restore(eq(1L), any())).thenReturn(UserBasicInfoDTO.nameOnly("숭실카페"));

        // 2. When
        SignUpResponseDTO response = signUpService.signupPartner(partnerSignUpRequest(PHONE), licenseImage());

        // 3. Then
        verify(withdrawalService, times(1)).restoreMember(member);
        verify(member, never()).changeActivationStatus(any());
        verify(commonAuth, times(1)).updatePassword("hashed");
        ArgumentCaptor<PartnerProfileDTO> profileCaptor = ArgumentCaptor.forClass(PartnerProfileDTO.class);
        verify(partnerProfileWriter).restore(eq(1L), profileCaptor.capture());
        assertEquals("license-url", profileCaptor.getValue().licenseUrl());
        assertEquals(PHONE, profileCaptor.getValue().phoneNum());
        verify(partnerStoreLinker).linkStore(1L, profileCaptor.getValue());
        verify(partnerProfileWriter, never()).register(any(), any());
        verify(realmAuthAdapter, never()).registerCredentials(any(), anyString(), anyString());

        assertEquals(1L, response.memberId());
        assertEquals(ActivationStatus.ACTIVE, response.status());
    }

    @Test
    @DisplayName("탈퇴 파트너 재가입 시 인증 번호가 기존 번호와 다르면 복구하지 않는다")
    void signupPartner_WithdrawnPartnerWithDifferentPhone_ThrowsRestorePhoneMismatch() {
        // 1. Given
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(1L);
        when(member.getRole()).thenReturn(UserRole.PARTNER);
        when(member.isWithdrawn()).thenReturn(true);
        when(partnerPhoneReader.getRegisteredPhoneNum(1L)).thenReturn("01099999999");
        stubCommonAuthLookup(member);

        // 2. When
        CustomAuthException exception = assertThrows(
                CustomAuthException.class,
                () -> signUpService.signupPartner(partnerSignUpRequest(PHONE), licenseImage()));

        // 3. Then
        assertEquals(ErrorStatus.RESTORE_PHONE_MISMATCH, exception.getCode());
        verify(withdrawalService, never()).restoreMember(any());
        verify(commonAuth, never()).updatePassword(anyString());
        verify(partnerProfileWriter, never()).restore(any(), any());
    }

    @Test
    @DisplayName("탈퇴 파트너 재가입 시 업체 프로필이 없으면 NO_SUCH_MEMBER 예외가 발생하고 복구하지 않는다")
    void signupPartner_WithdrawnPartnerWithoutProfile_ThrowsNoSuchMember() {
        // 1. Given
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(1L);
        when(member.getRole()).thenReturn(UserRole.PARTNER);
        when(member.isWithdrawn()).thenReturn(true);
        when(partnerPhoneReader.getRegisteredPhoneNum(1L))
                .thenThrow(new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER));
        stubCommonAuthLookup(member);

        // 2. When
        CustomAuthException exception = assertThrows(
                CustomAuthException.class,
                () -> signUpService.signupPartner(partnerSignUpRequest(PHONE), licenseImage()));

        // 3. Then
        assertEquals(ErrorStatus.NO_SUCH_MEMBER, exception.getCode());
        verify(withdrawalService, never()).restoreMember(any());
        verify(partnerProfileWriter, never()).restore(any(), any());
    }

    @Test
    @DisplayName("탈퇴하지 않은 이메일로 파트너 재가입을 시도하면 EXISTED_EMAIL 예외가 발생한다")
    void signupPartner_ActiveEmail_ThrowsException() {
        // 1. Given
        Member member = mock(Member.class);
        when(member.isWithdrawn()).thenReturn(false);
        stubCommonAuthLookup(member);

        // 2. When
        CustomAuthException exception = assertThrows(
                CustomAuthException.class, () -> signUpService.signupPartner(partnerSignUpRequest(PHONE), null));

        // 3. Then
        assertEquals(ErrorStatus.EXISTED_EMAIL, exception.getCode());
        verify(memberRepository, never()).save(any());
    }

    @Test
    @DisplayName("탈퇴한 학생회 이메일로 파트너 재가입을 시도하면 EXISTED_EMAIL 예외가 발생한다")
    void signupPartner_WithdrawnAdminEmail_ThrowsException() {
        // 1. Given (역할이 다르므로 복구 대상이 아님)
        Member member = mock(Member.class);
        when(member.isWithdrawn()).thenReturn(true);
        when(member.getRole()).thenReturn(UserRole.ADMIN);
        stubCommonAuthLookup(member);

        // 2. When
        CustomAuthException exception = assertThrows(
                CustomAuthException.class, () -> signUpService.signupPartner(partnerSignUpRequest(PHONE), null));

        // 3. Then
        assertEquals(ErrorStatus.EXISTED_EMAIL, exception.getCode());
        verify(memberRepository, never()).save(any());
    }

    @Test
    @DisplayName("탈퇴한 학생회가 동일 이메일로 재가입하면 탈퇴 복구 절차로 계정과 제휴를 복구한다")
    void signupAdmin_WithdrawnAdmin_RestoresThroughWithdrawalService() {
        // 1. Given
        AdminSignUpRequestDTO request = new AdminSignUpRequestDTO(
                PHONE,
                true,
                true,
                new CommonAuthPayloadDTO(EMAIL, "P@ssw0rd!", null, null, null),
                new CommonInfoPayloadDTO("숭실대 학생회", "101호", selectedPlace()));
        Member member = stubWithdrawnCommonAccount(UserRole.ADMIN);
        when(adminPhoneReader.getRegisteredPhoneNum(1L)).thenReturn(PHONE);
        when(realmAuthAdapter.supports(AuthRealm.COMMON)).thenReturn(true);
        when(realmAuthAdapter.passwordEncoder()).thenReturn(passwordEncoder);
        when(passwordEncoder.encode("P@ssw0rd!")).thenReturn("hashed");
        when(amazonS3Manager.generateKeyName(anyString(), eq("png"))).thenReturn("key");
        when(amazonS3Manager.uploadFile(anyString(), any())).thenReturn("sign-url");
        when(adminProfileWriter.restore(eq(1L), any())).thenReturn(UserBasicInfoDTO.nameOnly("숭실대 학생회"));
        MockMultipartFile signImage = new MockMultipartFile("signImage", "sign.png", "image/png", new byte[] {1});

        // 2. When
        SignUpResponseDTO response = signUpService.signupAdmin(request, signImage);

        // 3. Then
        verify(withdrawalService, times(1)).restoreMember(member);
        verify(member, never()).restore();
        verify(member, never()).changeActivationStatus(any());
        verify(commonAuth, times(1)).updatePassword("hashed");
        verify(adminProfileWriter).restore(eq(1L), any());
        verify(adminProfileWriter, never()).register(any(), any());
        verify(realmAuthAdapter, never()).registerCredentials(any(), anyString(), anyString());
        assertEquals(1L, response.memberId());
    }

    private void assertStudentProfileFromUSaint(StudentProfileDTO profile) {
        assertEquals("홍길동", profile.name());
        assertEquals(Major.fromDisplayName("컴퓨터학부"), profile.major());
        assertEquals(EnrollmentStatus.ENROLLED, profile.enrollmentStatus());
        assertEquals("4학년 1학기", profile.yearSemester());
    }

    private StudentTokenSignUpRequestDTO studentSignUpRequest(boolean marketingAgree, boolean locationAgree) {
        return new StudentTokenSignUpRequestDTO(
                marketingAgree, locationAgree, new StudentTokenAuthPayloadDTO("sToken", "20211438", University.SSU));
    }

    /**
     * 탈퇴한 학생 계정(학번 20211438)이 존재하는 상황을 구성한다.
     */
    private Member stubWithdrawnStudentAccount() {
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(1L);
        when(member.getRole()).thenReturn(UserRole.STUDENT);
        when(member.getIsActivated()).thenReturn(ActivationStatus.ACTIVE);
        when(member.isWithdrawn()).thenReturn(true);

        SSUAuth ssuAuth = mock(SSUAuth.class);
        when(ssuAuth.getMember()).thenReturn(member);
        when(ssuAuthRepository.findByStudentNumber("20211438")).thenReturn(Optional.of(ssuAuth));
        when(studentProfileWriter.restore(eq(1L), any())).thenReturn(STUDENT_INFO);

        when(jwtUtil.issueTokens(1L, "20211438", UserRole.STUDENT, "SSU"))
                .thenReturn(TokensDTO.of("access-token", "refresh-token"));

        return member;
    }

    private SelectedPlacePayloadDTO selectedPlace() {
        return SelectedPlacePayloadDTO.builder()
                .address("서울특별시 동작구 상도로 369")
                .roadAddress("서울특별시 동작구 상도로 369")
                .latitude(37.5)
                .longitude(126.96)
                .build();
    }

    private PartnerSignUpRequestDTO partnerSignUpRequest(String phone) {
        return new PartnerSignUpRequestDTO(
                phone,
                true,
                true,
                new CommonAuthPayloadDTO(EMAIL, "P@ssw0rd!", null, null, null),
                new CommonInfoPayloadDTO("숭실카페", "101호", selectedPlace()));
    }

    private MockMultipartFile licenseImage() {
        return new MockMultipartFile("licenseImage", "license.png", "image/png", new byte[] {1});
    }

    private void stubCommonAuthLookup(Member member) {
        when(commonAuth.getMember()).thenReturn(member);
        when(commonAuthRepository.findByEmail(EMAIL)).thenReturn(Optional.of(commonAuth));
    }

    /**
     * 탈퇴한 이메일 기반 계정(파트너/학생회)이 존재하는 상황을 구성한다.
     */
    private Member stubWithdrawnCommonAccount(UserRole role) {
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(1L);
        when(member.getRole()).thenReturn(role);
        lenient().when(member.getIsActivated()).thenReturn(ActivationStatus.ACTIVE);
        when(member.isWithdrawn()).thenReturn(true);
        when(commonAuthRepository.findById(1L)).thenReturn(Optional.of(commonAuth));
        stubCommonAuthLookup(member);
        return member;
    }
}
