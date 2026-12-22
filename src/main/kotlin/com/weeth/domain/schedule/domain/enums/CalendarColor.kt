package com.weeth.domain.schedule.domain.enums

/**
 * 캘린더 색상 팔레트. 이름은 디자인 토큰(brand/secondary, state/caution 등)을 따르고, 실제 색상값은 FE가 가진다.
 * SECONDARY·PRIMARY는 기본 캘린더 전용이라 커스텀 캘린더는 고를 수 없다.
 */
enum class CalendarColor(
    val isCustomSelectable: Boolean,
) {
    SECONDARY(false),
    PRIMARY(false),
    CAUTION(true),
    PINK(true),
    PURPLE(true),
    GREEN(true),
    ORANGE(true),
    BROWN(true),
}
