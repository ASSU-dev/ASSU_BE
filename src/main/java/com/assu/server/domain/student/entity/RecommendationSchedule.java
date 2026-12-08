package com.assu.server.domain.student.entity;

import com.assu.server.domain.common.entity.BaseEntity;
import com.assu.server.domain.store.entity.enums.StoreCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.SplittableRandom;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "recommendation_schedule")
public class RecommendationSchedule extends BaseEntity {

    public static final String STORE_NAME_PLACEHOLDER = "{storeName}";
    public static final int NOTIFICATION_TITLE_MAX_LENGTH = 255;

    // 광고성 정보는 21시~익일 8시 전송이 제한되므로 9~20시 정각에만 보낸다
    public static final int FIRST_SEND_HOUR = 9;
    public static final int LAST_SEND_HOUR = 20;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    // null이면 날마다 9~20시 정각 중 임의 시각에 보낸다
    private Integer sendHour;

    @Column(nullable = false, length = 100)
    private String notificationTitle;

    @Column(nullable = false, length = 500)
    private String notificationBody;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private StoreCategory storeCategory;

    @Column(nullable = false)
    private Boolean isEnabled;

    private LocalDateTime lastSentAt;

    private Integer lastSentCount;

    public RecommendationSchedule(
            String name,
            LocalDate startDate,
            LocalDate endDate,
            Integer sendHour,
            String notificationTitle,
            String notificationBody,
            StoreCategory storeCategory,
            boolean isEnabled) {
        update(name, startDate, endDate, sendHour, notificationTitle, notificationBody, storeCategory, isEnabled);
    }

    public void update(
            String name,
            LocalDate startDate,
            LocalDate endDate,
            Integer sendHour,
            String notificationTitle,
            String notificationBody,
            StoreCategory storeCategory,
            boolean isEnabled) {
        this.name = name;
        this.startDate = startDate;
        this.endDate = endDate;
        this.sendHour = sendHour;
        this.notificationTitle = notificationTitle;
        this.notificationBody = notificationBody;
        this.storeCategory = storeCategory;
        this.isEnabled = isEnabled;
    }

    // 임의 시각은 파드가 여러 개여도 같은 날 같은 값이 나오도록 일정 ID와 날짜를 시드로 쓴다
    public int sendHourOn(LocalDate date) {
        if (sendHour != null) {
            return sendHour;
        }
        return FIRST_SEND_HOUR
                + new SplittableRandom(id * 31 + date.toEpochDay()).nextInt(LAST_SEND_HOUR - FIRST_SEND_HOUR + 1);
    }

    public String titleFor(String storeName) {
        String title = notificationTitle.replace(STORE_NAME_PLACEHOLDER, storeName);
        if (title.length() <= NOTIFICATION_TITLE_MAX_LENGTH) {
            return title;
        }
        // 이모지 같은 서로게이트 쌍 중간에서 자르면 깨진 문자가 남으므로 한 칸 앞에서 자른다
        int end = NOTIFICATION_TITLE_MAX_LENGTH;
        if (Character.isHighSurrogate(title.charAt(end - 1))) {
            end--;
        }
        return title.substring(0, end);
    }

    public String bodyFor(String storeName) {
        return notificationBody.replace(STORE_NAME_PLACEHOLDER, storeName);
    }
}
