package com.assu.server.domain.auth.service;

import com.assu.server.domain.auth.dto.common.TokensDTO;
import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.auth.dto.profile.AdminProfileDTO;
import com.assu.server.domain.auth.dto.profile.PartnerProfileDTO;
import com.assu.server.domain.auth.dto.profile.StudentProfileDTO;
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
import com.assu.server.domain.auth.service.profile.AdminProfileWriter;
import com.assu.server.domain.auth.service.profile.MemberPhoneReader;
import com.assu.server.domain.auth.service.profile.PartnerProfileWriter;
import com.assu.server.domain.auth.service.profile.PartnerStoreLinker;
import com.assu.server.domain.auth.service.profile.StudentProfileWriter;
import com.assu.server.domain.common.dto.SelectedPlacePayloadDTO;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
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
    private final StudentProfileWriter studentProfileWriter;
    private final PartnerProfileWriter partnerProfileWriter;
    private final PartnerStoreLinker partnerStoreLinker;
    private final AdminProfileWriter adminProfileWriter;
    private final List<MemberPhoneReader> memberPhoneReaders;

    private final List<RealmAuthAdapter> realmAuthAdapters;

    private final AmazonS3Manager amazonS3Manager;
    private final JwtUtil jwtUtil;

    private final GeometryFactory geometryFactory;
    private final SSUAuthRepository ssuAuthRepository;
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

        // 5) Student 프로필 생성 (크롤링된 정보 사용), 가입 시점 사용 가능 제휴는 커밋 이후 동기화된다
        UserBasicInfoDTO basicInfo = studentProfileWriter.register(member, StudentProfileDTO.from(authResponse));

        // 6) JWT 토큰 발급
        TokensDTO tokens = jwtUtil.issueTokens(member.getId(), authResponse.studentNumber(), UserRole.STUDENT, "SSU");

        return SignUpResponseDTO.from(member, tokens, basicInfo);
    }

    private SignUpResponseDTO restoreWithdrawnStudent(
            Member member, StudentTokenSignUpRequestDTO req, USaintAuthResponseDTO authResponse) {
        member.restore();
        member.updateTermAgreements(req.locationAgree(), req.marketingAgree());
        memberRepository.save(member);

        UserBasicInfoDTO basicInfo = studentProfileWriter.restore(member.getId(), StudentProfileDTO.from(authResponse));

        TokensDTO tokens = jwtUtil.issueTokens(member.getId(), authResponse.studentNumber(), UserRole.STUDENT, "SSU");

        return SignUpResponseDTO.from(member, tokens, basicInfo);
    }

    @Override
    public SignUpResponseDTO signupPartner(PartnerSignUpRequestDTO req, MultipartFile licenseImage) {
        phoneAuthService.consumeVerification(req.phoneNumber());
        TransactionCallbacks.runAfterRollback(() -> phoneAuthService.restoreVerification(req.phoneNumber()));
        phoneAuthService.assertPhoneNotInUse(req.phoneNumber());
        requireSelectedPlace(req.commonInfo());

        // 1) 기존 계정 확인 — 탈퇴 유예기간 내라면 신규 생성 대신 복구한다
        Member withdrawnMember = findRestorableMember(req.commonAuth().email(), UserRole.PARTNER);
        if (withdrawnMember != null) {
            return restoreWithdrawnPartner(withdrawnMember, req, licenseImage);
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

        // 4) Partner 프로필 생성 및 가게 연결
        String licenseUrl = uploadPartnerLicense(member.getId(), licenseImage);
        PartnerProfileDTO profile = toPartnerProfile(req, licenseUrl);
        UserBasicInfoDTO basicInfo = partnerProfileWriter.register(member, profile);
        partnerStoreLinker.linkStore(member.getId(), profile);

        TransactionCallbacks.runAfterCommit(() -> discordNotifier.send("🔔 새 제휴업체 가입 승인 요청이 있습니다. 백오피스에서 확인해 주세요."));

        return SignUpResponseDTO.from(member, null, basicInfo);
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
    private void assertRegisteredPhone(Member member, String verifiedPhone) {
        String registeredPhone = memberPhoneReaders.stream()
                .filter(reader -> reader.role() == member.getRole())
                .findFirst()
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER))
                .getRegisteredPhoneNum(member.getId());
        if (!verifiedPhone.equals(registeredPhone)) {
            throw new CustomAuthException(ErrorStatus.RESTORE_PHONE_MISMATCH);
        }
    }

    private SignUpResponseDTO restoreWithdrawnPartner(
            Member member, PartnerSignUpRequestDTO req, MultipartFile licenseImage) {
        assertRegisteredPhone(member, req.phoneNumber());

        // isActivated는 유지한다 — 승인받았던 업체는 재승인 없이 바로 로그인 가능
        withdrawalService.restoreMember(member);
        member.updateTermAgreements(req.locationAgree(), req.marketingAgree());
        memberRepository.save(member);

        RealmAuthAdapter adapter = pickAdapter(AuthRealm.COMMON);
        findCommonAuth(member)
                .updatePassword(
                        adapter.passwordEncoder().encode(req.commonAuth().password()));

        String licenseUrl = uploadPartnerLicense(member.getId(), licenseImage);
        PartnerProfileDTO profile = toPartnerProfile(req, licenseUrl);
        UserBasicInfoDTO basicInfo = partnerProfileWriter.restore(member.getId(), profile);
        partnerStoreLinker.linkStore(member.getId(), profile);

        return SignUpResponseDTO.from(member, null, basicInfo);
    }

    private PartnerProfileDTO toPartnerProfile(PartnerSignUpRequestDTO req, String licenseUrl) {
        CommonInfoPayloadDTO info = req.commonInfo();
        SelectedPlacePayloadDTO place = requireSelectedPlace(info);
        return new PartnerProfileDTO(
                info.name(),
                req.phoneNumber(),
                true,
                pickDisplayAddress(place.roadAddress(), place.address()),
                info.detailAddress(),
                licenseUrl,
                toPoint(place.latitude(), place.longitude()),
                place.latitude(),
                place.longitude());
    }

    private AdminProfileDTO toAdminProfile(AdminSignUpRequestDTO req, String signUrl) {
        CommonInfoPayloadDTO info = req.commonInfo();
        SelectedPlacePayloadDTO place = requireSelectedPlace(info);
        return new AdminProfileDTO(
                info.name(),
                req.phoneNumber(),
                pickDisplayAddress(place.roadAddress(), place.address()),
                info.detailAddress(),
                signUrl,
                req.commonAuth().major(),
                req.commonAuth().department(),
                req.commonAuth().university(),
                toPoint(place.latitude(), place.longitude()),
                place.latitude(),
                place.longitude());
    }

    private SelectedPlacePayloadDTO requireSelectedPlace(CommonInfoPayloadDTO info) {
        return Optional.ofNullable(info.selectedPlace())
                .orElseThrow(() -> new CustomAuthException(ErrorStatus._BAD_REQUEST));
    }

    private String uploadPartnerLicense(Long memberId, MultipartFile licenseImage) {
        String keyName = amazonS3Manager.generateKeyName(
                "partners/" + memberId + "/license", getFileExtension(licenseImage.getOriginalFilename()));
        String uploadedKey = amazonS3Manager.uploadFile(keyName, licenseImage);
        amazonS3Manager.deleteFileOnRollback(uploadedKey);
        return uploadedKey;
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

                    PartnerProfileDTO profile = new PartnerProfileDTO(
                            req.name(), null, false, roadAddress, null, null, toPoint(lat, lng), lat, lng);
                    UserBasicInfoDTO basicInfo = partnerProfileWriter.register(member, profile);
                    partnerStoreLinker.linkStore(member.getId(), profile);

                    return SignUpResponseDTO.from(member, null, basicInfo);
                })
                .toList();
    }

    @Override
    public SignUpResponseDTO signupAdmin(AdminSignUpRequestDTO req, MultipartFile signImage) {
        phoneAuthService.consumeVerification(req.phoneNumber());
        TransactionCallbacks.runAfterRollback(() -> phoneAuthService.restoreVerification(req.phoneNumber()));
        phoneAuthService.assertPhoneNotInUse(req.phoneNumber());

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

        // 3) Admin 프로필 생성
        String signUrl = uploadAdminSign(member.getId(), signImage);
        UserBasicInfoDTO basicInfo = adminProfileWriter.register(member, toAdminProfile(req, signUrl));
        TransactionCallbacks.runAfterCommit(() -> discordNotifier.send("🔔 새 학생회 가입 승인 요청이 있습니다. 백오피스에서 확인해 주세요."));

        return SignUpResponseDTO.from(member, null, basicInfo);
    }

    private SignUpResponseDTO restoreWithdrawnAdmin(Member member, AdminSignUpRequestDTO req, MultipartFile signImage) {
        assertRegisteredPhone(member, req.phoneNumber());
        requireSelectedPlace(req.commonInfo());

        // isActivated는 유지한다 — 승인받았던 학생회는 재승인 없이 바로 로그인 가능
        withdrawalService.restoreMember(member);
        member.updateTermAgreements(req.locationAgree(), req.marketingAgree());
        memberRepository.save(member);

        RealmAuthAdapter adapter = pickAdapter(AuthRealm.COMMON);
        findCommonAuth(member)
                .updatePassword(
                        adapter.passwordEncoder().encode(req.commonAuth().password()));

        String signUrl = uploadAdminSign(member.getId(), signImage);
        UserBasicInfoDTO basicInfo = adminProfileWriter.restore(member.getId(), toAdminProfile(req, signUrl));

        return SignUpResponseDTO.from(member, null, basicInfo);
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
}
