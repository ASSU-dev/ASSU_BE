package com.assu.server.domain.auth.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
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

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.auth.dto.common.TokensDTO;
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
import com.assu.server.domain.common.entity.enums.EnrollmentStatus;
import com.assu.server.domain.common.entity.enums.Major;
import com.assu.server.domain.common.entity.enums.University;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.map.dto.SelectedPlacePayloadDTO;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.domain.student.entity.Student;
import com.assu.server.domain.student.repository.StudentRepository;
import com.assu.server.domain.student.service.StudentService;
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
import org.locationtech.jts.geom.Point;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith(MockitoExtension.class)
class SignUpServiceImplTest {

    private SignUpServiceImpl signUpService;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private PartnerRepository partnerRepository;

    @Mock
    private AdminRepository adminRepository;

    @Mock
    private RealmAuthAdapter realmAuthAdapter;

    @Mock
    private AmazonS3Manager amazonS3Manager;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private StoreRepository storeRepository;

    @Mock
    private SSUAuthRepository ssuAuthRepository;

    @Mock
    private StudentService studentService;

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

    @BeforeEach
    void setUp() {
        signUpService = new SignUpServiceImpl(
                memberRepository,
                studentRepository,
                partnerRepository,
                adminRepository,
                List.of(realmAuthAdapter),
                amazonS3Manager,
                jwtUtil,
                new GeometryFactory(),
                storeRepository,
                ssuAuthRepository,
                studentService,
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
        StudentTokenSignUpRequestDTO request = new StudentTokenSignUpRequestDTO(
                true, true, new StudentTokenAuthPayloadDTO("sToken", "20211438", University.SSU));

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
        verify(studentRepository, never()).save(any());
    }

    @Test
    @DisplayName("정상적인 학생 회원가입 시 제휴 동기화는 커밋 전에 호출되지 않고 커밋 이후 저장된 학생 ID로 호출된다")
    void signupSsuStudent_Success_SyncsUserPapersOnlyAfterCommit() {
        // 1. Given
        StudentTokenSignUpRequestDTO request = stubNewStudentSignUp();
        TransactionSynchronizationManager.initSynchronization();

        // 2. When
        signUpService.signupSsuStudent(request, AUTH_RESPONSE);

        // 3. Then
        verify(jwtUtil).issueTokens(1L, "20211438", UserRole.STUDENT, "SSU");
        verify(studentService, never()).syncUserPapersForStudent(any());

        triggerAfterCommit();

        verify(studentService, times(1)).syncUserPapersForStudent(99L);
    }

    @Test
    @DisplayName("커밋 이후 제휴 동기화가 실패해도 예외가 전파되지 않는다")
    void signupSsuStudent_SyncFailsAfterCommit_DoesNotPropagateException() {
        // 1. Given
        StudentTokenSignUpRequestDTO request = stubNewStudentSignUp();
        doThrow(new RuntimeException("sync failed")).when(studentService).syncUserPapersForStudent(99L);
        TransactionSynchronizationManager.initSynchronization();

        // 2. When
        SignUpResponseDTO response = signUpService.signupSsuStudent(request, AUTH_RESPONSE);

        // 3. Then
        assertDoesNotThrow(this::triggerAfterCommit);
        verify(studentService, times(1)).syncUserPapersForStudent(99L);
        assertEquals("access-token", response.tokens().accessToken());
    }

    @Test
    @DisplayName("탈퇴한 학생 재가입 시 제휴 동기화는 커밋 이후 호출된다")
    void signupSsuStudent_WithdrawnStudent_SyncsUserPapersOnlyAfterCommit() {
        // 1. Given
        StudentTokenSignUpRequestDTO request = new StudentTokenSignUpRequestDTO(
                true, true, new StudentTokenAuthPayloadDTO("sToken", "20211438", University.SSU));
        stubWithdrawnStudentAccount();
        TransactionSynchronizationManager.initSynchronization();

        // 2. When
        signUpService.signupSsuStudent(request, AUTH_RESPONSE);

        // 3. Then
        verify(studentService, never()).syncUserPapersForStudent(any());

        triggerAfterCommit();

        verify(studentService, times(1)).syncUserPapersForStudent(99L);
    }

    @Test
    @DisplayName("탈퇴한 학생이 동일 학번으로 재가입하면 기존 계정을 복구하고 JWT를 발급한다")
    void signupSsuStudent_WithdrawnStudent_RestoresAccountAndIssuesTokens() {
        // 1. Given
        StudentTokenSignUpRequestDTO request = new StudentTokenSignUpRequestDTO(
                true, true, new StudentTokenAuthPayloadDTO("sToken", "20211438", University.SSU));

        Member member = stubWithdrawnStudentAccount();

        // 2. When
        SignUpResponseDTO response = signUpService.signupSsuStudent(request, AUTH_RESPONSE);

        // 3. Then
        Major major = Major.fromDisplayName("컴퓨터학부");
        verify(member, times(1)).restore();
        verify(memberRepository, times(1)).save(member);
        verify(studentRepository, times(1)).save(any(Student.class));
        verify(studentService, times(1)).syncUserPapersForStudent(99L);
        verify(realmAuthAdapter, never()).registerCredentials(any(), anyString(), anyString());

        assertEquals(1L, response.memberId());
        assertEquals("access-token", response.tokens().accessToken());
        assertEquals(major.getDisplayName(), response.basicInfo().major());
    }

    @Test
    @DisplayName("탈퇴한 학생이 재가입하면 재가입 요청의 약관 동의값으로 갱신한다")
    void signupSsuStudent_WithdrawnStudent_UpdatesTermAgreements() {
        // 1. Given (마케팅 미동의, 위치 동의)
        StudentTokenSignUpRequestDTO request = new StudentTokenSignUpRequestDTO(
                false, true, new StudentTokenAuthPayloadDTO("sToken", "20211438", University.SSU));

        Member member = stubWithdrawnStudentAccount();

        // 2. When
        signUpService.signupSsuStudent(request, AUTH_RESPONSE);

        // 3. Then
        verify(member, times(1)).updateTermAgreements(true, false);
    }

    @Test
    @DisplayName("탈퇴한 학생이 재가입하면 유세인트 최신 학적 정보로 프로필을 갱신한다")
    void signupSsuStudent_WithdrawnStudent_UpdatesStudentInfoFromUSaint() {
        // 1. Given
        StudentTokenSignUpRequestDTO request = new StudentTokenSignUpRequestDTO(
                true, true, new StudentTokenAuthPayloadDTO("sToken", "20211438", University.SSU));

        Member member = stubWithdrawnStudentAccount();
        Student student = studentRepository.findById(member.getId()).orElseThrow();

        // 2. When
        signUpService.signupSsuStudent(request, AUTH_RESPONSE);

        // 3. Then
        Major major = Major.fromDisplayName("컴퓨터학부");
        verify(student, times(1))
                .updateStudentInfo("홍길동", major, major.getDepartment(), EnrollmentStatus.ENROLLED, "4학년 1학기");
    }

    /**
     * 탈퇴한 학생 계정(학번 20211438)이 존재하는 상황을 구성한다.
     */
    private Member stubWithdrawnStudentAccount() {

        Major major = Major.fromDisplayName("컴퓨터학부");

        Student student = mock(Student.class);
        when(student.getId()).thenReturn(99L);
        when(student.getName()).thenReturn("홍길동");
        when(student.getUniversity()).thenReturn(University.SSU);
        when(student.getDepartment()).thenReturn(major.getDepartment());
        when(student.getMajor()).thenReturn(major);

        Member member = mock(Member.class);
        when(member.getId()).thenReturn(1L);
        when(member.getRole()).thenReturn(UserRole.STUDENT);
        when(member.getIsActivated()).thenReturn(ActivationStatus.ACTIVE);
        when(member.isWithdrawn()).thenReturn(true);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));

