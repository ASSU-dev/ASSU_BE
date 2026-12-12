package com.assu.server.domain.auth.service;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.auth.dto.common.TokensDTO;
import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.auth.dto.signup.AdminSignUpRequestDTO;
import com.assu.server.domain.auth.dto.signup.PartnerBatchSignUpItemDTO;
import com.assu.server.domain.auth.dto.signup.PartnerSignUpRequestDTO;
import com.assu.server.domain.auth.dto.signup.SignUpResponseDTO;
import com.assu.server.domain.auth.dto.signup.StudentTokenSignUpRequestDTO;
import com.assu.server.domain.auth.dto.signup.common.CommonInfoPayloadDTO;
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
import com.assu.server.global.util.TransactionCallbacks;
import com.assu.server.infra.discord.DiscordNotifier;
import com.assu.server.infra.s3.AmazonS3Manager;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class SignUpServiceImpl implements SignUpService {

    private final MemberRepository memberRepository;
    private final StudentRepository studentRepository;
    private final PartnerRepository partnerRepository;
    private final AdminRepository adminRepository;

    private final List<RealmAuthAdapter> realmAuthAdapters;

    private final AmazonS3Manager amazonS3Manager;
    private final JwtUtil jwtUtil;

    private final GeometryFactory geometryFactory;
    private final StoreRepository storeRepository;
    private final SSUAuthRepository ssuAuthRepository;
    private final StudentService studentService;
    private final PhoneAuthService phoneAuthService;
    private final CommonAuthRepository commonAuthRepository;
    private final DiscordNotifier discordNotifier;
    private final WithdrawalService withdrawalService;

    private RealmAuthAdapter pickAdapter(AuthRealm realm) {
        return realmAuthAdapters.stream()
                .filter(a -> a.supports(realm))
                .findFirst()
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.AUTHORIZATION_EXCEPTION));
    }

    @Override
    public SignUpResponseDTO signupSsuStudent(StudentTokenSignUpRequestDTO req, USaintAuthResponseDTO authResponse) {

        // 1) 유세인트 인증은 호출 측이 트랜잭션 밖에서 먼저 수행한다 (외부 호출 동안 DB 커넥션을 잡지 않기 위함)

        // 2) 기존 계정 확인 — 탈퇴 유예기간 내라면 신규 생성 대신 복구한다
        Optional<SSUAuth> existingAuth = ssuAuthRepository.findByStudentNumber(authResponse.studentNumber());
        if (existingAuth.isPresent()) {
            Member existingMember = existingAuth.get().getMember();
            if (!existingMember.isWithdrawn()) {
                throw new CustomAuthException(ErrorStatus.EXISTED_STUDENT);
            }
            return restoreWithdrawnStudent(existingMember, req, authResponse);
        }

        // 3) member 생성
        Member member = memberRepository.save(Member.builder()
                .isLocationTermAgreed(req.locationAgree())
                .isMarketingTermAgreed(req.marketingAgree())
                .role(UserRole.STUDENT)
                .isActivated(ActivationStatus.ACTIVE)
                .build());

        // 4) SSUAuth 생성 (학번만 저장)
        RealmAuthAdapter adapter = pickAdapter(AuthRealm.SSU);
        adapter.registerCredentials(member, authResponse.studentNumber(), ""); // 더미 패스워드

        // 5) Student 프로필 생성 (크롤링된 정보 사용)
        Major major = Major.fromDisplayName(authResponse.majorStr());

        Student student = studentRepository.save(Student.builder()
                .member(member)
                .name(authResponse.name())
                .department(major.getDepartment())
                .major(major)
                .enrollmentStatus(parseEnrollmentStatus(authResponse.enrollmentStatus()))
                .yearSemester(authResponse.yearSemester())
                .university(University.SSU) // Todo: 추후 다른 대학도 추가할 시 로직 변경 필요
                .stamp(0)
                .build());

        // 6) 가입 시점 사용 가능 제휴 동기화 (자정 배치와 별개로 즉시 반영)
        // 커밋 전 Student는 REQUIRES_NEW 트랜잭션에서 조회되지 않으므로 커밋 이후 실행
        Long studentId = student.getId();
        TransactionCallbacks.runAfterCommit(() -> syncUserPapersSafely(studentId));

        // 7) JWT 토큰 발급
        TokensDTO tokens = jwtUtil.issueTokens(member.getId(), authResponse.studentNumber(), UserRole.STUDENT, "SSU");

        return SignUpResponseDTO.from(member, tokens, UserBasicInfoDTO.from(student));
    }

    private SignUpResponseDTO restoreWithdrawnStudent(
            Member member, StudentTokenSignUpRequestDTO req, USaintAuthResponseDTO authResponse) {
        Student student = studentRepository
                .findById(member.getId())
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER));

        member.restore();
        member.updateTermAgreements(req.locationAgree(), req.marketingAgree());
        memberRepository.save(member);

        Major major = Major.fromDisplayName(authResponse.majorStr());
        student.updateStudentInfo(
                authResponse.name(),
                major,
                major.getDepartment(),
                parseEnrollmentStatus(authResponse.enrollmentStatus()),
                authResponse.yearSemester());
        studentRepository.save(student);

        // 탈퇴 기간 중 변동된 제휴를 반영한다 (갱신된 학과 정보 기준으로 커밋 이후 실행)
        Long studentId = student.getId();
        TransactionCallbacks.runAfterCommit(() -> syncUserPapersSafely(studentId));

        TokensDTO tokens = jwtUtil.issueTokens(member.getId(), authResponse.studentNumber(), UserRole.STUDENT, "SSU");

        return SignUpResponseDTO.from(member, tokens, UserBasicInfoDTO.from(student));
    }

    @Override
    public SignUpResponseDTO signupPartner(PartnerSignUpRequestDTO req, MultipartFile licenseImage) {
        phoneAuthService.consumeVerification(req.phoneNumber());
        TransactionCallbacks.runAfterRollback(() -> phoneAuthService.restoreVerification(req.phoneNumber()));

        if (!phoneAuthService.isMasterPhoneNumber(req.phoneNumber())
                && (partnerRepository.existsByPhoneNumAndMember_DeletedAtIsNull(req.phoneNumber())
                        || adminRepository.existsByPhoneNumAndMember_DeletedAtIsNull(req.phoneNumber()))) {
            throw new CustomAuthException(ErrorStatus.EXISTED_PHONE);
        }

        CommonInfoPayloadDTO info = req.commonInfo();
        var sp = Optional.ofNullable(info.selectedPlace())
                .orElseThrow(() -> new CustomAuthException(ErrorStatus._BAD_REQUEST)); // selectedPlace 필수

        String address = pickDisplayAddress(sp.roadAddress(), sp.address());
        Double lat = sp.latitude();
        Double lng = sp.longitude();
        Point point = toPoint(lat, lng);

        // 1) 기존 계정 확인 — 탈퇴 유예기간 내라면 신규 생성 대신 복구한다
        Member withdrawnMember = findRestorableMember(req.commonAuth().email(), UserRole.PARTNER);
        if (withdrawnMember != null) {
            return restoreWithdrawnPartner(withdrawnMember, req, licenseImage, address, lat, lng, point);
        }

        // 2) member 생성 (마스터 번호는 iOS 심사 대응을 위해 승인 절차 없이 즉시 ACTIVE)
        Member member = memberRepository.save(Member.builder()
                .isLocationTermAgreed(req.locationAgree())
                .isMarketingTermAgreed(req.marketingAgree())
                .role(UserRole.PARTNER)
                .isActivated(resolveInitialActivationStatus(req.phoneNumber()))
                .build());

        // 3) RealmAuthAdapter 로 Common 자격 저장
        RealmAuthAdapter adapter = pickAdapter(AuthRealm.COMMON);
        adapter.registerCredentials(
                member, req.commonAuth().email(), req.commonAuth().password());

        String licenseUrl = uploadPartnerLicense(member.getId(), licenseImage);

        // 4) Partner 프로필 생성
        Partner partner = partnerRepository.save(Partner.builder()
                .member(member)
                .name(info.name())
                .phoneNum(req.phoneNumber())
                .isPhoneVerified(true)
                .address(address)
                .detailAddress(info.detailAddress())
                .licenseUrl(licenseUrl)
                .point(point)
                .latitude(lat)
                .longitude(lng)
                .build());
        linkStore(partner, info.name(), address, info.detailAddress(), lat, lng, point);

        TransactionCallbacks.runAfterCommit(() -> discordNotifier.send("🔔 새 제휴업체 가입 승인 요청이 있습니다. 백오피스에서 확인해 주세요."));

        return SignUpResponseDTO.from(member, null, UserBasicInfoDTO.from(partner));
    }

    /**
     * 이메일로 복구 가능한 탈퇴 회원을 조회한다.
     *
     * @return 복구 대상 회원. 가입 이력이 없으면 null
     * @throws CustomAuthException 활성 회원이거나 역할이 다른 경우
     */
    private Member findRestorableMember(String email, UserRole role) {
        CommonAuth commonAuth = commonAuthRepository.findByEmail(email).orElse(null);
        if (commonAuth == null) {
            return null;
        }

        Member member = commonAuth.getMember();
        if (!member.isWithdrawn() || member.getRole() != role) {
            throw new CustomAuthException(ErrorStatus.EXISTED_EMAIL);
        }
        return member;
    }

    private CommonAuth findCommonAuth(Member member) {
        return commonAuthRepository
                .findById(member.getId())
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER));
    }

    // 이메일만으로는 소유를 증명할 수 없으므로, SMS 인증한 번호가 기존 번호와 같아야 복구한다
    private void assertRegisteredPhone(String registeredPhone, String verifiedPhone) {
        if (!verifiedPhone.equals(registeredPhone)) {
            throw new CustomAuthException(ErrorStatus.RESTORE_PHONE_MISMATCH);
        }
    }

    private SignUpResponseDTO restoreWithdrawnPartner(
            Member member,
            PartnerSignUpRequestDTO req,
            MultipartFile licenseImage,
            String address,
            Double lat,
            Double lng,
            Point point) {
        Partner partner = partnerRepository
                .findById(member.getId())
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER));
        assertRegisteredPhone(partner.getPhoneNum(), req.phoneNumber());

        // isActivated는 유지한다 — 승인받았던 업체는 재승인 없이 바로 로그인 가능
        withdrawalService.restoreMember(member);
        member.updateTermAgreements(req.locationAgree(), req.marketingAgree());
        memberRepository.save(member);

        RealmAuthAdapter adapter = pickAdapter(AuthRealm.COMMON);
        findCommonAuth(member)
                .updatePassword(
                        adapter.passwordEncoder().encode(req.commonAuth().password()));

        CommonInfoPayloadDTO info = req.commonInfo();
        String licenseUrl = uploadPartnerLicense(member.getId(), licenseImage);
        partner.updateBusinessInfo(
                info.name(), req.phoneNumber(), address, info.detailAddress(), licenseUrl, point, lat, lng);
        partnerRepository.save(partner);

        linkStore(partner, info.name(), address, info.detailAddress(), lat, lng, point);

        return SignUpResponseDTO.from(member, null, UserBasicInfoDTO.from(partner));
    }

    private String uploadPartnerLicense(Long memberId, MultipartFile licenseImage) {
        String keyName = amazonS3Manager.generateKeyName(
                "partners/" + memberId + "/license", getFileExtension(licenseImage.getOriginalFilename()));
        String uploadedKey = amazonS3Manager.uploadFile(keyName, licenseImage);
        amazonS3Manager.deleteFileOnRollback(uploadedKey);
        return uploadedKey;
    }

    private void linkStore(
            Partner partner, String name, String address, String detailAddress, Double lat, Double lng, Point point) {
        Optional<Store> sameAddressStore = storeRepository.findBySameAddress(address, detailAddress);
        if (sameAddressStore.isPresent() && isLinkedToOtherPartner(sameAddressStore.get(), partner)) {
            throw new CustomAuthException(ErrorStatus.STORE_ALREADY_LINKED);
        }

        // 재가입 복구 업체는 이미 가게가 있으므로 새로 만들지 않고 그 가게를 옮긴다
        Optional<Store> storeOpt = storeRepository.findByPartner(partner).or(() -> sameAddressStore);
        if (storeOpt.isPresent()) {
            Store store = storeOpt.get();
            store.linkPartner(partner);
            store.rename(name);
            store.relocate(address, detailAddress, lat, lng, point);
            storeRepository.save(store);
        } else {
            Store newly = Store.builder()
                    .partner(partner)
                    .rate(0)
                    .isActivate(ActivationStatus.SUSPEND)
                    .name(name)
                    .address(address)
                    .detailAddress(detailAddress)
                    .latitude(lat)
                    .longitude(lng)
                    .point(point)
                    .build();
            storeRepository.save(newly);
        }
    }

    private boolean isLinkedToOtherPartner(Store store, Partner partner) {
        return store.getPartner() != null && !store.getPartner().getId().equals(partner.getId());
    }

    @Override
    public List<SignUpResponseDTO> signupBatchPartner(List<PartnerBatchSignUpItemDTO> requests) {
        return requests.stream()
                .map(req -> {
                    Member member = memberRepository.save(Member.builder()
                            .isLocationTermAgreed(true)
                            .isMarketingTermAgreed(true)
                            .role(UserRole.PARTNER)
                            .isActivated(ActivationStatus.SUSPEND)
                            .build());

                    RealmAuthAdapter adapter = pickAdapter(AuthRealm.COMMON);
                    adapter.registerCredentials(member, req.email(), req.password());

                    String roadAddress = req.roadAddress() != null ? req.roadAddress() : "";
                    Double lat = req.latitude() != null ? req.latitude() : 0.0;
                    Double lng = req.longitude() != null ? req.longitude() : 0.0;
                    Point point = toPoint(lat, lng);

                    Partner partner = partnerRepository.save(Partner.builder()
                            .member(member)
                            .name(req.name())
                            .phoneNum(null)
                            .isPhoneVerified(false)
                            .address(roadAddress)
                            .detailAddress(null)
                            .licenseUrl(null)
                            .point(point)
                            .latitude(lat)
                            .longitude(lng)
                            .build());
                    linkStore(partner, req.name(), roadAddress, null, lat, lng, point);

                    return SignUpResponseDTO.from(member, null, UserBasicInfoDTO.from(partner));
                })
                .toList();
    }

    @Override
    public SignUpResponseDTO signupAdmin(AdminSignUpRequestDTO req, MultipartFile signImage) {
        phoneAuthService.consumeVerification(req.phoneNumber());
        TransactionCallbacks.runAfterRollback(() -> phoneAuthService.restoreVerification(req.phoneNumber()));

        if (!phoneAuthService.isMasterPhoneNumber(req.phoneNumber())
                && (partnerRepository.existsByPhoneNumAndMember_DeletedAtIsNull(req.phoneNumber())
                        || adminRepository.existsByPhoneNumAndMember_DeletedAtIsNull(req.phoneNumber()))) {
            throw new CustomAuthException(ErrorStatus.EXISTED_PHONE);
        }

        Member withdrawnMember = findRestorableMember(req.commonAuth().email(), UserRole.ADMIN);
        if (withdrawnMember != null) {
            return restoreWithdrawnAdmin(withdrawnMember, req, signImage);
        }

        // 1) member 생성 (마스터 번호는 iOS 심사 대응을 위해 승인 절차 없이 즉시 ACTIVE)
        Member member = memberRepository.save(Member.builder()
                .isLocationTermAgreed(req.locationAgree())
                .isMarketingTermAgreed(req.marketingAgree())
                .role(UserRole.ADMIN)
                .isActivated(resolveInitialActivationStatus(req.phoneNumber()))
                .build());

        // 2) RealmAuthAdapter 로 Common 자격 저장
        RealmAuthAdapter adapter = pickAdapter(AuthRealm.COMMON);
        adapter.registerCredentials(
                member, req.commonAuth().email(), req.commonAuth().password());

        String signUrl = uploadAdminSign(member.getId(), signImage);
        CommonInfoPayloadDTO info = req.commonInfo();
        var sp = Optional.ofNullable(info.selectedPlace())
                .orElseThrow(() -> new CustomAuthException(ErrorStatus._BAD_REQUEST)); // selectedPlace 필수

        // selectedPlace로부터 주소/좌표 생성
        String address = pickDisplayAddress(sp.roadAddress(), sp.address());
        Double lat = sp.latitude();
        Double lng = sp.longitude();
        Point point = toPoint(lat, lng);

        // 3) Admin 프로필 생성
        Admin admin = adminRepository.save(Admin.builder()
                .major(req.commonAuth().major())
                .department(req.commonAuth().department())
                .university(req.commonAuth().university())
                .member(member)
                .name(info.name())
                .phoneNum(req.phoneNumber())
                .isPhoneVerified(true)
                .officeAddress(address)
                .detailAddress(info.detailAddress())
                .signImageUrl(signUrl)
                .point(point)
                .latitude(lat)
                .longitude(lng)
                .build());
        TransactionCallbacks.runAfterCommit(() -> discordNotifier.send("🔔 새 학생회 가입 승인 요청이 있습니다. 백오피스에서 확인해 주세요."));

        return SignUpResponseDTO.from(member, null, UserBasicInfoDTO.from(admin));
    }

    private SignUpResponseDTO restoreWithdrawnAdmin(Member member, AdminSignUpRequestDTO req, MultipartFile signImage) {
        Admin admin = adminRepository
                .findById(member.getId())
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER));
        assertRegisteredPhone(admin.getPhoneNum(), req.phoneNumber());

        CommonInfoPayloadDTO info = req.commonInfo();
        var sp = Optional.ofNullable(info.selectedPlace())
                .orElseThrow(() -> new CustomAuthException(ErrorStatus._BAD_REQUEST)); // selectedPlace 필수

        String address = pickDisplayAddress(sp.roadAddress(), sp.address());
        Double lat = sp.latitude();
        Double lng = sp.longitude();
        Point point = toPoint(lat, lng);

        // isActivated는 유지한다 — 승인받았던 학생회는 재승인 없이 바로 로그인 가능
        withdrawalService.restoreMember(member);
        member.updateTermAgreements(req.locationAgree(), req.marketingAgree());
        memberRepository.save(member);

        RealmAuthAdapter adapter = pickAdapter(AuthRealm.COMMON);
        findCommonAuth(member)
                .updatePassword(
                        adapter.passwordEncoder().encode(req.commonAuth().password()));

        String signUrl = uploadAdminSign(member.getId(), signImage);
        admin.updateOrganizationInfo(
                info.name(),
                req.phoneNumber(),
                address,
                info.detailAddress(),
                signUrl,
                req.commonAuth().major(),
                req.commonAuth().department(),
                req.commonAuth().university(),
                point,
                lat,
                lng);
        adminRepository.save(admin);

        return SignUpResponseDTO.from(member, null, UserBasicInfoDTO.from(admin));
    }

    private String uploadAdminSign(Long memberId, MultipartFile signImage) {
        String keyName = amazonS3Manager.generateKeyName(
                "admins/" + memberId + "/sign", getFileExtension(signImage.getOriginalFilename()));
        String uploadedKey = amazonS3Manager.uploadFile(keyName, signImage);
        amazonS3Manager.deleteFileOnRollback(uploadedKey);
        return uploadedKey;
    }

    private String getFileExtension(String filename) {
        if (filename == null) {
            return "";
        }
        int lastDot = filename.lastIndexOf('.');
        if (lastDot == -1) {
            return "";
        }
        String extension = filename.substring(lastDot + 1).toLowerCase();
        return extension.matches("[a-z0-9]{1,5}") ? extension : "";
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

    private ActivationStatus resolveInitialActivationStatus(String phoneNumber) {
        return phoneAuthService.isMasterPhoneNumber(phoneNumber) ? ActivationStatus.ACTIVE : ActivationStatus.SUSPEND;
    }

    private Point toPoint(Double lat, Double lng) {
        if (lat == null || lng == null) return null;
        Point p = geometryFactory.createPoint(new Coordinate(lng, lat)); // x=lng, y=lat
        p.setSRID(4326);
        return p;
    }

    private String pickDisplayAddress(String road, String jibun) {
        return (road != null && !road.isBlank()) ? road : jibun;
    }

    private void syncUserPapersSafely(Long studentId) {
        try {
            studentService.syncUserPapersForStudent(studentId);
        } catch (Exception e) {
            log.error("[SignUp] UserPaper 동기화 실패 studentId={}", studentId, e);
        }
    }
}
