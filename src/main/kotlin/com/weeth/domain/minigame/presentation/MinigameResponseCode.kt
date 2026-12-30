package com.weeth.domain.minigame.presentation

import com.weeth.global.common.response.ResponseCodeInterface
import org.springframework.http.HttpStatus

enum class MinigameResponseCode(
    override val code: Int,
    override val status: HttpStatus,
    override val message: String,
) : ResponseCodeInterface {
    WAX_RANKING_FIND_SUCCESS(11600, HttpStatus.OK, "왁뿌볼 랭킹을 성공적으로 조회했습니다."),
    WAX_GROUP_CREATED_SUCCESS(11601, HttpStatus.OK, "왁뿌볼 그룹을 성공적으로 만들었습니다."),
    WAX_GROUP_RANKING_FIND_SUCCESS(11602, HttpStatus.OK, "왁뿌볼 그룹 랭킹을 성공적으로 조회했습니다."),
    WAX_GROUPS_RANKING_FIND_SUCCESS(11603, HttpStatus.OK, "왁뿌볼 그룹 간 랭킹을 성공적으로 조회했습니다."),
}
