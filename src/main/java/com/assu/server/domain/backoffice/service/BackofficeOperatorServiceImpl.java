package com.assu.server.domain.backoffice.service;

import com.assu.server.domain.auth.entity.CommonAuth;
import com.assu.server.domain.auth.entity.enums.AuthRealm;
import com.assu.server.domain.auth.repository.CommonAuthRepository;
import com.assu.server.domain.auth.security.adapter.RealmAuthAdapter;
import com.assu.server.domain.backoffice.dto.BackofficeOperatorCreateRequestDTO;
import com.assu.server.domain.backoffice.dto.BackofficeOperatorResponseDTO;
import com.assu.server.domain.backoffice.entity.BackofficeUser;
import com.assu.server.domain.backoffice.repository.BackofficeUserRepository;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.GeneralException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class BackofficeOperatorServiceImpl implements BackofficeOperatorService {

    private final MemberRepository memberRepository;
    private final BackofficeUserRepository backofficeUserRepository;
    private final CommonAuthRepository commonAuthRepository;
    private final List<RealmAuthAdapter> realmAuthAdapters;

    @Override
    public BackofficeOperatorResponseDTO createOperator(BackofficeOperatorCreateRequestDTO request) {
        if (commonAuthRepository.existsByEmail(request.email())) {
            throw new GeneralException(ErrorStatus.EXISTED_EMAIL);
        }

        Member member = memberRepository.save(Member.builder()
                .isLocationTermAgreed(true)
                .isMarketingTermAgreed(false)
                .role(UserRole.BACKOFFICE)
                .isActivated(ActivationStatus.ACTIVE)
                .build());

        RealmAuthAdapter adapter = pickAdapter(AuthRealm.COMMON);
        adapter.registerCredentials(member, request.email(), request.password());

        BackofficeUser backofficeUser = backofficeUserRepository.save(
                BackofficeUser.builder().member(member).name(request.name()).build());
        return BackofficeOperatorResponseDTO.from(member, backofficeUser, request.email());
    }

    @Override
    @Transactional(readOnly = true)
    public List<BackofficeOperatorResponseDTO> listOperators() {
        List<BackofficeUser> users = backofficeUserRepository.findAll();
        Map<Long, String> emailByMemberId =
                commonAuthRepository
                        .findAllById(users.stream().map(BackofficeUser::getId).toList())
                        .stream()
                        .collect(Collectors.toMap(CommonAuth::getId, CommonAuth::getEmail));
        return users.stream()
                .map(user ->
                        BackofficeOperatorResponseDTO.from(user.getMember(), user, emailByMemberId.get(user.getId())))
                .toList();
    }

    private RealmAuthAdapter pickAdapter(AuthRealm realm) {
        return realmAuthAdapters.stream()
                .filter(a -> a.supports(realm))
                .findFirst()
                .orElseThrow(() -> new GeneralException(ErrorStatus.AUTHORIZATION_EXCEPTION));
    }
}
