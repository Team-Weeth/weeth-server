-- 반복 세션 생성 시 요청의 전체 기간이 회차마다 더해져 종료가 며칠~몇 주 뒤로 저장된 회차를 보정한다.
-- RecurringSessionPolicy와 같은 규칙: 기간이 반복 주기 이상인 회차만, 시작 이후 처음 돌아오는 종료 시각에 끝나게 한다.
-- 주기보다 짧은 1박 2일 회차와 단일 세션은 건드리지 않는다.
UPDATE session s
    JOIN session_group g ON g.id = s.session_group_id
SET s.`end` = TIMESTAMPADD(
        SECOND,
        IF(MOD(TIMESTAMPDIFF(SECOND, s.`start`, s.`end`), 86400) = 0, 86400,
           MOD(TIMESTAMPDIFF(SECOND, s.`start`, s.`end`), 86400)),
        s.`start`)
WHERE s.`end` >= CASE g.recurrence_type
                     WHEN 'DAILY' THEN s.`start` + INTERVAL 1 DAY
                     WHEN 'WEEKLY' THEN s.`start` + INTERVAL 1 WEEK
                     WHEN 'MONTHLY' THEN s.`start` + INTERVAL 1 MONTH
    END;
