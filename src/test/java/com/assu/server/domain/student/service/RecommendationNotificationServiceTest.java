package com.assu.server.domain.student.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.common.entity.enums.Department;
import com.assu.server.domain.common.entity.enums.University;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.notification.entity.Notification;
import com.assu.server.domain.notification.entity.NotificationSetting;
import com.assu.server.domain.notification.entity.enums.NotificationType;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partnership.entity.Paper;
import com.assu.server.domain.partnership.entity.PaperContent;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.entity.enums.StoreCategory;
import com.assu.server.domain.student.entity.RecommendationSchedule;
import com.assu.server.domain.student.entity.Student;
import com.assu.server.domain.student.entity.UserPaper;
import com.assu.server.support.CommonMockConfig;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

// 주간 상한을 발송 기회 수(일정 2개 × 7일) 이상으로 두어 추첨에서 항상 뽑히게 한다. 추첨 자체는 isPicked 테스트로 따로 본다
@SpringBootTest(properties = "assu.recommendation.weekly-limit=14")
@ActiveProfiles("test")
@Transactional
@Import(CommonMockConfig.class)
class RecommendationNotificationServiceTest {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired
    private RecommendationNotificationService recommendationNotificationService;

    @Autowired
    private EntityManager em;

    private Admin admin;
    private Store restaurant;
    private Store cafe;

    @BeforeEach
    void setUp() {
        admin = Admin.builder()
                .member(persistMember(UserRole.ADMIN, true))
                .name("학생회")
                .university(University.SSU)
                .isPhoneVerified(true)
                .officeAddress("서울특별시 동작구 상도로 369")
                .build();
        em.persist(admin);
        restaurant = persistStore("숭실식당", StoreCategory.RESTAURANT);
        cafe = persistStore("숭실카페", StoreCategory.CAFE);
    }

    @Test
    void sendDueRecommendations_sendsOnlyToConsentedStudentsWithMatchingPartnership() {
        // given
        Member target = persistStudentWith(true, restaurant, cafe);
        persistStudentWith(false, restaurant);
        persistStudentWith(true, cafe);
        Member turnedOff = persistStudentWith(true, restaurant);
        em.persist(NotificationSetting.builder()
                .member(turnedOff)
                .type(NotificationType.RECOMMENDATION)
                .enabled(false)
                .build());
        RecommendationSchedule lunch = persistSchedule("점심", 11, StoreCategory.RESTAURANT, true);
        em.flush();

        // when
        int sentCount = recommendationNotificationService.sendDueRecommendations(TODAY.atTime(11, 0));

        // then
        assertThat(sentCount).isEqualTo(1);
        List<Notification> notifications = recommendations();
        assertThat(notifications).hasSize(1);
        Notification notification = notifications.get(0);
        assertThat(notification.getReceiver().getId()).isEqualTo(target.getId());
        assertThat(notification.getRefId()).isEqualTo(restaurant.getId());
        assertThat(notification.getTitle()).isEqualTo("점심엔 숭실식당");
        assertThat(notification.getMessagePreview()).isEqualTo("숭실식당에서 혜택 받기");
        assertThat(notification.getDeeplink()).isEqualTo("/stores/" + restaurant.getId());
        em.flush();
        em.clear();
        RecommendationSchedule saved = em.find(RecommendationSchedule.class, lunch.getId());
        assertThat(saved.getLastSentCount()).isEqualTo(1);
        assertThat(saved.getLastSentAt()).isEqualTo(TODAY.atTime(11, 0));
    }

    @Test
    void sendDueRecommendations_skipsOtherHourDisabledAndOutOfPeriodSchedules() {
        // given
        persistStudentWith(true, restaurant);
        persistSchedule("저녁", 17, StoreCategory.RESTAURANT, true);
        persistSchedule("꺼진 일정", 11, StoreCategory.RESTAURANT, false);
        em.persist(new RecommendationSchedule(
                "지난 일정", TODAY.minusDays(10), TODAY.minusDays(1), 11, "제목", "본문", StoreCategory.RESTAURANT, true));
        em.flush();

        // when
        int sentCount = recommendationNotificationService.sendDueRecommendations(TODAY.atTime(11, 0));

        // then
        assertThat(sentCount).isZero();
        assertThat(recommendations()).isEmpty();
    }

