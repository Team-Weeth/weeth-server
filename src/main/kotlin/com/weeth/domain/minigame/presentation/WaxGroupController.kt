package com.weeth.domain.minigame.presentation

import com.weeth.domain.minigame.application.dto.request.CreateWaxGroupRequest
import com.weeth.domain.minigame.application.dto.response.WaxGroupRankingResponse
import com.weeth.domain.minigame.application.dto.response.WaxGroupResponse
import com.weeth.domain.minigame.application.dto.response.WaxGroupsRankingResponse
import com.weeth.domain.minigame.application.exception.MinigameErrorCode
import com.weeth.domain.minigame.application.usecase.command.CreateWaxGroupUseCase
import com.weeth.domain.minigame.application.usecase.query.GetWaxGroupRankingQueryService
import com.weeth.domain.minigame.presentation.MinigameResponseCode.WAX_GROUPS_RANKING_FIND_SUCCESS
import com.weeth.domain.minigame.presentation.MinigameResponseCode.WAX_GROUP_CREATED_SUCCESS
import com.weeth.domain.minigame.presentation.MinigameResponseCode.WAX_GROUP_RANKING_FIND_SUCCESS
import com.weeth.global.common.exception.ApiErrorCodeExample
import com.weeth.global.common.response.CommonResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.security.SecurityRequirements
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "MINIGAME", description = "미니게임 API")
@RestController
@RequestMapping("/api/v4/minigame/wax/groups")
@ApiErrorCodeExample(MinigameErrorCode::class)
class WaxGroupController(
    private val createWaxGroupUseCase: CreateWaxGroupUseCase,
    private val getWaxGroupRankingQueryService: GetWaxGroupRankingQueryService,
) {
    @PostMapping
    @Operation(summary = "왁뿌볼 자유 그룹 만들기 (로그인 불필요)")
    @SecurityRequirements
    fun create(
        @RequestBody @Valid request: CreateWaxGroupRequest,
        @Parameter(description = "기기 토큰(필수). 하루 생성 한도를 세는 데 쓰며, 없거나 형식이 틀리면 400(21602)")
        @RequestHeader(name = WaxRankingController.TOKEN_HEADER, required = false) token: String?,
    ): CommonResponse<WaxGroupResponse> =
        CommonResponse.success(WAX_GROUP_CREATED_SUCCESS, createWaxGroupUseCase.execute(request, token))

    @GetMapping("/rankings")
    @Operation(summary = "왁뿌볼 그룹 간 이번 주 누적 랭킹 조회 (로그인 불필요)")
    @SecurityRequirements
    fun getGroupsRanking(
        @Parameter(description = "내 그룹 id. 있으면 내 그룹 순위를 함께 돌려준다", example = "a1b2c3d4e5f6")
        @RequestParam(required = false) groupId: String?,
    ): CommonResponse<WaxGroupsRankingResponse> =
        CommonResponse.success(
            WAX_GROUPS_RANKING_FIND_SUCCESS,
            getWaxGroupRankingQueryService.getGroupsRanking(groupId),
        )

    // 그룹 id는 초대 권한이라, 접근 로그에 남는 경로 대신 쿼리로 받는다.
    @GetMapping("/members/rankings")
    @Operation(summary = "왁뿌볼 그룹의 이번 주 누적 랭킹 조회 (로그인 불필요)")
    @SecurityRequirements
    fun getRanking(
        @Parameter(description = "그룹 id", example = "a1b2c3d4e5f6")
        @RequestParam groupId: String,
        @Parameter(description = "게임 입장 때 보낸 기기 토큰. 있으면 내 순위를 함께 돌려준다")
        @RequestHeader(name = WaxRankingController.TOKEN_HEADER, required = false) token: String?,
    ): CommonResponse<WaxGroupRankingResponse> =
        CommonResponse.success(
            WAX_GROUP_RANKING_FIND_SUCCESS,
            getWaxGroupRankingQueryService.getRanking(groupId, token),
        )
}
