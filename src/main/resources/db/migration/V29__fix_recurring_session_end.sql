-- 반복 세션 생성 시 요청의 전체 기간이 회차마다 더해져 종료가 며칠~몇 주 뒤로 저장된 회차를 보정한다.
-- RecurringSessionPolicy와 같은 규칙: 기간이 반복 주기(매일 1일, 매주 7일, 매월 28일) 이상인 회차만,
-- 시작 이후 처음 돌아오는 종료 시각에 끝나게 한다. 주기보다 짧은 1박 2일 회차와 단일 세션은 건드리지 않는다.
-- 회차가 여러 개인데 하나만 긴 그룹은 관리자가 그 회차만 따로 늘렸을 수 있어 제외한다.
UPDATE session s
    JOIN session_group g ON g.id = s.session_group_id
    JOIN (SELECT s2.session_group_id,
                 COUNT(*)                                                            AS total_count,
                 SUM(TIMESTAMPDIFF(SECOND, s2.`start`, s2.`end`) >=
                     CASE g2.recurrence_type
                         WHEN 'DAILY' THEN 86400
                         WHEN 'WEEKLY' THEN 7 * 86400
                         WHEN 'MONTHLY' THEN 28 * 86400 END)                         AS long_count
          FROM session s2
                   JOIN session_group g2 ON g2.id = s2.session_group_id
          GROUP BY s2.session_group_id) c ON c.session_group_id = g.id
SET s.`end` = TIMESTAMPADD(
        SECOND,
        IF(MOD(TIMESTAMPDIFF(SECOND, s.`start`, s.`end`), 86400) = 0, 86400,
           MOD(TIMESTAMPDIFF(SECOND, s.`start`, s.`end`), 86400)),
        s.`start`)
WHERE TIMESTAMPDIFF(SECOND, s.`start`, s.`end`) >=
      CASE g.recurrence_type
          WHEN 'DAILY' THEN 86400
          WHEN 'WEEKLY' THEN 7 * 86400
          WHEN 'MONTHLY' THEN 28 * 86400 END
  AND (c.long_count > 1 OR c.total_count = 1);