    @Test
    void sendDueRecommendations_whenAlreadySentToday_skipsStudentForLaterSchedule() {
        // given
        Member target = persistStudentWith(true, restaurant);
        persistSchedule("점심", 11, StoreCategory.RESTAURANT, true);
        RecommendationSchedule dinner = persistSchedule("저녁", 17, StoreCategory.RESTAURANT, true);
        em.flush();

        // when
        int sentAtLunch = recommendationNotificationService.sendDueRecommendations(TODAY.atTime(11, 0));
        em.flush();
        int sentAtDinner = recommendationNotificationService.sendDueRecommendations(TODAY.atTime(17, 0));

        // then
        assertThat(sentAtLunch).isEqualTo(1);
        assertThat(sentAtDinner).isZero();
        assertThat(recommendations()).hasSize(1);
        assertThat(recommendations().get(0).getReceiver().getId()).isEqualTo(target.getId());
        em.clear();
        assertThat(em.find(RecommendationSchedule.class, dinner.getId()).getLastSentCount())
                .isZero();
    }

    @Test
    void sendDueRecommendations_skipsSuspendedStore() {
        // given
        Store suspended = persistStore("승인대기식당", StoreCategory.RESTAURANT, ActivationStatus.SUSPEND);
        persistStudentWith(true, suspended);
        persistSchedule("점심", 11, StoreCategory.RESTAURANT, true);
        em.flush();

        // when
        int sentCount = recommendationNotificationService.sendDueRecommendations(TODAY.atTime(11, 0));

        // then
        assertThat(sentCount).isZero();
        assertThat(recommendations()).isEmpty();
    }

    @Test
    void titleFor_whenReplacedTitleExceedsColumnLength_truncatesTo255() {
        RecommendationSchedule schedule =
                new RecommendationSchedule("긴 제목", TODAY, TODAY, 11, "{storeName}".repeat(9) + "!", "본문", null, true);

        String title = schedule.titleFor("가".repeat(30));

        assertThat(title).hasSize(RecommendationSchedule.NOTIFICATION_TITLE_MAX_LENGTH);
        assertThat(schedule.titleFor("숭실식당")).isEqualTo("숭실식당".repeat(9) + "!");
    }

    @Test
    void titleFor_whenTruncationBoundarySplitsEmoji_dropsHalfSurrogate() {
        RecommendationSchedule schedule =
                new RecommendationSchedule("이모지 제목", TODAY, TODAY, 11, "{storeName}", "본문", null, true);

        String title = schedule.titleFor("가".repeat(254) + "😀" + "가");

        assertThat(title).isEqualTo("가".repeat(254));
        assertThat(Character.isHighSurrogate(title.charAt(title.length() - 1))).isFalse();
    }

    @Test
    void sendDueRecommendations_whenWeeklyLimitReached_skipsStudent() {
        // given
        Member target = persistStudentWith(true, restaurant);
        for (int i = 0; i < 14; i++) {
            em.persist(Notification.builder()
                    .receiver(target)
                    .type(NotificationType.RECOMMENDATION)
                    .title("지난 추천")
                    .messagePreview("지난 추천")
                    .deeplink("/recommendation/1")
                    .build());
        }
        persistSchedule("점심", 11, StoreCategory.RESTAURANT, true);
        em.flush();

        // when
        int sentCount = recommendationNotificationService.sendDueRecommendations(
                TODAY.plusDays(1).atTime(11, 0));

        // then
        assertThat(sentCount).isZero();
    }

    @Test
    void isPicked_picksAboutWeeklyLimitSlotsPerStudentEachWeek() {
        // given
        int students = 2000;
        int slotsPerWeek = 14;
        long pickedSlots = 0;

        // when
        for (long memberId = 1; memberId <= students; memberId++) {
            for (int day = 0; day < 7; day++) {
                for (long scheduleId = 1; scheduleId <= 2; scheduleId++) {
                    if (RecommendationNotificationService.isPicked(
                            memberId, scheduleId, TODAY.plusDays(day), slotsPerWeek, 2)) {
                        pickedSlots++;
                    }
                }
            }
        }

        // then
        assertThat((double) pickedSlots / students).isBetween(1.8, 2.2);
    }

