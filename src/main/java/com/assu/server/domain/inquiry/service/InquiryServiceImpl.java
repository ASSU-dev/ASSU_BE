package com.assu.server.domain.inquiry.service;

import com.assu.server.domain.common.dto.PageResponseDTO;
import com.assu.server.domain.inquiry.dto.InquiryCreateRequestDTO;
import com.assu.server.domain.inquiry.dto.InquiryResponseDTO;
import com.assu.server.domain.inquiry.entity.Inquiry;
import com.assu.server.domain.inquiry.entity.Inquiry.Status;
import com.assu.server.domain.inquiry.repository.InquiryRepository;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.DatabaseException;
import com.assu.server.global.exception.GeneralException;
import com.assu.server.global.util.DuplicateRequestGuard;
import com.assu.server.infra.discord.DiscordNotifier;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Transactional
@RequiredArgsConstructor
public class InquiryServiceImpl implements InquiryService {

    private final InquiryRepository inquiryRepository;
    private final MemberRepository memberRepository;
    private final MeterRegistry meterRegistry;
    private final DiscordNotifier discordNotifier;
    private final DuplicateRequestGuard duplicateRequestGuard;

    /** 문의 등록 */
    @Override
    public Long create(InquiryCreateRequestDTO inquiryCreateRequestDTO, Long memberId) {
        duplicateRequestGuard.acquire(
                "inquiry-create",
                memberId,
                DuplicateRequestGuard.DEFAULT_TTL,
                inquiryCreateRequestDTO.title(),
                inquiryCreateRequestDTO.content(),
                inquiryCreateRequestDTO.email());

        Member member = memberRepository
                .findById(memberId)
                .orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_MEMBER));

        Inquiry inquiry = Inquiry.create(
                member,
                inquiryCreateRequestDTO.title(),
                inquiryCreateRequestDTO.content(),
                inquiryCreateRequestDTO.email());

        inquiryRepository.save(inquiry);
        incrementAfterCommit(meterRegistry.counter("inquiry.created"));
        runAfterCommit(() -> discordNotifier.send("📬 새 문의가 접수되었습니다. 백오피스에서 확인해 주세요."));
        return inquiry.getId();
    }

    private void runAfterCommit(Runnable task) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            task.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                task.run();
            }
        });
    }

    private void incrementAfterCommit(Counter counter) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            counter.increment();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                counter.increment();
            }
        });
    }

    /** 문의 내역 조회 (status=all|waiting|answered) */
    @Override
    @Transactional(readOnly = true)
    public PageResponseDTO<InquiryResponseDTO> getInquiries(
            Inquiry.StatusFilter status, int page, int size, Long memberId) {
        if (page < 1) throw new GeneralException(ErrorStatus.PAGE_UNDER_ONE);
        if (size < 1 || size > 200) throw new GeneralException(ErrorStatus.PAGE_SIZE_INVALID);

        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<InquiryResponseDTO> result = list(status, pageable, memberId);
        return PageResponseDTO.of(result);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<InquiryResponseDTO> list(Inquiry.StatusFilter status, Pageable pageable, Long memberId) {
        Page<Inquiry> page = switch (status) {
            case WAITING -> inquiryRepository.findByMemberIdAndStatus(memberId, Status.WAITING, pageable);
            case ANSWERED -> inquiryRepository.findByMemberIdAndStatus(memberId, Status.ANSWERED, pageable);
            case ALL -> inquiryRepository.findByMemberId(memberId, pageable);
        };
        return page.map(InquiryResponseDTO::from);
    }

    /** 단건 상세 조회 */
    @Override
    @Transactional(readOnly = true)
    public InquiryResponseDTO get(Long id, Long memberId) {
        Inquiry inquiry =
                inquiryRepository.findById(id).orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_INQUIRY));

        if (!inquiry.getMember().getId().equals(memberId)) {
            throw new DatabaseException(ErrorStatus.FORBIDDEN_INQUIRY);
        }

        return InquiryResponseDTO.from(inquiry);
    }
}
