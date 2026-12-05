package com.assu.server.domain.student.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.common.entity.enums.University;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.notification.service.NotificationCommandService;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partnership.entity.Paper;
import com.assu.server.domain.partnership.entity.PaperContent;
import com.assu.server.domain.partnership.repository.PaperContentRepository;
import com.assu.server.domain.partnership.repository.PaperRepository;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.entity.enums.StoreCategory;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.domain.student.dto.StudentResponseDTO;
import com.assu.server.domain.student.entity.Student;
import com.assu.server.domain.student.entity.UserPaper;
import com.assu.server.domain.student.repository.PartnershipUsageRepository;
import com.assu.server.domain.student.repository.StampEventApplicantRepository;
import com.assu.server.domain.student.repository.StudentRepository;
import com.assu.server.domain.student.repository.UserPaperRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.DatabaseException;
import com.assu.server.infra.discord.DiscordNotifier;
import com.assu.server.infra.s3.ImageCdnManager;
import com.assu.server.infra.s3.ImageSize;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class StudentServiceImplTest {

    @InjectMocks
    private StudentServiceImpl studentService;

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private UserPaperRepository userPaperRepository;

    @Mock
    private PaperContentRepository paperContentRepository;

    @Mock
    private StoreRepository storeRepository;

    @Mock
    private PartnershipUsageRepository partnershipUsageRepository;

    @Mock
    private StampEventApplicantRepository stampEventApplicantRepository;

    @Mock
    private AdminRepository adminRepository;

    @Mock
    private PaperRepository paperRepository;

    @Mock
    private NotificationCommandService notificationCommandService;

    @Mock
    private DiscordNotifier discordNotifier;

    @Mock
    private ImageCdnManager imageCdnManager;

    @Mock
    private TransactionTemplate transactionTemplate;

    private static final Long STUDENT_ID = 1L;

    // ===== getStamp / addStamp =====

    @Test
    @DisplayName("존재하지 않는 학생이 스탬프를 조회하면 NO_SUCH_STUDENT 예외가 발생한다")
    void getStamp_StudentNotFound_ThrowsException() {
        // 1. Given
        when(studentRepository.findById(STUDENT_ID)).thenReturn(Optional.empty());

        // 2. When
        DatabaseException exception = assertThrows(DatabaseException.class, () -> studentService.getStamp(STUDENT_ID));

        // 3. Then
        assertEquals(ErrorStatus.NO_SUCH_STUDENT, exception.getCode());
    }

    @Test
    @DisplayName("스탬프 적립 시 스탬프가 1 증가한다")
    void addStamp_Success_IncrementsStamp() {
        // 1. Given
        Student student = Student.builder()
                .id(STUDENT_ID)
                .university(University.SSU)
                .stamp(3)
                .build();
        when(studentRepository.findByIdForUpdate(STUDENT_ID)).thenReturn(Optional.of(student));

        // 2. When
        StudentResponseDTO.CheckStampResponseDTO response = studentService.addStamp(STUDENT_ID);

        // 3. Then
        assertEquals(4, response.stamp());
        assertEquals("스탬프가 적립되었습니다.", response.message());
        verify(stampEventApplicantRepository, never()).save(any());
    }

    @Test
    @DisplayName("스탬프가 10개가 되면 이벤트에 자동 응모되고 스탬프가 0으로 초기화된다")
    void addStamp_TenthStamp_AppliesEventAndResets() {
        // 1. Given
        Student student = Student.builder()
                .id(STUDENT_ID)
                .university(University.SSU)
                .stamp(9)
                .build();
        when(studentRepository.findByIdForUpdate(STUDENT_ID)).thenReturn(Optional.of(student));

        // 2. When
        StudentResponseDTO.CheckStampResponseDTO response = studentService.addStamp(STUDENT_ID);

        // 3. Then
        assertEquals(0, response.stamp());
        assertEquals("스탬프 10개를 모아 자동 응모 되었습니다.", response.message());
        verify(stampEventApplicantRepository, times(1)).save(any());
        verify(notificationCommandService, times(1)).sendStamp(STUDENT_ID);
        verify(discordNotifier, times(1)).send(any());
    }

    @Test
    @DisplayName("오늘 이미 스탬프를 적립한 학생이 다시 적립하면 STAMP_ALREADY_APPLIED_TODAY 예외가 발생한다")
    void addStamp_AlreadyStampedToday_ThrowsException() {
        // 1. Given
        Student student = Student.builder()
                .id(STUDENT_ID)
                .university(University.SSU)
                .stamp(3)
                .build();
        student.addStamp();
        when(studentRepository.findByIdForUpdate(STUDENT_ID)).thenReturn(Optional.of(student));

        // 2. When
        DatabaseException exception = assertThrows(DatabaseException.class, () -> studentService.addStamp(STUDENT_ID));

        // 3. Then
        assertEquals(ErrorStatus.STAMP_ALREADY_APPLIED_TODAY, exception.getCode());
        verify(stampEventApplicantRepository, never()).save(any());
    }

    @Test
    @DisplayName("오늘 스탬프를 적립하지 않은 학생은 제휴 이용 시 스탬프가 1 증가한다")
    void addStampIfNotStampedToday_NotStampedToday_IncrementsStamp() {
        // 1. Given
        Student student = Student.builder()
                .id(STUDENT_ID)
                .university(University.SSU)
                .stamp(3)
                .build();
        when(studentRepository.findByIdForUpdate(STUDENT_ID)).thenReturn(Optional.of(student));

        // 2. When
        boolean isStamped = studentService.addStampIfNotStampedToday(STUDENT_ID);

        // 3. Then
        assertTrue(isStamped);
        assertEquals(4, student.getStamp());
        assertTrue(student.isStampedToday());
    }

    @Test
    @DisplayName("오늘 이미 스탬프를 적립한 학생은 제휴 이용 시 예외 없이 적립을 건너뛴다")
    void addStampIfNotStampedToday_AlreadyStampedToday_SkipsWithoutException() {
        // 1. Given
        Student student = Student.builder()
                .id(STUDENT_ID)
                .university(University.SSU)
                .stamp(3)
                .build();
        student.addStamp();
        when(studentRepository.findByIdForUpdate(STUDENT_ID)).thenReturn(Optional.of(student));

        // 2. When
        boolean isStamped = assertDoesNotThrow(() -> studentService.addStampIfNotStampedToday(STUDENT_ID));

        // 3. Then
        assertFalse(isStamped);
        assertEquals(4, student.getStamp());
        verify(stampEventApplicantRepository, never()).save(any());
    }

    @Test
    @DisplayName("오늘 스탬프를 적립하지 않은 학생이 제휴 이용으로 10개를 달성하면 이벤트에 자동 응모된다")
    void addStampIfNotStampedToday_TenthStamp_AppliesEventAndResets() {
        // 1. Given
        Student student = Student.builder()
                .id(STUDENT_ID)
                .university(University.SSU)
                .stamp(9)
                .build();
        when(studentRepository.findByIdForUpdate(STUDENT_ID)).thenReturn(Optional.of(student));

        // 2. When
        boolean isStamped = studentService.addStampIfNotStampedToday(STUDENT_ID);

        // 3. Then
        assertTrue(isStamped);
        assertEquals(0, student.getStamp());
        verify(stampEventApplicantRepository, times(1)).save(any());
        verify(notificationCommandService, times(1)).sendStamp(STUDENT_ID);
    }

    // ===== getUsablePartnership =====

    private UserPaper usablePartnershipWithPartner(Long paperId, Long contentId, String profileKey) {
        Admin admin =
                Admin.builder().id(10L).name("총학생회").isPhoneVerified(false).build();
        Member member = mock(Member.class);
        when(member.getProfileUrl()).thenReturn(profileKey);
        Partner partner = mock(Partner.class);
        when(partner.getMember()).thenReturn(member);
        Store store = Store.builder().id(500L).name("역전할머니 맥주").partner(partner).build();
        Paper paper = Paper.builder().id(paperId).admin(admin).store(store).build();
        PaperContent content =
                PaperContent.builder().id(contentId).paper(paper).benefit("안주").build();
        return UserPaper.builder().paper(paper).paperContent(content).build();
    }

    private UserPaper paperPartnerOnlyPartnership(Long paperId, Long contentId, String profileKey) {
        Member member = mock(Member.class);
        when(member.getProfileUrl()).thenReturn(profileKey);
        Partner partner = mock(Partner.class);
        when(partner.getMember()).thenReturn(member);
        Store store = Store.builder().id(501L).build();
        Paper paper = Paper.builder().id(paperId).partner(partner).store(store).build();
        PaperContent content = PaperContent.builder().id(contentId).paper(paper).build();
        return UserPaper.builder().paper(paper).paperContent(content).build();
    }

    private Store store(Long storeId) {
        return Store.builder().id(storeId).name("store-" + storeId).build();
    }

    private UserPaper usablePartnership(Long paperId, Long contentId, String benefit) {
        Admin admin =
                Admin.builder().id(10L).name("총학생회").isPhoneVerified(false).build();
        Store store = Store.builder().id(500L).name("역전할머니 맥주").build();
        Paper paper = Paper.builder().id(paperId).admin(admin).store(store).build();
        PaperContent content = PaperContent.builder()
                .id(contentId)
                .paper(paper)
                .benefit(benefit)
                .build();
        return UserPaper.builder().paper(paper).paperContent(content).build();
    }

    @Test
    @DisplayName("all=false면 사용 가능한 제휴를 최대 2개까지만 반환한다")
    void getUsablePartnership_NotAll_LimitsToTwo() {
        // 1. Given (사용 가능한 제휴 3건)
        UserPaper first = usablePartnership(102L, 1002L, "주류");
        UserPaper firstExtra = UserPaper.builder()
                .paper(first.getPaper())
                .paperContent(PaperContent.builder()
                        .id(1003L)
                        .paper(first.getPaper())
                        .benefit("안주")
                        .build())
                .build();
        UserPaper second = usablePartnership(101L, 1001L, "음료");
        when(userPaperRepository.findActivePaperIdsByStudentId(eq(STUDENT_ID), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(List.of(102L, 101L));
        when(userPaperRepository.findByStudentIdAndPaperIdIn(STUDENT_ID, List.of(102L, 101L)))
                .thenReturn(List.of(first, firstExtra, second));

        // 2. When
        List<StudentResponseDTO.UsablePartnershipDTO> result =
                studentService.getUsablePartnership(STUDENT_ID, false, null, null);

        // 3. Then
        assertEquals(2, result.size());
        assertEquals(102L, result.get(0).paperId());
        assertEquals(1, result.get(0).extraCount());
        assertEquals("주류", result.get(0).benefit());
        assertEquals(101L, result.get(1).paperId());
        assertEquals(0, result.get(1).extraCount());
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(userPaperRepository)
                .findActivePaperIdsByStudentId(eq(STUDENT_ID), isNull(), isNull(), pageableCaptor.capture());
        assertEquals(2, pageableCaptor.getValue().getPageSize());
        verify(userPaperRepository, never()).findActivePartnershipsByStudentId(any(), any(), any());
    }

    @Test
    @DisplayName("all=true면 사용 가능한 제휴 전체를 반환한다")
    void getUsablePartnership_All_ReturnsEverything() {
        // 1. Given
        List<UserPaper> userPapers = List.of(
                usablePartnership(100L, 1000L, "안주"),
                usablePartnership(101L, 1001L, "음료"),
                usablePartnership(102L, 1002L, "주류"));
        when(userPaperRepository.findActivePartnershipsByStudentId(STUDENT_ID, null, null))
                .thenReturn(userPapers);

        // 2. When
        List<StudentResponseDTO.UsablePartnershipDTO> result =
                studentService.getUsablePartnership(STUDENT_ID, true, null, null);

        // 3. Then
        assertEquals(3, result.size());
        assertEquals("총학생회", result.get(0).adminName());
        assertEquals("역전할머니 맥주", result.get(0).partnerName());
    }

    @Test
    @DisplayName("storeCategory=BAR이면 레포지토리에 BAR가 전달되고 반환된 BAR 결과만 노출된다")
    void getUsablePartnership_WithStoreCategory_PassesCategoryToRepository() {
        // 1. Given - DB가 BAR만 필터링해서 2건 반환한다고 가정
        List<UserPaper> barUserPapers =
                List.of(usablePartnership(100L, 1000L, "안주"), usablePartnership(101L, 1001L, "주류"));
        when(userPaperRepository.findActivePartnershipsByStudentId(STUDENT_ID, StoreCategory.BAR, null))
                .thenReturn(barUserPapers);

        // null이면 전체(BAR 2개 + RESTAURANT 1개) 반환
        List<UserPaper> allUserPapers = List.of(
                usablePartnership(100L, 1000L, "안주"),
                usablePartnership(101L, 1001L, "주류"),
                usablePartnership(102L, 1002L, "파스타"));
        when(userPaperRepository.findActivePartnershipsByStudentId(STUDENT_ID, null, null))
                .thenReturn(allUserPapers);

        // 2. When
        List<StudentResponseDTO.UsablePartnershipDTO> barResult =
                studentService.getUsablePartnership(STUDENT_ID, true, StoreCategory.BAR, null);
        List<StudentResponseDTO.UsablePartnershipDTO> allResult =
                studentService.getUsablePartnership(STUDENT_ID, true, null, null);

        // 3. Then
        assertEquals(2, barResult.size());
        assertEquals(3, allResult.size());
        verify(userPaperRepository).findActivePartnershipsByStudentId(STUDENT_ID, StoreCategory.BAR, null);
        verify(userPaperRepository).findActivePartnershipsByStudentId(STUDENT_ID, null, null);
    }

    @Test
    @DisplayName("adminId를 지정하면 레포지토리에 adminId가 전달되고 반환된 결과만 노출된다")
    void getUsablePartnership_WithAdminId_PassesAdminIdToRepository() {
        // 1. Given - DB가 adminId=10으로 필터링해서 1건 반환한다고 가정
        List<UserPaper> filtered = List.of(usablePartnership(100L, 1000L, "안주"));
        when(userPaperRepository.findActivePartnershipsByStudentId(STUDENT_ID, null, 10L))
                .thenReturn(filtered);

        List<UserPaper> all = List.of(usablePartnership(100L, 1000L, "안주"), usablePartnership(101L, 1001L, "음료"));
        when(userPaperRepository.findActivePartnershipsByStudentId(STUDENT_ID, null, null))
                .thenReturn(all);

        // 2. When
        List<StudentResponseDTO.UsablePartnershipDTO> filteredResult =
                studentService.getUsablePartnership(STUDENT_ID, true, null, 10L);
        List<StudentResponseDTO.UsablePartnershipDTO> allResult =
                studentService.getUsablePartnership(STUDENT_ID, true, null, null);

        // 3. Then
        assertEquals(1, filteredResult.size());
        assertEquals(2, allResult.size());
        verify(userPaperRepository).findActivePartnershipsByStudentId(STUDENT_ID, null, 10L);
        verify(userPaperRepository).findActivePartnershipsByStudentId(STUDENT_ID, null, null);
    }

    @Test
    @DisplayName("파트너 프로필 이미지가 있으면 getUsablePartnership은 썸네일(THUMBNAIL) 이미지 URL을 반환한다")
    void getUsablePartnership_WithPartnerProfileUrl_ReturnsThumbnailUrl() {
        // given
        UserPaper up = paperPartnerOnlyPartnership(100L, 1000L, "partners/42/profile.jpg");
        when(userPaperRepository.findActivePartnershipsByStudentId(STUDENT_ID, null, null))
                .thenReturn(List.of(up));
        when(imageCdnManager.generateUrl("partners/42/profile.jpg", ImageSize.THUMBNAIL))
                .thenReturn("https://cdn.url");

        // when
        List<StudentResponseDTO.UsablePartnershipDTO> result =
                studentService.getUsablePartnership(STUDENT_ID, true, null, null);

        // then
        assertEquals("https://cdn.url", result.get(0).partnerProfileUrl());
    }

    @Test
    @DisplayName("파트너가 없으면 getUsablePartnership의 partnerProfileUrl은 null이다")
    void getUsablePartnership_NoPartner_ReturnsNullProfileUrl() {
        // given (기존 helper는 partner 없는 store)
        UserPaper up = usablePartnership(100L, 1000L, "안주");
        when(userPaperRepository.findActivePartnershipsByStudentId(STUDENT_ID, null, null))
                .thenReturn(List.of(up));

        // when
        List<StudentResponseDTO.UsablePartnershipDTO> result =
                studentService.getUsablePartnership(STUDENT_ID, true, null, null);

        // then
        assertNull(result.get(0).partnerProfileUrl());
        verify(imageCdnManager, never()).generateUrl(anyString(), any());
    }

    // ===== getRecommendPartnership =====

    private void givenCarouselStores(List<Store> stores) {
        when(storeRepository.findDistinctActiveStoreIdsByStudentId(STUDENT_ID))
                .thenReturn(stores.stream().map(Store::getId).toList());
        when(storeRepository.findAllWithPartnerByIdIn(anyCollection())).thenAnswer(inv -> {
            Collection<Long> ids = inv.getArgument(0);
            return stores.stream().filter(s -> ids.contains(s.getId())).toList();
        });
    }

    private List<Store> stores(int count) {
        List<Store> stores = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            stores.add(store((long) (100 + i)));
        }
        return stores;
    }

    @Test
    @DisplayName("이용 가능한 제휴가 10개 이하면 전체를 반환한다")
    void getRecommendPartnership_LessThan10_ReturnsAll() {
        // given
        givenCarouselStores(stores(3));
        when(paperContentRepository.findLatestByStoreIdIn(anyCollection())).thenReturn(List.of());

        // when
        List<StudentResponseDTO.RecommendCarouselDTO> result =
                studentService.getRecommendCarouselPartnership(STUDENT_ID);

        // then
        assertEquals(3, result.size());
    }

    @Test
    @DisplayName("이용 가능한 제휴가 10개를 초과하면 10개만 반환한다")
    void getRecommendPartnership_MoreThan10_Returns10() {
        // given
        givenCarouselStores(stores(20));
        when(paperContentRepository.findLatestByStoreIdIn(anyCollection())).thenReturn(List.of());

        // when
        List<StudentResponseDTO.RecommendCarouselDTO> result =
                studentService.getRecommendCarouselPartnership(STUDENT_ID);

        // then
        assertEquals(10, result.size());
        assertEquals(
                10,
                result.stream()
                        .map(StudentResponseDTO.RecommendCarouselDTO::storeId)
                        .distinct()
                        .count());
    }

    @Test
    @DisplayName("이용 가능한 제휴가 없으면 상세 조회 없이 빈 리스트를 반환한다")
    void getRecommendPartnership_Empty_ReturnsEmptyList() {
        // given
        when(storeRepository.findDistinctActiveStoreIdsByStudentId(STUDENT_ID)).thenReturn(List.of());

        // when
        List<StudentResponseDTO.RecommendCarouselDTO> result =
                studentService.getRecommendCarouselPartnership(STUDENT_ID);

        // then
        assertTrue(result.isEmpty());
        verify(storeRepository, never()).findAllWithPartnerByIdIn(anyCollection());
        verify(paperContentRepository, never()).findLatestByStoreIdIn(anyCollection());
    }

    @Test
    @DisplayName("10개 초과 시 선택된 10개 업체 ID로만 업체와 콘텐츠를 조회한다")
    void getRecommendPartnership_MoreThan10_QueriesOnlySelectedStoreIds() {
        // given
        givenCarouselStores(stores(20));
        when(paperContentRepository.findLatestByStoreIdIn(anyCollection())).thenReturn(List.of());

        // when
        studentService.getRecommendCarouselPartnership(STUDENT_ID);

        // then
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<Long>> storeCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(storeRepository).findAllWithPartnerByIdIn(storeCaptor.capture());
        assertEquals(10, storeCaptor.getValue().size());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<Long>> contentCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(paperContentRepository).findLatestByStoreIdIn(contentCaptor.capture());
        assertEquals(storeCaptor.getValue(), contentCaptor.getValue());
    }

    @Test
    @DisplayName("파트너 프로필 이미지가 있으면 getRecommendCarouselPartnership은 썸네일(THUMBNAIL) 이미지 URL을 반환한다")
    void getRecommendCarouselPartnership_WithPartnerProfileUrl_ReturnsThumbnailUrl() {
        // given
        UserPaper up = usablePartnershipWithPartner(100L, 1000L, "partners/42/profile.jpg");
        givenCarouselStores(List.of(up.getPaper().getStore()));
        when(paperContentRepository.findLatestByStoreIdIn(anyCollection())).thenReturn(List.of());
        when(imageCdnManager.generateUrl("partners/42/profile.jpg", ImageSize.THUMBNAIL))
                .thenReturn("https://cdn.url");

        // when
        List<StudentResponseDTO.RecommendCarouselDTO> result =
                studentService.getRecommendCarouselPartnership(STUDENT_ID);

        // then
        assertEquals("https://cdn.url", result.get(0).partnerProfileUrl());
    }

    @Test
    @DisplayName("파트너가 없으면 getRecommendCarouselPartnership의 partnerProfileUrl은 null이다")
    void getRecommendCarouselPartnership_NoPartner_ReturnsNullProfileUrl() {
        // given
        UserPaper up = usablePartnership(100L, 1000L, "안주");
        givenCarouselStores(List.of(up.getPaper().getStore()));
        when(paperContentRepository.findLatestByStoreIdIn(anyCollection())).thenReturn(List.of());

        // when
        List<StudentResponseDTO.RecommendCarouselDTO> result =
                studentService.getRecommendCarouselPartnership(STUDENT_ID);

        // then
        assertNull(result.get(0).partnerProfileUrl());
        verify(imageCdnManager, never()).generateUrl(anyString(), any());
    }

    @Test
    @DisplayName("업체의 대표 콘텐츠가 있으면 혜택 문구를 반환한다")
    void getRecommendCarouselPartnership_WithContent_ReturnsBenefit() {
        // given
        Store store = store(500L);
        Paper paper = Paper.builder().id(100L).store(store).build();
        PaperContent content =
                PaperContent.builder().id(1000L).paper(paper).benefit("안주").build();
        givenCarouselStores(List.of(store));
        when(paperContentRepository.findLatestByStoreIdIn(List.of(500L))).thenReturn(List.of(content));

        // when
        List<StudentResponseDTO.RecommendCarouselDTO> result =
                studentService.getRecommendCarouselPartnership(STUDENT_ID);

        // then
        assertEquals(1, result.size());
        assertEquals("안주", result.get(0).benefit());
        assertEquals(500L, result.get(0).storeId());
        assertEquals("store-500", result.get(0).partnerName());
    }

    @Test
    @DisplayName("대표 콘텐츠가 없는 업체는 혜택 문구를 null로 반환한다")
    void getRecommendCarouselPartnership_NoContent_ReturnsNullBenefit() {
        // given
        Store store = store(500L);
        givenCarouselStores(List.of(store));
        when(paperContentRepository.findLatestByStoreIdIn(List.of(500L))).thenReturn(List.of());

        // when
        List<StudentResponseDTO.RecommendCarouselDTO> result =
                studentService.getRecommendCarouselPartnership(STUDENT_ID);

        // then
        assertEquals(1, result.size());
        assertNull(result.get(0).benefit());
        assertEquals(500L, result.get(0).storeId());
    }

    @Test
    @DisplayName("한 업체에 콘텐츠가 여러 개 조회되면 먼저 조회된 콘텐츠를 사용한다")
    void getRecommendCarouselPartnership_MultipleContentsPerStore_UsesFirstContent() {
        // given
        Store store = store(500L);
        Paper paper = Paper.builder().id(100L).store(store).build();
        PaperContent latest =
                PaperContent.builder().id(1002L).paper(paper).benefit("최신").build();
        PaperContent older =
                PaperContent.builder().id(1001L).paper(paper).benefit("이전").build();
        givenCarouselStores(List.of(store));
        when(paperContentRepository.findLatestByStoreIdIn(List.of(500L))).thenReturn(List.of(latest, older));

        // when
        List<StudentResponseDTO.RecommendCarouselDTO> result =
                studentService.getRecommendCarouselPartnership(STUDENT_ID);

        // then
        assertEquals(1, result.size());
        assertEquals("최신", result.get(0).benefit());
    }

    // ===== syncUserPapersForStudent =====

    @Test
    @DisplayName("매칭되는 관리자가 없으면 UserPaper를 생성하지 않는다")
    void syncUserPapersForStudent_NoMatchingAdmins_DoesNothing() {
        // 1. Given
        Student student =
                Student.builder().id(STUDENT_ID).university(University.SSU).build();
        when(studentRepository.findById(STUDENT_ID)).thenReturn(Optional.of(student));
        when(adminRepository.findMatchingAdmins(any(), any(), any())).thenReturn(List.of());

        // 2. When
        studentService.syncUserPapersForStudent(STUDENT_ID);

        // 3. Then
        verify(paperRepository, never()).findActivePapersByAdminIds(anyList(), any(), any());
        verify(userPaperRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("이미 보유한 제휴는 제외하고 새로운 제휴만 UserPaper로 저장한다")
    void syncUserPapersForStudent_SavesOnlyNewPapers() {
        // 1. Given
        Student student =
                Student.builder().id(STUDENT_ID).university(University.SSU).build();
        when(studentRepository.findById(STUDENT_ID)).thenReturn(Optional.of(student));

        Admin admin =
                Admin.builder().id(10L).name("총학생회").isPhoneVerified(false).build();
        when(adminRepository.findMatchingAdmins(any(), any(), any())).thenReturn(List.of(admin));

        Paper paper = Paper.builder().id(100L).admin(admin).build();
        when(paperRepository.findActivePapersByAdminIds(anyList(), any(), any()))
                .thenReturn(List.of(paper));

        PaperContent existingContent =
                PaperContent.builder().id(1000L).paper(paper).build();
        PaperContent newContent = PaperContent.builder().id(1001L).paper(paper).build();
        when(paperContentRepository.findByPaperIdInOrderByIdAsc(List.of(100L)))
                .thenReturn(List.of(existingContent, newContent));

        // 이미 100_1000 조합의 UserPaper 보유
        UserPaper existing = UserPaper.builder()
                .paper(paper)
                .paperContent(existingContent)
                .student(student)
                .build();
        when(userPaperRepository.findByStudentId(STUDENT_ID)).thenReturn(List.of(existing));

        // 2. When
        studentService.syncUserPapersForStudent(STUDENT_ID);

        // 3. Then (새로운 1001 콘텐츠만 저장)
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<UserPaper>> captor = ArgumentCaptor.forClass(List.class);
        verify(userPaperRepository, times(1)).saveAll(captor.capture());
        assertEquals(1, captor.getValue().size());
        assertEquals(1001L, captor.getValue().get(0).getPaperContent().getId());
    }

    @Test
    void syncUserPapersForAllStudents_whenOneStudentFails_thenContinuesWithOthers() {
        // given
        Student failing = Student.builder().id(1L).university(University.SSU).build();
        Student next = Student.builder().id(2L).university(University.SSU).build();
        when(studentRepository.findAll()).thenReturn(List.of(failing, next));
        doAnswer(inv -> {
                    inv.<Consumer<Object>>getArgument(0).accept(null);
                    return null;
                })
                .when(transactionTemplate)
                .executeWithoutResult(any());
        when(studentRepository.findById(1L)).thenThrow(new RuntimeException("boom"));
        when(studentRepository.findById(2L)).thenReturn(Optional.of(next));

        // when
        studentService.syncUserPapersForAllStudents();

        // then
        verify(transactionTemplate, times(2)).executeWithoutResult(any());
        verify(adminRepository).findMatchingAdmins(next.getUniversity(), next.getDepartment(), next.getMajor());
    }
}
