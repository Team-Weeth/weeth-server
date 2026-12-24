package com.weeth.domain.schedule.domain.enums

/**
 * 캘린더 종류.
 * DEFAULT·SESSION은 동아리를 만들 때 자동으로 생기는 기본 캘린더이고 수정·삭제할 수 없다.
 * 목록은 이 enum의 선언 순서(DEFAULT → SESSION → CUSTOM)로 정렬한다.
 */
enum class CalendarType {
    DEFAULT,
    SESSION,
    CUSTOM,
}
