package com.weeth.domain.minigame.domain.vo

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class WaxGroupTest :
    StringSpec({
        "그룹 이름은 2~20자의 한글·영문·숫자와 단어 사이 띄어쓰기를 받는다" {
            listOf("컴공", "컴공 24학번", "Weeth team 1", "가".repeat(20)).forEach {
                shouldNotThrowAny { WaxGroupName(it) }
            }
        }

        "규칙을 벗어난 그룹 이름은 거절한다" {
            listOf("", "가", "가".repeat(21), " 컴공", "컴공 ", "컴공  과", "컴공!", "ㅋㅋㅋ", "<b>컴공</b>").forEach {
                shouldThrow<IllegalArgumentException> { WaxGroupName(it) }
            }
        }

        "무작위 그룹 id는 형식에 맞고, 로그용 값은 전체 id를 드러내지 않는다" {
            val id = WaxGroupId.random()
            WaxGroupId.parseOrNull(id.value) shouldBe id
            id.logKey shouldNotBe id.value
        }

        "형식이 틀린 그룹 id는 null이다" {
            listOf(null, "", "short", "ABCDEFGHIJKL", "a1b2c3d4e5f6:x", "a1b2c3d4e5f67").forEach {
                WaxGroupId.parseOrNull(it) shouldBe null
            }
        }
    })
