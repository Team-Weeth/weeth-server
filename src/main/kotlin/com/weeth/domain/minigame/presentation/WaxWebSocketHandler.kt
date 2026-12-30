package com.weeth.domain.minigame.presentation

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.weeth.domain.minigame.domain.entity.WaxWorld
import com.weeth.domain.minigame.domain.port.WaxGroupRankingPort
import com.weeth.domain.minigame.domain.port.WaxRankingPort
import com.weeth.domain.minigame.domain.vo.WaxEmote
import com.weeth.domain.minigame.domain.vo.WaxGroupId
import com.weeth.domain.minigame.domain.vo.WaxGroupScore
import com.weeth.domain.minigame.domain.vo.WaxNickname
import com.weeth.domain.minigame.domain.vo.WaxPlayResult
import com.weeth.domain.minigame.domain.vo.WaxPlayerToken
import com.weeth.domain.minigame.domain.vo.WaxPrivatePlayer
import com.weeth.domain.minigame.domain.vo.WaxPublicState
import com.weeth.domain.minigame.domain.vo.WaxScore
import com.weeth.domain.minigame.domain.vo.WaxWeekBoundary
import com.weeth.global.config.properties.WaxProperties
import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import net.logstash.logback.argument.StructuredArguments.kv
import org.slf4j.LoggerFactory
import org.springframework.context.event.ContextClosedEvent
import org.springframework.context.event.EventListener
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator
import org.springframework.web.socket.handler.TextWebSocketHandler
import java.time.Instant
import java.util.IdentityHashMap
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** 클라이언트가 코드로 구분해 다르게 안내해야 하는 거절. */
class WaxRejection(
    val code: String,
    message: String,
) : IllegalArgumentException(message)

