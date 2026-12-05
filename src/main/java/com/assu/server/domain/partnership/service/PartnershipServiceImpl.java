package com.assu.server.domain.partnership.service;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.certification.service.CertificationService;
import com.assu.server.domain.chat.dto.ChatRequestDTO;
import com.assu.server.domain.chat.entity.ChattingRoom;
import com.assu.server.domain.chat.repository.ChatRepository;
import com.assu.server.domain.chat.service.ChatService;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.notification.service.NotificationCommandService;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.domain.partnership.dto.AdminPartnershipCheckResponseDTO;
import com.assu.server.domain.partnership.dto.ManualPartnershipRequestDTO;
import com.assu.server.domain.partnership.dto.ManualPartnershipResponseDTO;
import com.assu.server.domain.partnership.dto.PartnerPartnershipCheckResponseDTO;
import com.assu.server.domain.partnership.dto.PartnershipDetailResponseDTO;
import com.assu.server.domain.partnership.dto.PartnershipDraftRequestDTO;
import com.assu.server.domain.partnership.dto.PartnershipDraftResponseDTO;
import com.assu.server.domain.partnership.dto.PartnershipFinalRequestDTO;
import com.assu.server.domain.partnership.dto.PartnershipStatusUpdateRequestDTO;
import com.assu.server.domain.partnership.dto.PartnershipStatusUpdateResponseDTO;
import com.assu.server.domain.partnership.dto.PartnershipUsageResponseDTO;
import com.assu.server.domain.partnership.dto.SuspendedPaperResponseDTO;
import com.assu.server.domain.partnership.dto.WritePartnershipRequestDTO;
import com.assu.server.domain.partnership.dto.WritePartnershipResponseDTO;
import com.assu.server.domain.partnership.entity.Paper;
import com.assu.server.domain.partnership.entity.PaperContent;
import com.assu.server.domain.partnership.repository.GoodsRepository;
import com.assu.server.domain.partnership.repository.PaperContentRepository;
import com.assu.server.domain.partnership.repository.PaperRepository;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.domain.store.service.StoreRegistrationLock;
import com.assu.server.domain.student.entity.PartnershipUsage;
import com.assu.server.domain.student.entity.Student;
import com.assu.server.domain.student.repository.PartnershipUsageRepository;
import com.assu.server.domain.student.repository.StudentRepository;
import com.assu.server.domain.student.service.StudentService;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.DatabaseException;
import com.assu.server.global.exception.GeneralException;
import com.assu.server.global.util.DuplicateRequestGuard;
import com.assu.server.infra.s3.AmazonS3Manager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional
@RequiredArgsConstructor
public class PartnershipServiceImpl implements PartnershipService {

    private final PartnershipUsageRepository partnershipUsageRepository;
    private final StudentRepository studentRepository;
    private final StudentService studentService;
    private final PaperContentRepository contentRepository;
    private final NotificationCommandService notificationService;
    private final ChatService chatService;
    private final ChatRepository chatRepository;
    private final PaperRepository paperRepository;
    private final PaperContentRepository paperContentRepository;
    private final GoodsRepository goodsRepository;
    private final AdminRepository adminRepository;
    private final PartnerRepository partnerRepository;
    private final StoreRepository storeRepository;
    private final AmazonS3Manager amazonS3Manager;
    private final DuplicateRequestGuard duplicateRequestGuard;
    private final StoreRegistrationLock storeRegistrationLock;
    private final CertificationService certificationService;