        SSUAuth ssuAuth = mock(SSUAuth.class);
        when(ssuAuth.getMember()).thenReturn(member);
        when(ssuAuthRepository.findByStudentNumber("20211438")).thenReturn(Optional.of(ssuAuth));

        when(jwtUtil.issueTokens(1L, "20211438", UserRole.STUDENT, "SSU"))
                .thenReturn(TokensDTO.of("access-token", "refresh-token"));

        return member;
    }

    @Test
    @DisplayName("이미 가입된 전화번호로 파트너 회원가입을 시도하면 EXISTED_PHONE 예외가 발생한다")
    void signupPartner_ExistingPhone_ThrowsException() {
        // 1. Given (전화번호 중복 검사에서 걸리므로 나머지 필드는 사용되지 않음)
        PartnerSignUpRequestDTO request = new PartnerSignUpRequestDTO(PHONE, true, true, null, null);
        when(partnerRepository.existsByPhoneNumAndMember_DeletedAtIsNull(PHONE)).thenReturn(true);

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> signUpService.signupPartner(request, null));

        // 3. Then
        assertEquals(ErrorStatus.EXISTED_PHONE, exception.getCode());
        verify(memberRepository, never()).save(any());
    }

    @Test
    @DisplayName("관리자로 이미 등록된 전화번호로 관리자 회원가입을 시도하면 EXISTED_PHONE 예외가 발생한다")
    void signupAdmin_ExistingPhone_ThrowsException() {
        // 1. Given (파트너에는 없지만 관리자에 이미 존재하는 번호)
        AdminSignUpRequestDTO request = new AdminSignUpRequestDTO(PHONE, true, true, null, null);
        when(partnerRepository.existsByPhoneNumAndMember_DeletedAtIsNull(PHONE)).thenReturn(false);
        when(adminRepository.existsByPhoneNumAndMember_DeletedAtIsNull(PHONE)).thenReturn(true);

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> signUpService.signupAdmin(request, null));

        // 3. Then
        assertEquals(ErrorStatus.EXISTED_PHONE, exception.getCode());
        verify(memberRepository, never()).save(any());
    }

    @Test
    @DisplayName("마스터 번호로 파트너 회원가입하면 중복 체크 없이 즉시 ACTIVE 상태로 가입된다")
    void signupPartner_MasterPhoneNumber_ActivatesImmediately() {
        // 1. Given
        SelectedPlacePayloadDTO place = SelectedPlacePayloadDTO.builder()
                .address("서울특별시 동작구 상도로 369")
                .roadAddress("서울특별시 동작구 상도로 369")
                .latitude(37.5)
                .longitude(126.96)
                .build();
        PartnerSignUpRequestDTO request = new PartnerSignUpRequestDTO(
                MASTER_PHONE,
                true,
                true,
                new CommonAuthPayloadDTO(EMAIL, "P@ssw0rd!", null, null, null),
                new CommonInfoPayloadDTO("숭실카페", "101호", place));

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

        Partner partner = mock(Partner.class);
        when(partnerRepository.save(any(Partner.class))).thenReturn(partner);
        when(storeRepository.findBySameAddress(anyString(), any())).thenReturn(Optional.empty());

        MockMultipartFile licenseImage =
                new MockMultipartFile("licenseImage", "license.png", "image/png", new byte[] {1});

        // 2. When
        SignUpResponseDTO response = signUpService.signupPartner(request, licenseImage);

        // 3. Then
        assertEquals(ActivationStatus.ACTIVE, memberCaptor.getValue().getIsActivated());
        assertEquals(ActivationStatus.ACTIVE, response.status());
        verify(partnerRepository, never()).existsByPhoneNumAndMember_DeletedAtIsNull(anyString());
        verify(adminRepository, never()).existsByPhoneNumAndMember_DeletedAtIsNull(anyString());
    }

    @Test
    @DisplayName("마스터 번호로 관리자 회원가입하면 중복 체크 없이 즉시 ACTIVE 상태로 가입된다")
    void signupAdmin_MasterPhoneNumber_ActivatesImmediately() {
        // 1. Given
        SelectedPlacePayloadDTO place = SelectedPlacePayloadDTO.builder()
                .address("서울특별시 동작구 상도로 369")
                .roadAddress("서울특별시 동작구 상도로 369")
                .latitude(37.5)
                .longitude(126.96)
                .build();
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
        when(adminRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        when(realmAuthAdapter.supports(AuthRealm.COMMON)).thenReturn(true);
        when(amazonS3Manager.generateKeyName("admins/1/sign", "png")).thenReturn("key");
        when(amazonS3Manager.uploadFile(anyString(), any())).thenReturn("license-url");

        MockMultipartFile signImage = new MockMultipartFile("signImage", "sign.png", "image/png", new byte[] {1});

        // 2. When
        SignUpResponseDTO response = signUpService.signupAdmin(request, signImage);

        // 3. Then
        assertEquals(ActivationStatus.ACTIVE, memberCaptor.getValue().getIsActivated());
        assertEquals(ActivationStatus.ACTIVE, response.status());
        verify(partnerRepository, never()).existsByPhoneNumAndMember_DeletedAtIsNull(anyString());
        verify(adminRepository, never()).existsByPhoneNumAndMember_DeletedAtIsNull(anyString());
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
        verify(partnerRepository, never()).existsByPhoneNumAndMember_DeletedAtIsNull(anyString());
    }

    @Test
    @DisplayName("탈퇴한 파트너가 동일 이메일로 재가입하면 승인 상태를 유지한 채 기존 계정을 복구한다")
    void signupPartner_WithdrawnPartner_RestoresAccountKeepingActivationStatus() {
        // 1. Given
        PartnerSignUpRequestDTO request = partnerSignUpRequest();

        Partner partner = mock(Partner.class);
        when(partner.getName()).thenReturn("숭실카페");
        when(partner.getPhoneNum()).thenReturn(PHONE);
        Member member = stubWithdrawnCommonAccount(UserRole.PARTNER);
        when(partnerRepository.findById(member.getId())).thenReturn(Optional.of(partner));
        when(realmAuthAdapter.supports(AuthRealm.COMMON)).thenReturn(true);
        when(realmAuthAdapter.passwordEncoder()).thenReturn(passwordEncoder);
        when(passwordEncoder.encode("P@ssw0rd!")).thenReturn("hashed");
        when(amazonS3Manager.generateKeyName(anyString(), eq("png"))).thenReturn("key");
        when(amazonS3Manager.uploadFile(anyString(), any())).thenReturn("license-url");
        when(storeRepository.findBySameAddress(anyString(), any())).thenReturn(Optional.empty());

        MockMultipartFile licenseImage =
                new MockMultipartFile("licenseImage", "license.png", "image/png", new byte[] {1});

        // 2. When
        SignUpResponseDTO response = signUpService.signupPartner(request, licenseImage);

        // 3. Then
        verify(withdrawalService, times(1)).restoreMember(member);
        verify(member, never()).changeActivationStatus(any());
        verify(commonAuth, times(1)).updatePassword("hashed");
        verify(partner, times(1))
                .updateBusinessInfo(
                        eq("숭실카페"),
                        eq(PHONE),
                        eq("서울특별시 동작구 상도로 369"),
                        eq("101호"),
                        eq("license-url"),
                        any(Point.class),
                        eq(37.5),
                        eq(126.96));
        verify(realmAuthAdapter, never()).registerCredentials(any(), anyString(), anyString());

        assertEquals(1L, response.memberId());
        assertEquals(ActivationStatus.ACTIVE, response.status());
    }

    @Test
    @DisplayName("탈퇴한 학생회가 동일 이메일로 재가입하면 탈퇴 복구 절차로 계정과 제휴를 복구한다")
    void signupAdmin_WithdrawnAdmin_RestoresThroughWithdrawalService() {
        // 1. Given
        SelectedPlacePayloadDTO place = SelectedPlacePayloadDTO.builder()
                .address("서울특별시 동작구 상도로 369")
                .roadAddress("서울특별시 동작구 상도로 369")
                .latitude(37.5)
                .longitude(126.96)
                .build();
        AdminSignUpRequestDTO request = new AdminSignUpRequestDTO(
                PHONE,
                true,
                true,
                new CommonAuthPayloadDTO(EMAIL, "P@ssw0rd!", null, null, null),
                new CommonInfoPayloadDTO("숭실대 학생회", "101호", place));

        Admin admin = mock(Admin.class);
        when(admin.getPhoneNum()).thenReturn(PHONE);
        Member member = stubWithdrawnCommonAccount(UserRole.ADMIN);
        when(adminRepository.findById(member.getId())).thenReturn(Optional.of(admin));
        when(realmAuthAdapter.supports(AuthRealm.COMMON)).thenReturn(true);
        when(realmAuthAdapter.passwordEncoder()).thenReturn(passwordEncoder);
        when(passwordEncoder.encode("P@ssw0rd!")).thenReturn("hashed");
        when(amazonS3Manager.generateKeyName(anyString(), eq("png"))).thenReturn("key");
        when(amazonS3Manager.uploadFile(anyString(), any())).thenReturn("sign-url");

        MockMultipartFile signImage = new MockMultipartFile("signImage", "sign.png", "image/png", new byte[] {1});

        // 2. When
        SignUpResponseDTO response = signUpService.signupAdmin(request, signImage);

        // 3. Then
        verify(withdrawalService, times(1)).restoreMember(member);
        verify(member, never()).restore();
        verify(member, never()).changeActivationStatus(any());
        verify(commonAuth, times(1)).updatePassword("hashed");
        verify(realmAuthAdapter, never()).registerCredentials(any(), anyString(), anyString());
        assertEquals(1L, response.memberId());
    }

    private Partner stubRestorablePartner() {
        Partner partner = mock(Partner.class);
        when(partner.getPhoneNum()).thenReturn(PHONE);
        Member member = stubWithdrawnCommonAccount(UserRole.PARTNER);
        when(partnerRepository.findById(member.getId())).thenReturn(Optional.of(partner));
        when(realmAuthAdapter.supports(AuthRealm.COMMON)).thenReturn(true);
        when(realmAuthAdapter.passwordEncoder()).thenReturn(passwordEncoder);
        when(passwordEncoder.encode("P@ssw0rd!")).thenReturn("hashed");
        when(amazonS3Manager.generateKeyName(anyString(), eq("png"))).thenReturn("key");
        when(amazonS3Manager.uploadFile(anyString(), any())).thenReturn("license-url");
        return partner;
    }

    @Test
    @DisplayName("탈퇴 파트너가 재가입하면 기존 가게를 새 주소로 옮기고 새 가게를 만들지 않는다")
    void signupPartner_WithdrawnPartnerOwningStore_RelocatesExistingStore() {
        // 1. Given
        PartnerSignUpRequestDTO request = partnerSignUpRequest();
        Partner partner = stubRestorablePartner();
        Store ownedStore = mock(Store.class);
        when(storeRepository.findBySameAddress(anyString(), any())).thenReturn(Optional.empty());
        when(storeRepository.findByPartner(partner)).thenReturn(Optional.of(ownedStore));

        MockMultipartFile licenseImage =
                new MockMultipartFile("licenseImage", "license.png", "image/png", new byte[] {1});

        // 2. When
        signUpService.signupPartner(request, licenseImage);

        // 3. Then
        verify(ownedStore).relocate(eq("서울특별시 동작구 상도로 369"), eq("101호"), eq(37.5), eq(126.96), any(Point.class));
        verify(storeRepository, times(1)).save(any(Store.class));
        verify(storeRepository).save(ownedStore);
    }

    @Test
    @DisplayName("다른 업체에 연결된 가게 주소로 가입하면 STORE_ALREADY_LINKED 예외가 발생한다")
    void signupPartner_AddressLinkedToOtherPartner_ThrowsStoreAlreadyLinked() {
        // 1. Given
        PartnerSignUpRequestDTO request = partnerSignUpRequest();
        Partner partner = stubRestorablePartner();
        when(partner.getId()).thenReturn(1L);
        Partner otherPartner = mock(Partner.class);
        when(otherPartner.getId()).thenReturn(2L);
        Store otherStore = mock(Store.class);
        when(otherStore.getPartner()).thenReturn(otherPartner);
        when(storeRepository.findBySameAddress(anyString(), any())).thenReturn(Optional.of(otherStore));

        MockMultipartFile licenseImage =
                new MockMultipartFile("licenseImage", "license.png", "image/png", new byte[] {1});

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> signUpService.signupPartner(request, licenseImage));

        // 3. Then
        assertEquals(ErrorStatus.STORE_ALREADY_LINKED, exception.getCode());
        verify(otherStore, never()).linkPartner(any());
        verify(storeRepository, never()).save(any());
    }

    @Test
    @DisplayName("탈퇴 파트너 재가입 시 인증 번호가 기존 번호와 다르면 복구하지 않는다")
    void signupPartner_WithdrawnPartnerWithDifferentPhone_ThrowsRestorePhoneMismatch() {
        // 1. Given
        PartnerSignUpRequestDTO request = partnerSignUpRequest();

        Partner partner = mock(Partner.class);
        when(partner.getPhoneNum()).thenReturn("01099999999");
        Member member = mock(Member.class);
        when(member.getRole()).thenReturn(UserRole.PARTNER);
        when(member.isWithdrawn()).thenReturn(true);
        when(partnerRepository.findById(member.getId())).thenReturn(Optional.of(partner));
        stubCommonAuthLookup(member);

        MockMultipartFile licenseImage =
                new MockMultipartFile("licenseImage", "license.png", "image/png", new byte[] {1});

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> signUpService.signupPartner(request, licenseImage));

        // 3. Then
        assertEquals(ErrorStatus.RESTORE_PHONE_MISMATCH, exception.getCode());
        verify(withdrawalService, never()).restoreMember(any());
        verify(commonAuth, never()).updatePassword(anyString());
    }

    @Test
    @DisplayName("탈퇴하지 않은 이메일로 파트너 재가입을 시도하면 EXISTED_EMAIL 예외가 발생한다")
    void signupPartner_ActiveEmail_ThrowsException() {
        // 1. Given
        PartnerSignUpRequestDTO request = partnerSignUpRequest();

        Member member = mock(Member.class);
        when(member.isWithdrawn()).thenReturn(false);
        stubCommonAuthLookup(member);

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> signUpService.signupPartner(request, null));

        // 3. Then
        assertEquals(ErrorStatus.EXISTED_EMAIL, exception.getCode());
        verify(memberRepository, never()).save(any());
    }

    @Test
    @DisplayName("탈퇴한 학생회 이메일로 파트너 재가입을 시도하면 EXISTED_EMAIL 예외가 발생한다")
    void signupPartner_WithdrawnAdminEmail_ThrowsException() {
        // 1. Given (역할이 다르므로 복구 대상이 아님)
        PartnerSignUpRequestDTO request = partnerSignUpRequest();

        Member member = mock(Member.class);
        when(member.isWithdrawn()).thenReturn(true);
        when(member.getRole()).thenReturn(UserRole.ADMIN);
        stubCommonAuthLookup(member);

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> signUpService.signupPartner(request, null));

        // 3. Then
        assertEquals(ErrorStatus.EXISTED_EMAIL, exception.getCode());
        verify(memberRepository, never()).save(any());
    }

    private PartnerSignUpRequestDTO partnerSignUpRequest() {
        SelectedPlacePayloadDTO place = SelectedPlacePayloadDTO.builder()
                .address("서울특별시 동작구 상도로 369")
                .roadAddress("서울특별시 동작구 상도로 369")
                .latitude(37.5)
                .longitude(126.96)
                .build();

        return new PartnerSignUpRequestDTO(
                PHONE,
                true,
                true,
                new CommonAuthPayloadDTO(EMAIL, "P@ssw0rd!", null, null, null),
                new CommonInfoPayloadDTO("숭실카페", "101호", place));
    }

    private StudentTokenSignUpRequestDTO stubNewStudentSignUp() {
        when(ssuAuthRepository.findByStudentNumber("20211438")).thenReturn(Optional.empty());
        when(realmAuthAdapter.supports(AuthRealm.SSU)).thenReturn(true);

        Member member = mock(Member.class);
        when(member.getId()).thenReturn(1L);
        when(member.getRole()).thenReturn(UserRole.STUDENT);
        when(memberRepository.save(any())).thenReturn(member);

        Student student = mock(Student.class);
        when(student.getId()).thenReturn(99L);
        when(studentRepository.save(any())).thenReturn(student);

        when(jwtUtil.issueTokens(1L, "20211438", UserRole.STUDENT, "SSU"))
                .thenReturn(TokensDTO.of("access-token", "refresh-token"));

        return new StudentTokenSignUpRequestDTO(
                true, true, new StudentTokenAuthPayloadDTO("sToken", "20211438", University.SSU));
    }

    private void triggerAfterCommit() {
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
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
