package com.amalon.robotroutine.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ScheduleDocument(
    val version: Int = 1,
    val activeProfileId: String,
    val profiles: List<RoutineProfile>
)

@Serializable
data class RoutineProfile(
    val id: String,
    val name: String,
    val blocks: List<RoutineBlock>
)

@Serializable
data class RoutineBlock(
    val id: String,
    val time: String,
    val durationMinutes: Int,
    val title: String,
    val instruction: String,
    val category: BlockCategory
)

@Serializable
enum class BlockCategory {
    @SerialName("routine")
    ROUTINE,

    @SerialName("peak")
    PEAK,

    @SerialName("dictation")
    DICTATION,

    @SerialName("low_energy")
    LOW_ENERGY
}
