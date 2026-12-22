-- 멀티 캘린더 2단계: V31 배포 중 옛 코드가 만든 데이터를 메운 뒤 calendar_id를 NOT NULL로 바꾼다.
-- V31과 반드시 다른 prod 릴리즈로 배포한다. 이 마이그레이션이 도는 동안의 옛 코드(V31 버전)는 이미 캘린더를 채운다.

-- V31 배포 중 옛 코드가 만든 동아리에는 기본 캘린더가 없다
INSERT INTO schedule_calendar (club_id, name, color, type, created_at, modified_at)
SELECT c.club_id, '캘린더', 'SECONDARY', 'DEFAULT', NOW(6), NOW(6)
FROM club c
WHERE NOT EXISTS (
    SELECT 1 FROM schedule_calendar s WHERE s.club_id = c.club_id AND s.type = 'DEFAULT'
);

INSERT INTO schedule_calendar (club_id, name, color, type, created_at, modified_at)
SELECT c.club_id, '세션', 'PRIMARY', 'SESSION', NOW(6), NOW(6)
FROM club c
WHERE NOT EXISTS (
    SELECT 1 FROM schedule_calendar s WHERE s.club_id = c.club_id AND s.type = 'SESSION'
);

-- 캘린더 없이 저장된 일정·세션 채우기
UPDATE event e
    JOIN schedule_calendar c ON c.club_id = e.club_id AND c.type = 'DEFAULT'
SET e.calendar_id = c.schedule_calendar_id
WHERE e.calendar_id IS NULL;

UPDATE session s
    JOIN schedule_calendar c ON c.club_id = s.club_id AND c.type = 'SESSION'
SET s.calendar_id = c.schedule_calendar_id
WHERE s.calendar_id IS NULL;

ALTER TABLE event
    MODIFY calendar_id BIGINT NOT NULL;

ALTER TABLE session
    MODIFY calendar_id BIGINT NOT NULL;
