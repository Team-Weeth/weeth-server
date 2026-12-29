package com.weeth.domain.minigame.presentation

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.AppenderBase
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.weeth.domain.minigame.domain.vo.WaxPlayerToken
import com.weeth.global.config.properties.WaxProperties
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.longs.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.mockk.every
import io.mockk.mockk
import net.logstash.logback.encoder.LogstashEncoder
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

class WaxPlayLogTest :
    StringSpec({
        val mapper = jacksonObjectMapper()
        val token = WaxPlayerToken("3f2b8c1e-6a4d-4e2b-9c1f-7d8e9a0b1c2d")
        val anonymousId = token.hash().take(16)
        val join = """{"type":"join","name":"왁뿌볼고수","token":"${token.value}"}"""

        val lines = CopyOnWriteArrayList<String>()
        val logger = LoggerFactory.getLogger("WAX_PLAY_LOG") as Logger
        val encoder = LogstashEncoder()
        val appender =
            object : AppenderBase<ILoggingEvent>() {
                override fun append(event: ILoggingEvent) {
                    lines.add(String(encoder.encode(event)))
                }
            }

        beforeSpec {
            val context = LoggerFactory.getILoggerFactory() as LoggerContext
            encoder.context = context
            encoder.start()
            appender.context = context
            appender.start()
            logger.addAppender(appender)
        }
        afterSpec { logger.detachAppender(appender) }
        beforeTest { lines.clear() }

        fun logs(event: String): List<JsonNode> = lines.map(mapper::readTree).filter { it["event"].asText() == event }

        fun session(id: String) =
            mockk<WebSocketSession>(relaxed = true).also { session ->
                every { session.id } returns id
                every { session.isOpen } returns true
                every { session.handshakeHeaders } returns HttpHeaders()
                every { session.remoteAddress } returns InetSocketAddress("10.1.2.3", 50000)
            }

        fun WaxWebSocketHandler.enter(
            id: String,
            payload: String,
        ) = session(id).also {
            afterConnectionEstablished(it)
            handleMessage(it, TextMessage(payload))
        }

        fun withHandler(
            properties: WaxProperties = WaxProperties(),
            block: (WaxWebSocketHandler) -> Unit,
        ) {
            val handler = WaxWebSocketHandler(mapper, properties)
            try {
                block(handler)
            } finally {
                handler.close()
            }
        }

        "같은 기기로 두 번 입장하면 같은 익명 ID로 남고, 퇴장 로그는 입장마다 한 번만 남는다" {
            withHandler { handler ->
                repeat(2) { index ->
                    val session = handler.enter("$index", join)
                    Thread.sleep(30)
                    handler.handleTransportError(session, RuntimeException("끊김"))
                    handler.afterConnectionClosed(session, CloseStatus.NORMAL)
                }
            }
            logs("wax_join").map { it["anonymousId"].asText() } shouldBe listOf(anonymousId, anonymousId)
            val leaves = logs("wax_leave")
            leaves shouldHaveSize 2
            leaves.forEach {
                it["anonymousId"].asText() shouldBe anonymousId
                it["reason"].asText() shouldBe "closed"
                it["brokenWaxes"].asInt() shouldBe 0
                it["playMs"].asLong() shouldBeGreaterThanOrEqual 30L
            }
        }

        "토큰 원문·전체 해시·IP·닉네임은 남기지 않는다" {
            withHandler { handler ->
                handler.afterConnectionClosed(handler.enter("1", join), CloseStatus.NORMAL)
            }
            lines shouldHaveSize 2
            lines.forEach { line ->
                listOf(token.value, token.hash(), "10.1.2.3", "왁뿌볼고수").forEach { line shouldNotContain it }
            }
        }

        "토큰이 없거나 형식이 틀리면 익명 ID 없이 남긴다" {
            withHandler { handler ->
                listOf("""{"type":"join"}""", """{"type":"join","token":"bad"}""").forEachIndexed { index, payload ->
                    handler.afterConnectionClosed(handler.enter("$index", payload), CloseStatus.NORMAL)
                }
            }
            lines shouldHaveSize 4
            lines.map(mapper::readTree).none { it.has("anonymousId") } shouldBe true
        }

        "입장하지 못한 연결은 남기지 않고, 이미 입장한 연결의 재입장 요청도 다시 세지 않는다" {
            withHandler { handler ->
                val rejected = handler.enter("1", """{"type":"join","name":"특수문자!"}""")
                handler.afterConnectionClosed(rejected, CloseStatus.NORMAL)
                lines shouldHaveSize 0

                val accepted = handler.enter("2", join)
                handler.handleMessage(accepted, TextMessage(join))
                logs("wax_join") shouldHaveSize 1
            }
        }

        "입력이 없어 내보내면 idle, 서버가 내려가면 restart로 남긴다" {
            withHandler(WaxProperties(idleTimeoutMs = 200)) { handler ->
                handler.enter("1", join)
                val deadline = System.currentTimeMillis() + 3000
                while (logs("wax_leave").isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(20)
            }
            logs("wax_leave").map { it["reason"].asText() } shouldBe listOf("idle")

            lines.clear()
            withHandler { it.enter("1", join) }
            logs("wax_leave").map { it["reason"].asText() } shouldBe listOf("restart")
        }

        "로그가 밀려도 게임이 기다리지 않게, 입장 응답과 재시작 안내보다 나중에 남긴다" {
            // 메시지를 보내는 순간에 이미 남아 있던 로그
            val loggedBefore = ConcurrentHashMap<String, List<String>>()

            fun snapshot(step: String) {
                loggedBefore[step] = lines.map { mapper.readTree(it)["event"].asText() }
            }
            val session = session("1")
            every { session.sendMessage(any()) } answers {
                val message = mapper.readTree(firstArg<TextMessage>().payload)
                when {
                    message["type"].asText() == "welcome" -> snapshot("welcome")
                    message.path("code").asText() == "restart" -> snapshot("restart")
                }
            }
            withHandler { handler ->
                handler.afterConnectionEstablished(session)
                handler.handleMessage(session, TextMessage(join))
            }
            loggedBefore["welcome"] shouldBe emptyList()
            loggedBefore["restart"] shouldBe listOf("wax_join")
            lines.map { mapper.readTree(it)["event"].asText() } shouldBe listOf("wax_join", "wax_leave")
        }
    })
