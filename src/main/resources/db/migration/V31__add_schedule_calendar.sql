-- 멀티 캘린더 1단계: 캘린더 테이블과 기본 캘린더를 만들고, 일정·세션에 calendar_id를 nullable로 추가한다.
-- prod는 블루그린 배포라 이 마이그레이션이 도는 동안에도 옛 코드가 calendar_id 없이 INSERT한다.
-- 그래서 NOT NULL 전환은 다음 릴리즈의 V32에서 한다.

CREATE TABLE schedule_calendar (
    schedule_calendar_id BIGINT NOT NULL AUTO_INCREMENT,
    club_id BIGINT NOT NULL,
    name VARCHAR(20) NOT NULL,
    color VARCHAR(20) NOT NULL,
    type VARCHAR(20) NOT NULL,
    created_at DATETIME(6) NULL,
    modified_at DATETIME(6) NULL,
    PRIMARY KEY (schedule_calendar_id),
    CONSTRAINT fk_schedule_calendar_club
        FOREIGN KEY (club_id) REFERENCES club (club_id),
    CONSTRAINT uk_schedule_calendar_name UNIQUE (club_id, name),
    CONSTRAINT uk_schedule_calendar_color UNIQUE (club_id, color)
);

-- 기존 동아리마다 기본 캘린더 2개
INSERT INTO schedule_calendar (club_id, name, color, type, created_at, modified_at)
SELECT club_id, '캘린더', 'SECONDARY', 'DEFAULT', NOW(6), NOW(6)
FROM club;

INSERT INTO schedule_calendar (club_id, name, color, type, created_at, modified_at)
SELECT club_id, '세션', 'PRIMARY', 'SESSION', NOW(6), NOW(6)
FROM club;

ALTER TABLE event
    ADD COLUMN calendar_id BIGINT NULL,
    ADD CONSTRAINT fk_event_calendar
        FOREIGN KEY (calendar_id) REFERENCES schedule_calendar (schedule_calendar_id);

ALTER TABLE session
    ADD COLUMN calendar_id BIGINT NULL,
    ADD CONSTRAINT fk_session_calendar
        FOREIGN KEY (calendar_id) REFERENCES schedule_calendar (schedule_calendar_id);

-- 기존 일반 일정은 기본 캘린더, 세션은 세션 캘린더로
UPDATE event e
    JOIN schedule_calendar c ON c.club_id = e.club_id AND c.type = 'DEFAULT'
SET e.calendar_id = c.schedule_calendar_id;

UPDATE session s
    JOIN schedule_calendar c ON c.club_id = s.club_id AND c.type = 'SESSION'
SET s.calendar_id = c.schedule_calendar_id;