/** 전송 어댑터. 월드 변경은 lock 안에서, 직렬화와 느릴 수 있는 소켓 전송은 lock 밖에서 처리한다. */
class WaxWebSocketHandler(
    private val mapper: ObjectMapper,
    private val properties: WaxProperties = WaxProperties(),
    private val meterRegistry: MeterRegistry = SimpleMeterRegistry(),
    /** null이면 랭킹을 기록하지 않는다(로컬 프로토타입·테스트). */
    private val ranking: WaxRankingPort? = null,
    /** null이면 그룹 랭킹을 기록하지 않는다. */
    private val groupRanking: WaxGroupRankingPort? = null,
) : TextWebSocketHandler(),
    AutoCloseable {
    private class Connection(
        val socket: WebSocketSession,
        val ip: String,
        val joinedAt: Long,
    ) {
        var world: WaxWorld? = null

        /** 월드 안에서 쓰는 짧은 공개 id. 세션 UUID(36자)를 매 스냅샷에 싣지 않으려고 따로 둔다. */
        var playerId = ""
        var messages = 0
        var windowAt = joinedAt
        var lastSeen = joinedAt

        /** 마지막 플레이 입력 시각. heartbeat로는 갱신하지 않는다. */
        var lastActiveAt = joinedAt

        /** 입장 때 받은 기기 토큰의 해시. 없으면 이번 판은 랭킹에 기록하지 않는다. */
        var rankingKey: String? = null

        /** 이번 판을 함께 기록할 그룹. 입장할 때나 게임 도중에 한 번 정한다. 실제로 있는 그룹인지는 기록할 때 저장소가 확인한다. */
        var groupId: WaxGroupId? = null

        /** 그룹 합계에 같은 판의 기록을 두 번 더하지 않게 구분하는 값. 연결 하나가 한 판이다. */
        val playId = UUID.randomUUID().toString()

        /** 이번 판에서 랭킹에 이미 넘긴 깬 왁스 수. 이보다 늘었을 때만 다시 넘긴다. */
        var recordedWaxes = 0

        /** 이번 판에서 그룹 랭킹에 이미 넘긴 깬 왁스 수. 게임 도중 그룹을 정하면 전체 랭킹에 넘긴 수와 달라진다. */
        var recordedGroupWaxes = 0

        /** 그룹을 정하기 전에 주가 바뀌어도 지난주에 깬 왁스를 가려낼 수 있게 판 내내 확인한다. */
        val weekBoundary = WaxWeekBoundary()

        /** 이번 판에 입장한 시각. */
        var enteredAt = 0L

        /** 플레이 로그에 남기는 익명 ID. 같은 기기를 구분할 만큼만 토큰 해시 앞부분을 쓰고, 전체 해시는 남기지 않는다. */
        val anonymousId: String? get() = rankingKey?.take(ANONYMOUS_ID_LENGTH)
    }

    private enum class LeaveReason { CLOSED, IDLE, RESTART }

    private class PlayLog(
        val anonymousId: String?,
        val playMs: Long,
        val brokenWaxes: Int,
        val reason: LeaveReason,
    )

    /** 한 판이 끝났을 때 lock 밖에서 처리할 일. */
    private class Departure(
        val play: PlayLog,
        /** 아직 랭킹에 넘기지 않은 기록. 없으면 null. */
        val record: PlayRecord?,
    )

    private class PlayRecord(
        /** 전체 랭킹에 새로 넘길 기록이 없으면 null. */
        val score: WaxScore?,
        /** 그룹이 없거나 그룹에 새로 넘길 기록이 없으면 null. */
        val groupScore: WaxGroupScore?,
    )

    private val lock = Any()
    private val worlds = linkedMapOf<String, WaxWorld>()
    private val connections = linkedMapOf<String, Connection>()
    private var nextPlayerId = 0L
    private val scheduler =
        Executors.newSingleThreadScheduledExecutor { task ->
            Thread(task, "wax-tick").apply {
                isDaemon =
                    true
            }
        }

    /** 랭킹 저장(Redis)이 느려져도 tick·메시지 처리 스레드가 기다리지 않게 기록은 따로 처리한다. */
    private val recorder =
        Executors.newSingleThreadExecutor { task ->
            Thread(task, "wax-ranking").apply { isDaemon = true }
        }
    private var previousTick = System.currentTimeMillis()
    private var previousBroadcast = 0L

    init {
        registerGauges()
        scheduler.scheduleAtFixedRate({ runCatching { tick() } }, TICK_MS, TICK_MS, TimeUnit.MILLISECONDS)
    }

    /**
     * 동시 접속 현황 게이지. 스크랩할 때만 lock을 잡고 크기를 읽으므로 tick·메시지 처리 경로에는 비용이 없다.
     * 사람마다 시계열이 생기지 않도록 세션·IP·월드 id 같은 태그는 붙이지 않는다.
     */
    private fun registerGauges() {
        Gauge
            .builder("wax.connections") { synchronized(lock) { connections.size } }
            .description("열린 왁뿌볼 WebSocket 연결 수(입장 전 대기 포함)")
            .register(meterRegistry)
        Gauge
            .builder("wax.players") { synchronized(lock) { worlds.values.sumOf { it.size } } }
            .description("월드에 입장한 인원")
            .register(meterRegistry)
        Gauge
            .builder("wax.worlds") { synchronized(lock) { worlds.size } }
            .description("열린 월드 수")
            .register(meterRegistry)
    }

    private fun countRejection(rejection: WaxRejection) {
        // 닉네임 거절(invalid_name)처럼 한도와 상관없는 거절은 세지 않는다. 이 지표는 수용 한도를 정하는 데 쓴다.
        if (rejection.code !in LIMIT_REJECTION_CODES) return
        Counter
            .builder("wax.rejections")
            .description("한도 때문에 거절한 연결·입장 수")
            .tag("code", rejection.code)
            .register(meterRegistry)
            .increment()
    }

    override fun afterConnectionEstablished(session: WebSocketSession) {
        session.textMessageSizeLimit = 1024
        val ip = clientIp(session)
        val rejection =
            synchronized(lock) {
                when {
                    connections.size >= properties.maxConnections -> {
                        WaxRejection("server_full", "지금은 교실이 모두 가득 찼어요. 잠시 후 다시 와주세요.")
                    }

                    connections.values.count { it.ip == ip } >= properties.maxConnectionsPerIp -> {
                        WaxRejection("too_many_connections", "한 기기에서 너무 많이 접속했어요. 다른 창을 닫고 다시 와주세요.")
                    }

                    else -> {
                        connections[session.id] =
                            Connection(
                                ConcurrentWebSocketSessionDecorator(session, 1000, 128 * 1024),
                                ip,
                                System.currentTimeMillis(),
                            )
                        null
                    }
                }
            }
        if (rejection != null) {
            countRejection(rejection)
            runCatching { session.sendMessage(TextMessage(mapper.writeValueAsString(errorMessage(rejection)))) }
            session.close(CloseStatus.SERVICE_OVERLOAD)
            return
        }
        // 닉네임 결정 모달에 띄울 추천 이름. 그대로 입장하면 join의 name으로 돌아온다.
        send(
            session.id,
            mapper.writeValueAsString(mapOf("type" to "hello", "suggestion" to WaxNickname.random().value)),
        )
    }

    private fun clientIp(session: WebSocketSession): String {
        val forwarded =
            if (properties.trustForwardedFor) {
                session.handshakeHeaders
                    .getFirst("X-Forwarded-For")
                    ?.substringBefore(',')
                    ?.trim()
            } else {
                null
            }
        return forwarded?.takeIf { it.isNotEmpty() } ?: session.remoteAddress?.address?.hostAddress ?: "unknown"
    }

    override fun handleTextMessage(
        session: WebSocketSession,
        message: TextMessage,
    ) {
        if (message.payloadLength > 1024) {
            session.close(CloseStatus.TOO_BIG_TO_PROCESS)
            return
        }
        val now = System.currentTimeMillis()
        var joined: Connection? = null
        var grouped: Connection? = null
        try {
            val json = mapper.readTree(message.payload)
            val response =
                synchronized(lock) {
                    val connection = connections[session.id] ?: return
                    if (now - connection.windowAt >= 1000) {
                        connection.messages = 0
                        connection.windowAt = now
                    }
                    require(++connection.messages <= MAX_MESSAGES_PER_SECOND) { "입력이 너무 빨라요." }
                    connection.lastSeen = now
                    if (json.path("type").asText() != "heartbeat") connection.lastActiveAt = now
                    val previousGroup = connection.groupId
                    // 응답이 있는 명령은 입장(join)뿐이다. 로그는 lock 밖에서 남긴다.
                    process(connection, json, now).also { response ->
                        if (response != null) {
                            joined = connection
                        } else if (connection.groupId != previousGroup) {
                            grouped = connection
                        }
                    }
                }
            if (response != null) send(session.id, mapper.writeValueAsString(response))
            joined?.let(::logJoin)
            grouped?.let(::logGroup)
        } catch (error: Exception) {
            if (error is WaxRejection) countRejection(error)
            send(session.id, mapper.writeValueAsString(errorMessage(error)))
        }
    }

    private fun errorMessage(error: Exception): Map<String, String> {
        val message = error.message?.take(120) ?: "잘못된 요청이에요."
        return if (error is WaxRejection) {
            mapOf("type" to "error", "code" to error.code, "message" to message)
        } else {
            mapOf("type" to "error", "message" to message)
        }
    }

    private fun process(
        connection: Connection,
        json: JsonNode,
        now: Long,
    ): Any? {
        require(json.isObject) { "잘못된 요청이에요." }
        val type = json.path("type").asText()
        if (type == "join") {
            require(connection.world == null) { "이미 입장했어요." }
            val name = if (json.has("name")) nickname(json["name"]) else null
            val world = if (json.has("worldId")) invitedWorld(json["worldId"]) else openWorld()
            val playerId = (++nextPlayerId).toString(36)
            val welcome = world.join(playerId, name)
            connection.world = world
            connection.playerId = playerId
            connection.enteredAt = now
            // 토큰이 없거나 형식이 틀려도 게임은 할 수 있게 하고, 랭킹 기록만 건너뛴다.
            connection.rankingKey =
                WaxPlayerToken.parseOrNull(json.path("token").takeIf { it.isTextual }?.asText())?.hash()
            // 그룹도 마찬가지로 형식이 틀리면 그룹 기록만 건너뛴다.
            connection.groupId = WaxGroupId.parseOrNull(json.path("groupId").takeIf { it.isTextual }?.asText())
            return welcome.copy(idleTimeoutMs = properties.idleTimeoutMs)
        }
        val world = requireNotNull(connection.world) { "먼저 입장해주세요." }
        val id = connection.playerId
        when (type) {
            "move" -> {
                require(json.path("x").isNumber && json.path("z").isNumber && json.path("yaw").isNumber) { "잘못된 좌표예요." }
                world.move(id, json["x"].asDouble(), json["z"].asDouble(), json["yaw"].asDouble())
            }

            "sit" -> {
                world.sit(id, integer(json, "room"), integer(json, "seat"))
            }

            "stand" -> {
                world.stand(id)
            }

            "press" -> {
                require(json.path("active").isBoolean) { "잘못된 입력이에요." }
                world.press(id, json["active"].asBoolean(), now)
            }

            "emote" -> {
                require(json.path("kind").isTextual) { "잘못된 입력이에요." }
                world.emote(id, WaxEmote.from(json["kind"].asText()), now)
            }

            "group" -> {
                val groupId = WaxGroupId.parseOrNull(json.path("groupId").takeIf { it.isTextual }?.asText())
                requireNotNull(groupId) { "팀을 찾지 못했어요." }
                // 한 판의 기록이 두 그룹에 들어가지 않게 처음 정한 그룹만 쓴다.
                // 이번 판에서 이미 깬 왁스는 다음 tick에 그룹에만 넘긴다.
                if (connection.groupId == null) connection.groupId = groupId
            }

            // heartbeat는 연결 유지만, active는 화면 조작(둘러보기 등 서버로 가는 명령이 없는 입력)이 있었다는 신호다.
            "heartbeat", "active" -> {
                Unit
            }

            else -> {
                throw IllegalArgumentException("알 수 없는 동작이에요.")
            }
        }
        return null
    }

    /** 클라이언트가 규칙 위반을 구분해 다시 입력받을 수 있게 전용 코드로 거절한다. */
    private fun nickname(node: JsonNode): WaxNickname {
        if (!node.isTextual) throw WaxRejection("invalid_name", "닉네임을 다시 입력해주세요.")
        return runCatching { WaxNickname(node.asText().trim()) }
            .getOrElse { throw WaxRejection("invalid_name", it.message ?: "닉네임을 다시 입력해주세요.") }
    }

    /**
     * 초대 링크의 월드. 모두 나가서 닫힌 월드면 같은 id로 다시 연다.
     * 그래야 링크를 늦게 누른 친구들도 한 교실에 모인다.
     */
    private fun invitedWorld(node: JsonNode): WaxWorld {
        require(node.isTextual && WORLD_ID.matches(node.asText())) { "잘못된 초대 링크예요." }
        val world = worlds[node.asText()] ?: newWorld(node.asText())
        if (world.isFull) throw WaxRejection("world_full", "친구가 있는 교실이 가득 찼어요.")
        return world
    }

    /** 자리가 남은 월드부터 채운다. 사람이 모여 있어야 재미있는 게임이라 새 월드는 마지막에 연다. */
    private fun openWorld() = worlds.values.firstOrNull { !it.isFull } ?: newWorld(freshWorldId())

    /** UUID 앞 8자는 드물게 겹칠 수 있다. 겹치면 기존 월드를 덮어써 그 교실 사람들이 끊기므로 비어 있는 id를 고른다. */
    private fun freshWorldId(): String {
        while (true) {
            val id = UUID.randomUUID().toString().take(8)
            if (id !in worlds) return id
        }
    }

    private fun newWorld(id: String): WaxWorld {
        if (worlds.size >= properties.maxWorlds) throw WaxRejection("server_full", "지금은 교실이 모두 가득 찼어요.")
        return WaxWorld(id, capacity = properties.maxPlayersPerWorld).also { worlds[it.id] = it }
    }

    private fun integer(
        json: JsonNode,
        key: String,
    ): Int {
        require(json.path(key).isIntegralNumber && json.path(key).canConvertToInt()) { "잘못된 입력이에요." }
        return json[key].asInt()
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        val expired = mutableListOf<WebSocketSession>()
        val idle = mutableListOf<WebSocketSession>()
        val progress = mutableListOf<PlayRecord>()
        val frame =
            synchronized(lock) {
                val delta = (now - previousTick) / 1000.0
                previousTick = now
                worlds.values.forEach { it.tick(now, delta) }
                // 게임 중 랭킹이 보이므로 깰 때마다 바로 반영한다. 동점 순서도 그 개수를 처음 달성한 시각이 된다.
                connections.values.forEach { connection -> progressOf(connection, now)?.let(progress::add) }
                connections.values.forEach { connection ->
                    if (now - connection.lastSeen > 30000 ||
                        (connection.world == null && now - connection.joinedAt > properties.joinTimeoutMs)
                    ) {
                        expired.add(connection.socket)
                    } else if (connection.world != null && now - connection.lastActiveAt > properties.idleTimeoutMs) {
                        idle.add(connection.socket)
                    }
                }
                worlds.entries.removeIf { it.value.size == 0 }
                // tick 타이머가 몇 ms 늦게 돌아도 한 번씩 건너뛰지 않도록 tick 절반만큼 여유를 둔다.
                if (now - previousBroadcast + TICK_MS / 2 < properties.broadcastIntervalMs) {
                    null
                } else {
                    previousBroadcast = now
                    val shared = worlds.values.associateWith { it.publicState(now) }
                    connections.values.mapNotNull { connection ->
                        val world = connection.world ?: return@mapNotNull null
                        Triple(connection.socket.id, shared.getValue(world), world.privateState(connection.playerId))
                    }
                }
            }
        frame?.let { broadcast(it) }
        progress.forEach(::submit)
        expired.forEach { socket ->
            disconnect(socket.id)
            runCatching { socket.close(CloseStatus.NORMAL) }
        }
        // 클라이언트는 idle 공지를 받으면 자동 재접속하지 않고 다시 입장 버튼을 보여준다.
        idle.forEach { socket ->
            runCatching { socket.sendMessage(TextMessage(IDLE_NOTICE)) }
            disconnect(socket.id, LeaveReason.IDLE)
            runCatching { socket.close(CloseStatus.NORMAL) }
        }
    }

    /** 공개 부분은 월드당 한 번만 직렬화하고 연결마다 본인 상태(`you`)만 붙인다. */
    private fun broadcast(frame: List<Triple<String, WaxPublicState, WaxPrivatePlayer>>) {
        // 같은 월드의 연결은 같은 상태 객체를 공유하므로 내용 비교 없이 객체 동일성으로 묶는다.
        val shared = IdentityHashMap<WaxPublicState, String>()
        frame.forEach { (id, state, you) ->
            val public = shared.getOrPut(state) { mapper.writeValueAsString(state).dropLast(1) }
            send(id, """$public,"type":"state","you":${mapper.writeValueAsString(you)}}""")
        }
    }

    private fun send(
        id: String,
        payload: String,
    ) {
        val socket = synchronized(lock) { connections[id]?.socket } ?: return
        try {
            if (socket.isOpen) socket.sendMessage(TextMessage(payload))
        } catch (
            _: Exception,
        ) {
            disconnect(id)
            runCatching { socket.close(CloseStatus.SERVER_ERROR) }
        }
    }

    override fun afterConnectionClosed(
        session: WebSocketSession,
        status: CloseStatus,
    ) {
        disconnect(session.id)
    }

    override fun handleTransportError(
        session: WebSocketSession,
        exception: Throwable,
    ) {
        disconnect(session.id)
        runCatching { session.close(CloseStatus.SERVER_ERROR) }
    }

    private fun disconnect(
        id: String,
        reason: LeaveReason = LeaveReason.CLOSED,
    ) {
        val departure =
            synchronized(lock) {
                val connection = connections.remove(id) ?: return
                depart(connection, Instant.now(), reason)
            }
        departure?.let {
            it.record?.let(::submit)
            logLeave(it.play)
        }
    }

    /** 월드에서 내보내고 남길 기록을 돌려준다. 입장하지 않은 연결이면 null. lock 안에서 부른다. */
    private fun depart(
        connection: Connection,
        now: Instant,
        reason: LeaveReason,
    ): Departure? {
        val result = connection.world?.leave(connection.playerId) ?: return null
        val playMs = (now.toEpochMilli() - connection.enteredAt).coerceAtLeast(0)
        return Departure(
            PlayLog(connection.anonymousId, playMs, result.brokenWaxes, reason),
            newRecord(connection, result, now),
        )
    }

    // 로그 출력이 밀려도 게임이 기다리지 않게, 플레이 로그는 입장 응답·점수 제출·재시작 안내보다 나중에 남긴다.
    // 필드 이름은 Grafana 대시보드(infra/prod/monitoring의 wax-play.json) 쿼리가 쓰므로 함께 바꿔야 한다.
    private fun logJoin(connection: Connection) {
        playLog.info(
            "왁뿌볼 입장",
            *listOfNotNull(
                kv("event", "wax_join"),
                connection.anonymousId?.let { kv("anonymousId", it) },
                connection.groupId?.let { kv("groupKey", it.logKey) },
            ).toTypedArray(),
        )
    }

    /** 게임 도중 그룹을 만든 사람도 그룹 참여 인원으로 셀 수 있게 남긴다. */
    private fun logGroup(connection: Connection) {
        playLog.info(
            "왁뿌볼 그룹 참여",
            *listOfNotNull(
                kv("event", "wax_group"),
                connection.anonymousId?.let { kv("anonymousId", it) },
                connection.groupId?.let { kv("groupKey", it.logKey) },
            ).toTypedArray(),
        )
    }

    private fun logLeave(play: PlayLog) {
        playLog.info(
            "왁뿌볼 퇴장",
            *listOfNotNull(
                kv("event", "wax_leave"),
                kv("playMs", play.playMs),
                kv("brokenWaxes", play.brokenWaxes),
                kv("reason", play.reason.name.lowercase()),
                play.anonymousId?.let { kv("anonymousId", it) },
            ).toTypedArray(),
        )
    }

    /** 게임 중 깬 왁스가 늘었으면 그 기록을 돌려준다. lock 안에서 부른다. */
    private fun progressOf(
        connection: Connection,
        nowMillis: Long,
    ): PlayRecord? {
        val result = connection.world?.playResult(connection.playerId) ?: return null
        return newRecord(connection, result, Instant.ofEpochMilli(nowMillis))
    }

    private fun newRecord(
        connection: Connection,
        result: WaxPlayResult,
        now: Instant,
    ): PlayRecord? {
        val key = connection.rankingKey ?: return null
        val brokenWaxes = result.brokenWaxes
        val brokenBeforeWeek = connection.weekBoundary.brokenBeforeWeek(connection.recordedWaxes, now)
        // 이미 넘긴 기록을 전체 랭킹에 다시 넘기면, 그사이 자정이 지났을 때 어제 깬 왁스가 오늘 기록이 된다.
        val score =
            if (brokenWaxes > connection.recordedWaxes) WaxScore(key, result.name, brokenWaxes, now) else null
        val groupScore =
            connection.groupId
                ?.takeIf { brokenWaxes > connection.recordedGroupWaxes }
                ?.let { WaxGroupScore(it, connection.playId, key, result.name, brokenWaxes, now, brokenBeforeWeek) }
        if (score == null && groupScore == null) return null
        connection.recordedWaxes = brokenWaxes
        if (groupScore != null) connection.recordedGroupWaxes = brokenWaxes
        return PlayRecord(score, groupScore)
    }

    /** 한쪽 저장이 실패해도 다른 쪽은 기록되도록 전체 랭킹과 그룹 랭킹을 따로 시도한다. */
    private fun submit(record: PlayRecord) {
        record.score?.let { score -> ranking?.let { port -> enqueue { port.record(score) } } }
        record.groupScore?.let { score -> groupRanking?.let { port -> enqueue { port.record(score) } } }
    }

    private fun enqueue(save: () -> Unit) {
        runCatching { recorder.execute { saveWithRetry(save) } }
            .onFailure { log.warn("왁뿌볼 랭킹 기록을 넘기지 못함: {}", it.message) }
    }

    /**
     * 넘긴 개수는 [newRecord]에서 이미 기록한 것으로 표시돼 다시 넘어오지 않으므로, 순간적인 Redis 오류는 여기서 몇 번 더 시도한다.
     * 전체 랭킹은 더 높은 점수만 남기고 그룹 랭킹은 같은 판에서 늘어난 만큼만 더하므로, 같은 기록을 다시 보내도 결과가 같다.
     */
    private fun saveWithRetry(save: () -> Unit) {
        repeat(RECORD_ATTEMPTS) { attempt ->
            try {
                save()
                return
            } catch (error: Exception) {
                if (attempt == RECORD_ATTEMPTS - 1) {
                    log.warn("왁뿌볼 랭킹 기록 실패: {}", error.message)
                    return
                }
            }
            try {
                Thread.sleep(RECORD_RETRY_DELAY_MS * (attempt + 1))
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                log.warn("왁뿌볼 랭킹 기록 재시도 중단")
                return
            }
        }
    }

    /**
     * 컨텍스트 종료가 시작될 때 먼저 닫는다. 빈 소멸(destroyMethod) 시점에는 웹 서버가 이미 멈춰
     * WebSocket 연결이 끊긴 뒤라 공지를 보낼 수 없다.
     */
    @EventListener(ContextClosedEvent::class)
    fun onContextClosed() = close()

    /** 배포·재시작으로 내려갈 때 클라이언트가 재접속하도록 알린 뒤 닫는다. 두 번 불려도 안전하다. */
    override fun close() {
        // 인터럽트(shutdownNow)하면 전송 중이던 브로드캐스트가 실패해 연결이 공지 전에 닫힌다.
        // 진행 중인 tick이 끝나길 기다린 뒤 보내야 동시 전송 버퍼에 걸리지 않고 공지가 바로 나간다.
        scheduler.shutdown()
        if (!scheduler.awaitTermination(SHUTDOWN_WAIT_MS, TimeUnit.MILLISECONDS)) scheduler.shutdownNow()
        val now = Instant.now()
        val (sockets, departures) =
            synchronized(lock) {
                val sockets = connections.values.map { it.socket }
                // 배포·재시작으로 끊기는 판의 기록도 남긴다.
                val departures = connections.values.mapNotNull { depart(it, now, LeaveReason.RESTART) }
                connections.clear()
                worlds.clear()
                sockets to departures
            }
        departures.forEach { it.record?.let(::submit) }
        recorder.shutdown()
        sockets.forEach { socket ->
            runCatching { socket.sendMessage(TextMessage(RESTART_NOTICE)) }
            runCatching { socket.close(CloseStatus.GOING_AWAY) }
        }
        departures.forEach { logLeave(it.play) }
        // 공지를 먼저 보낸 뒤, 남은 랭킹 기록이 Redis에 들어갈 시간을 준다.
        if (!recorder.awaitTermination(SHUTDOWN_WAIT_MS, TimeUnit.MILLISECONDS)) recorder.shutdownNow()
    }

    companion object {
        private val log = LoggerFactory.getLogger(WaxWebSocketHandler::class.java)

        /** 입장·퇴장만 남기는 로그. 일반 로그와 섞이지 않게 이름으로 구분한다. */
        private val playLog = LoggerFactory.getLogger("WAX_PLAY_LOG")
        private const val ANONYMOUS_ID_LENGTH = 16
        private const val TICK_MS = 50L
        private const val SHUTDOWN_WAIT_MS = 2000L
        private val LIMIT_REJECTION_CODES = setOf("server_full", "too_many_connections", "world_full")
        private const val RECORD_ATTEMPTS = 3
        private const val RECORD_RETRY_DELAY_MS = 100L
        private const val MAX_MESSAGES_PER_SECOND = 60
        private val WORLD_ID = Regex("[a-z0-9]{8}")
        private const val IDLE_NOTICE =
            """{"type":"notice","code":"idle","message":"오래 움직이지 않아 교실에서 나왔어요."}"""
        private const val RESTART_NOTICE = """{"type":"notice","code":"restart","message":"교실을 정비하고 있어요. 곧 다시 연결해요."}"""
    }
}