    @Override
    @Transactional
    public PartnershipUsageResponseDTO recordPartnershipUsage(PartnershipFinalRequestDTO dto, Member member) {
        PaperContent content = contentRepository
                .findById(dto.contentId())
                .orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_CONTENT));
        Paper paper = content.getPaper();
        if (paper.getStore() == null || !paper.getStore().getId().equals(dto.storeId())) {
            throw new GeneralException(ErrorStatus.NO_SUCH_CONTENT);
        }
        Store store = storeRepository
                .findById(dto.storeId())
                .orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_STORE));

        // 클라이언트가 보낸 userIds 대신 서버의 인증 기록으로 참여자를 정하고, 인증 한 건당 한 번만 기록한다
        List<Long> participantIds = certificationService.claimCertifiedParticipants(
                member.getId(), dto.storeId(), dto.sessionId(), dto.userIds());
        if (participantIds.isEmpty()) {
            return PartnershipUsageResponseDTO.of(false);
        }

        List<Student> studentsToUpdate = studentRepository.findAllById(participantIds);

        boolean isRequesterStamped = false;
        List<PartnershipUsage> usages = new ArrayList<>();
        for (Student student : studentsToUpdate) {
            boolean isStamped = studentService.addStampIfNotStampedToday(student.getId());
            if (student.getId().equals(member.getId())) {
                isRequesterStamped = isStamped;
            }
            usages.add(dto.toPartnershipUsage(student, paper.getId()));
        }

        partnershipUsageRepository.saveAll(usages);
        Partner partner = store.getPartner();
        Long partnerId = partner.getId();
        notificationService.sendOrder(partnerId, 0L, dto.tableNumber(), dto.partnershipContent());
        return PartnershipUsageResponseDTO.of(isRequesterStamped);
    }

    @Override
    @Transactional
    public WritePartnershipResponseDTO updatePartnership(
            WritePartnershipRequestDTO request, Long memberId, UserRole role) {
        if (request == null || memberId == null) {
            throw new DatabaseException(ErrorStatus._BAD_REQUEST);
        }

        Paper paper = paperRepository
                .findById(request.paperId())
                .orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_PAPER));
        assertPaperAccess(paper, memberId, role);

        request.updatePaper(paper);

        List<PaperContent> existingContents = paperContentRepository.findByPaperIdOrderByIdAsc(request.paperId());
        if (!existingContents.isEmpty()) {
            List<Long> contentIds =
                    existingContents.stream().map(PaperContent::getId).toList();
            goodsRepository.deleteAllByContentIds(contentIds);
            paperContentRepository.deleteAll(existingContents);
        }

        List<PaperContent> newContents = request.toPaperContents(paper);
        newContents = newContents.isEmpty() ? newContents : paperContentRepository.saveAll(newContents);

        return WritePartnershipResponseDTO.of(paper, newContents);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<WritePartnershipResponseDTO> listPartnershipsForAdmin(Pageable pageable, Long adminId) {
        Page<Paper> paperPage =
                paperRepository.findWithStoreByAdminIdAndStatus(adminId, ActivationStatus.ACTIVE, pageable);
        List<WritePartnershipResponseDTO> dtos = buildPartnershipDTOs(paperPage.getContent());
        return new PageImpl<>(dtos, pageable, paperPage.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<WritePartnershipResponseDTO> listPartnershipsForPartner(Pageable pageable, Long partnerId) {
        Page<Paper> paperPage =
                paperRepository.findWithAdminByPartnerIdAndStatus(partnerId, ActivationStatus.ACTIVE, pageable);
        List<WritePartnershipResponseDTO> dtos = buildPartnershipDTOs(paperPage.getContent());
        return new PageImpl<>(dtos, pageable, paperPage.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public PartnershipDetailResponseDTO getPartnership(Long partnershipId, Long memberId, UserRole role) {
        Paper paper = paperRepository
                .findById(partnershipId)
                .orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_PAPER));
        assertPaperAccess(paper, memberId, role);

        List<PaperContent> contents = paperContentRepository.findByPaperIdOrderByIdAsc(partnershipId);

        return PartnershipDetailResponseDTO.of(paper, contents);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SuspendedPaperResponseDTO> getSuspendedPapers(Long adminId) {
        List<Paper> suspendedPapers =
                paperRepository.findAllSuspendedByAdminWithNoPartner(ActivationStatus.SUSPEND, adminId);

        return suspendedPapers.stream().map(SuspendedPaperResponseDTO::of).toList();
    }

    @Override
    @Transactional
    public PartnershipStatusUpdateResponseDTO updatePartnershipStatus(
            Long partnershipId, PartnershipStatusUpdateRequestDTO request, Long memberId, UserRole role) {
        // 같은 상태 변경이 동시에 들어와도 한 요청만 이전 상태를 보고 안내 메시지·푸시를 보내도록 행을 잠근다
        Paper paper = paperRepository
                .findWithLockById(partnershipId)
                .orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_PAPER));
        assertPaperAccess(paper, memberId, role);

        if (request == null || request.status() == null) {
            throw new DatabaseException(ErrorStatus._BAD_REQUEST);
        }

        ActivationStatus prev = paper.getIsActivated();
        ActivationStatus next = parseStatus(request.status());

        if (next != prev) {
            assertStatusChangeAllowed(paper, prev, next, role);
        }
        paper.changeStatus(next);

        if (next == prev) {
            return PartnershipStatusUpdateResponseDTO.of(paper, prev, next);
        }

        Long adminId = paper.getAdmin().getId();
        Admin admin =
                adminRepository.findById(adminId).orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_ADMIN));
        Long partnerId = paper.getPartner().getId();
        Partner partner = partnerRepository
                .findById(partnerId)
                .orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_PARTNER));
        ChattingRoom chattingRoom =
                chatRepository.findChattingRoomByAdminIdAndPartnerId(admin.getId(), partner.getId());

        if (next.equals(ActivationStatus.SUSPEND)) {
            String guideMessage = partner.getName() + "님이 제휴 제안서를 전송했어요!\n내용을 확인 후 동의해 주세요";
            ChatRequestDTO.ChatMessageRequestDTO guideMessageRequest =
                    new ChatRequestDTO.ChatMessageRequestDTO(chattingRoom.getId(), partnerId, adminId, guideMessage);
            chatService.sendGuideMessage(guideMessageRequest);
            notificationService.sendChat(adminId, chattingRoom.getId(), partner.getName(), guideMessage);

        } else if (next.equals(ActivationStatus.ACTIVE)) {
            String guideMessage = "축하드립니다!\n" + "제휴 계약이 성립되었습니다. 제휴 계약서를 다시한번 확인해 보세요!";
            ChatRequestDTO.ChatMessageRequestDTO guideMessageRequest =
                    new ChatRequestDTO.ChatMessageRequestDTO(chattingRoom.getId(), adminId, partnerId, guideMessage);
            chatService.sendGuideMessage(guideMessageRequest);
            notificationService.sendChat(partnerId, chattingRoom.getId(), admin.getName(), guideMessage);
        }

        return PartnershipStatusUpdateResponseDTO.of(paper, prev, next);
    }

    @Override
    @Transactional
    public ManualPartnershipResponseDTO createManualPartnership(
            ManualPartnershipRequestDTO request, Long adminId, MultipartFile contractImage) {

        if (request == null || adminId == null) throw new DatabaseException(ErrorStatus._BAD_REQUEST);

        duplicateRequestGuard.acquire(
                "partnership-manual",
                adminId,
                DuplicateRequestGuard.DEFAULT_TTL,
                request.storeName(),
                request.storeDetailAddress(),
                request.selectedPlace().placeId(),
                request.selectedPlace().roadAddress(),
                request.selectedPlace().address(),
                request.partnershipPeriodStart(),
                request.partnershipPeriodEnd(),
                request.options(),
                contractImage == null ? null : contractImage.getOriginalFilename() + ":" + contractImage.getSize());
        String address = pickDisplayAddress(
                request.selectedPlace().roadAddress(), request.selectedPlace().address());
        // InnoDB REPEATABLE READ 스냅샷은 첫 SELECT 시점에 잡히므로 락은 어떤 조회보다 먼저 획득해야 선행 요청이 커밋한 가게가 보인다
        storeRegistrationLock.acquire(request.storeName(), address, request.storeDetailAddress());

        Admin admin =
                adminRepository.findById(adminId).orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_ADMIN));

        Store store = storeRepository
                .findByNameAndAddressAndDetailAddress(request.storeName(), address, request.storeDetailAddress())
                .orElse(null);

        boolean created = false;
        boolean reactivated = false;

        if (store == null) {
            store = Store.builder()
                    .name(request.storeName())
                    .address(address)
                    .detailAddress(request.storeDetailAddress())
                    .rate(0)
                    .isActivate(ActivationStatus.SUSPEND)
                    .build();
            store = storeRepository.save(store);
            created = true;
        } else if (store.getIsActivate() == ActivationStatus.INACTIVE) {
            store.changeStatus(ActivationStatus.SUSPEND);
            reactivated = true;
        }

        Paper paper = request.toPaper(admin, store, ActivationStatus.SUSPEND);
        paper = paperRepository.save(paper);

        if (contractImage != null && !contractImage.isEmpty()) {
            try {
                String keyName = amazonS3Manager.generateKeyName("contract-images");
                amazonS3Manager.uploadFile(keyName, contractImage);
                amazonS3Manager.deleteFileOnRollback(keyName);
                paper.updateContractImageKey(keyName);
                paperRepository.save(paper);
            } catch (Exception e) {
                throw new DatabaseException(ErrorStatus.IMAGE_UPLOAD_FAILED, e);
            }
        }

        List<PaperContent> savedContents =
                request.options() == null || request.options().isEmpty()
                        ? List.of()
                        : paperContentRepository.saveAll(request.toPaperContents(paper));

        var partnership = WritePartnershipResponseDTO.of(paper, savedContents);

        String url = (paper.getContractImageKey() == null)
                ? null
                : amazonS3Manager.generatePresignedUrl(paper.getContractImageKey());

        return ManualPartnershipResponseDTO.of(store, created, reactivated, url, partnership);
    }

    @Override
    @Transactional
    public PartnershipDraftResponseDTO createDraftPartnership(PartnershipDraftRequestDTO request, Long adminId) {
        duplicateRequestGuard.acquire(
                "partnership-draft", adminId, DuplicateRequestGuard.DEFAULT_TTL, request.partnerId());

        Admin admin =
                adminRepository.findById(adminId).orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_ADMIN));
        Partner partner = partnerRepository
                .findByIdAndMember_DeletedAtIsNull(request.partnerId())
                .orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_PARTNER));

        // 제휴업체가 아직 작성하지 않은 초안(BLANK)이 있으면 새로 만들지 않고 그 초안을 돌려줘 알림·안내 메시지 중복을 막는다
        Optional<Paper> pendingDraft = paperRepository.findTopByAdmin_IdAndPartner_IdAndIsActivatedInOrderByIdDesc(
                admin.getId(), partner.getId(), List.of(ActivationStatus.BLANK));
        if (pendingDraft.isPresent()) {
            return PartnershipDraftResponseDTO.of(pendingDraft.get());
        }

        Store store = storeRepository
                .findByPartner(partner)
                .orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_STORE));

        Paper draftPaper = request.toDraftPaper(admin, partner, store);
        paperRepository.save(draftPaper);

        notificationService.sendPartnerProposal(partner.getId(), draftPaper.getId(), admin.getName());

        ChattingRoom chattingRoom =
                chatRepository.findChattingRoomByAdminIdAndPartnerId(admin.getId(), partner.getId());

        String guideMessage = admin.getName() + "님이 제휴 제안서 초안을 전송했어요! 확인 후 제휴 제안서를 작성해 주세요";
        ChatRequestDTO.ChatMessageRequestDTO guideMessageRequest = new ChatRequestDTO.ChatMessageRequestDTO(
                chattingRoom.getId(), admin.getId(), partner.getId(), guideMessage);

        // 5. 완성된 DTO를 사용해서 안내 메시지를 전송합니다.
        chatService.sendGuideMessage(guideMessageRequest);
        notificationService.sendChat(partner.getId(), chattingRoom.getId(), admin.getName(), guideMessage);

        return PartnershipDraftResponseDTO.of(draftPaper);
    }

    @Override
    @Transactional
    public void deletePartnership(Long paperId, Long memberId, UserRole role) {
        Paper paper =
                paperRepository.findById(paperId).orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_PAPER));
        assertPaperAccess(paper, memberId, role);

        // 0. paperContent + goods 삭제
        List<PaperContent> contentsToDelete = paperContentRepository.findByPaperIdOrderByIdAsc(paperId);
        if (contentsToDelete != null && !contentsToDelete.isEmpty()) {
            List<Long> contentIds =
                    contentsToDelete.stream().map(PaperContent::getId).toList();

            goodsRepository.deleteAllByContentIds(contentIds);
            paperContentRepository.deleteAll(contentsToDelete);
        }

        // 1. store 참조를 미리 잡아두기 (paper 삭제 후 사용)
        Store store = paper.getStore();
        boolean isTempStore = (store != null && paper.getPartner() == null);

        // 2. paper 삭제
        paperRepository.delete(paper);

        // 3) 임시 store 삭제 (재사용 중이면 보존)
        if (isTempStore) {
            Long storeId = store.getId();

            // 남은 paper 참조 수
            long remainingPaperRefs = paperRepository.countByStore_Id(storeId);

            if (remainingPaperRefs == 0) {
                storeRepository.delete(store);
            }
        }
    }

    @Override
    @Transactional
    public void deleteSuspendedPaper(Long paperId, Long adminId) {
        Paper paper =
                paperRepository.findById(paperId).orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_PAPER));

        if (!paper.getAdmin().getId().equals(adminId)) {
            throw new GeneralException(ErrorStatus._FORBIDDEN);
        }

        if (paper.getIsActivated() != ActivationStatus.SUSPEND) {
            throw new GeneralException(ErrorStatus._BAD_REQUEST);
        }

        List<PaperContent> contentsToDelete = paperContentRepository.findByPaperIdOrderByIdAsc(paperId);
        if (contentsToDelete != null && !contentsToDelete.isEmpty()) {
            List<Long> contentIds =
                    contentsToDelete.stream().map(PaperContent::getId).toList();

            goodsRepository.deleteAllByContentIds(contentIds);
            paperContentRepository.deleteAll(contentsToDelete);
        }

        Store store = paper.getStore();
        boolean isTempStore = (store != null && paper.getPartner() == null);

        paperRepository.delete(paper);

        if (isTempStore) {
            Long storeId = store.getId();
            long remainingPaperRefs = paperRepository.countByStore_Id(storeId);
            if (remainingPaperRefs == 0) {
                storeRepository.delete(store);
            }
        }
    }

    // Todo: 추후 checkPartnershipWithPartner와 checkPartnershipWithAdmin를 Role 기반 로직으로 변경하여 메소드 합칠 것
    @Override
    @Transactional(readOnly = true)
    public AdminPartnershipCheckResponseDTO checkPartnershipWithPartner(Long adminId, Long partnerId) {

        Partner partner = partnerRepository
                .findById(partnerId)
                .orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_PARTNER));

        List<ActivationStatus> targetStatuses =
                List.of(ActivationStatus.ACTIVE, ActivationStatus.SUSPEND, ActivationStatus.BLANK);
        boolean isPartnered =
                paperRepository.existsByAdmin_IdAndPartner_IdAndIsActivatedIn(adminId, partnerId, targetStatuses);

        Long paperId = null;
        String status = "NONE";

        if (isPartnered) {
            Optional<Paper> latestActiveOrSuspendPaper =
                    paperRepository.findTopByAdmin_IdAndPartner_IdAndIsActivatedInOrderByIdDesc(
                            adminId, partnerId, targetStatuses);

            if (latestActiveOrSuspendPaper.isPresent()) {
                Paper paper = latestActiveOrSuspendPaper.get();
                paperId = paper.getId();
                status = paper.getIsActivated().name();
            }
        }

        return AdminPartnershipCheckResponseDTO.of(partner, paperId, isPartnered, status);
    }

    @Override
    @Transactional(readOnly = true)
    public PartnerPartnershipCheckResponseDTO checkPartnershipWithAdmin(Long partnerId, Long adminId) {

        Admin admin =
                adminRepository.findById(adminId).orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_ADMIN));

        List<ActivationStatus> targetStatuses =
                List.of(ActivationStatus.ACTIVE, ActivationStatus.SUSPEND, ActivationStatus.BLANK);
        boolean isPartnered =
                paperRepository.existsByAdmin_IdAndPartner_IdAndIsActivatedIn(adminId, partnerId, targetStatuses);

        Long paperId = null;
        String status = "NONE";

        if (isPartnered) {
            Optional<Paper> latestActiveOrSuspendPaper =
                    paperRepository.findTopByAdmin_IdAndPartner_IdAndIsActivatedInOrderByIdDesc(
                            adminId, partnerId, targetStatuses);

            if (latestActiveOrSuspendPaper.isPresent()) {
                Paper paper = latestActiveOrSuspendPaper.get();
                paperId = paper.getId();
                status = paper.getIsActivated().name();
            }
        }

        return PartnerPartnershipCheckResponseDTO.of(admin, paperId, isPartnered, status);
    }

    private List<WritePartnershipResponseDTO> buildPartnershipDTOs(List<Paper> papers) {
        if (papers == null || papers.isEmpty()) return List.of();

        List<Long> paperIds = papers.stream().map(Paper::getId).toList();
        List<PaperContent> allContents = paperContentRepository
                .findAllByPaperIdIn(paperIds, Pageable.unpaged())
                .getContent();

        Map<Long, List<PaperContent>> byPaperId = allContents.stream()
                .collect(Collectors.groupingBy(pc -> pc.getPaper().getId()));

        List<WritePartnershipResponseDTO> result = new ArrayList<>(papers.size());
        for (Paper p : papers) {
            result.add(WritePartnershipResponseDTO.of(p, byPaperId.getOrDefault(p.getId(), List.of())));
        }
        return result;
    }

    private ActivationStatus parseStatus(String raw) {
        try {
            return ActivationStatus.valueOf(raw.trim().toUpperCase());
        } catch (Exception e) {
            throw new DatabaseException(ErrorStatus._BAD_REQUEST);
        }
    }

    private void assertStatusChangeAllowed(Paper paper, ActivationStatus prev, ActivationStatus next, UserRole role) {
        if (paper.getPartner() == null) {
            throw new GeneralException(ErrorStatus.PAPER_WITHOUT_PARTNER);
        }
        if (prev == ActivationStatus.INACTIVE) {
            throw new GeneralException(ErrorStatus.PAPER_ALREADY_TERMINATED);
        }
        if (!canRequestStatus(role, next)) {
            throw new GeneralException(ErrorStatus.PAPER_STATUS_CHANGE_FORBIDDEN);
        }
    }

    // SUSPEND 안내 메시지는 제휴업체 명의, ACTIVE 안내 메시지는 학생회 명의로 나가므로 각 상태는 해당 역할만 요청할 수 있다
    private boolean canRequestStatus(UserRole role, ActivationStatus next) {
        return switch (next) {
            case SUSPEND -> role == UserRole.PARTNER;
            case ACTIVE -> role == UserRole.ADMIN;
            case INACTIVE -> role == UserRole.ADMIN || role == UserRole.PARTNER;
            case BLANK -> false;
        };
    }

    private String pickDisplayAddress(String road, String jibun) {
        return (road != null && !road.isBlank()) ? road : jibun;
    }

    private void assertPaperAccess(Paper paper, Long memberId, UserRole role) {
        if (role == UserRole.ADMIN && paper.getAdmin().getId().equals(memberId)) {
            return;
        }
        if (role == UserRole.PARTNER
                && paper.getPartner() != null
                && paper.getPartner().getId().equals(memberId)) {
            return;
        }
        throw new GeneralException(ErrorStatus._FORBIDDEN);
    }
}
