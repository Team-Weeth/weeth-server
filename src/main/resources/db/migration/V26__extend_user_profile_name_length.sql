-- 프로필 이름 최대 길이를 20자에서 30자로 늘린다 (디자인 기준 30자, WTH-122)

ALTER TABLE user_profile
    MODIFY COLUMN name VARCHAR(30) NOT NULL;
