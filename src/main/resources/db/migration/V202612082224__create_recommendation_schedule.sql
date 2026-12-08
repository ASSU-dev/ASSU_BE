CREATE TABLE IF NOT EXISTS recommendation_schedule
(
    id                 bigint auto_increment
        primary key,
    created_at         datetime(6)  null,
    updated_at         datetime(6)  null,
    name               varchar(50)  not null,
    start_date         date         not null,
    end_date           date         not null,
    send_hour          int          null,
    notification_title varchar(100) not null,
    notification_body  varchar(500) not null,
    store_category     varchar(30)  null,
    is_enabled         bit          not null,
    last_sent_at       datetime(6)  null,
    last_sent_count    int          null
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