    @Test
    void sendDueRecommendations_skipsStudentsNotRecentlyActive() {
        // given
        Member inactive = persistStudentWith(true, restaurant);
        inactive.recordActivity(TODAY.atTime(11, 0).minusDays(15));
        Member neverActive = persistStudentWith(true, restaurant);
        neverActive.recordActivity(null);
        persistSchedule("점심", 11, StoreCategory.RESTAURANT, true);
        em.flush();

        // when
        int sentCount = recommendationNotificationService.sendDueRecommendations(TODAY.atTime(11, 0));

        // then
        assertThat(sentCount).isZero();
        assertThat(recommendations()).isEmpty();
    }

    @Test
    void sendDueRecommendations_randomHourSchedule_sendsOnlyAtItsHourOfTheDay() {
        // given
        persistStudentWith(true, cafe);
        RecommendationSchedule exam = persistSchedule("기말고사", null, StoreCategory.CAFE, true);
        em.flush();
        int hour = exam.sendHourOn(TODAY);
        int otherHour = hour == 9 ? 10 : hour - 1;

        // when
        int sentAtOtherHour = recommendationNotificationService.sendDueRecommendations(TODAY.atTime(otherHour, 0));
        int sentAtItsHour = recommendationNotificationService.sendDueRecommendations(TODAY.atTime(hour, 0));

        // then
        assertThat(sentAtOtherHour).isZero();
        assertThat(sentAtItsHour).isEqualTo(1);
        assertThat(recommendations().get(0).getRefId()).isEqualTo(cafe.getId());
    }

    @Test
    void sendHourOn_randomHour_isDeterministicAndWithinAllowedHours() {
        RecommendationSchedule exam = persistSchedule("기말고사", null, null, true);
        em.flush();
        for (int day = 0; day < 60; day++) {
            LocalDate date = TODAY.plusDays(day);
            int hour = exam.sendHourOn(date);

            assertThat(hour).isBetween(9, 20);
            assertThat(exam.sendHourOn(date)).isEqualTo(hour);
        }
    }

    private RecommendationSchedule persistSchedule(
            String name, Integer sendHour, StoreCategory category, boolean isEnabled) {
        RecommendationSchedule schedule = new RecommendationSchedule(
                name,
                TODAY.minusDays(1),
                TODAY.plusDays(1),
                sendHour,
                name + "엔 {storeName}",
                "{storeName}에서 혜택 받기",
                category,
                isEnabled);
        em.persist(schedule);
        return schedule;
    }

    private List<Notification> recommendations() {
        return em.createQuery("SELECT n FROM Notification n WHERE n.type = :type", Notification.class)
                .setParameter("type", NotificationType.RECOMMENDATION)
                .getResultList();
    }

    private Member persistStudentWith(boolean marketingAgreed, Store... stores) {
        Member member = persistMember(UserRole.STUDENT, marketingAgreed);
        Student student = Student.builder()
                .member(member)
                .name("학생")
                .university(University.SSU)
                .department(Department.HUMANITIES)
                .build();
        em.persist(student);
        for (Store store : stores) {
            Paper paper = Paper.builder()
                    .admin(admin)
                    .partner(store.getPartner())
                    .store(store)
                    .isActivated(ActivationStatus.ACTIVE)
                    .build();
            em.persist(paper);
            PaperContent content =
                    PaperContent.builder().paper(paper).benefit("혜택").build();
            em.persist(content);
            em.persist(UserPaper.builder()
                    .student(student)
                    .paper(paper)
                    .paperContent(content)
                    .build());
        }
        return member;
    }

    private Store persistStore(String name, StoreCategory category) {
        return persistStore(name, category, ActivationStatus.ACTIVE);
    }

    private Store persistStore(String name, StoreCategory category, ActivationStatus status) {
        Partner partner = Partner.builder()
                .member(persistMember(UserRole.PARTNER, true))
                .name(name)
                .isPhoneVerified(true)
                .address("서울특별시 동작구 상도로 1")
                .build();
        em.persist(partner);
        Store store = Store.builder()
                .partner(partner)
                .name(name)
                .storeCategory(category)
                .isActivate(status)
                .build();
        em.persist(store);
        return store;
    }

    private Member persistMember(UserRole role, boolean marketingAgreed) {
        Member member = Member.builder()
                .role(role)
                .isActivated(ActivationStatus.ACTIVE)
                .isLocationTermAgreed(true)
                .isMarketingTermAgreed(marketingAgreed)
                .lastActiveAt(TODAY.atTime(9, 0))
                .build();
        em.persist(member);
        return member;
    }
}
