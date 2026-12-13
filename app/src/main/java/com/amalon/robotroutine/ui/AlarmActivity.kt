package com.amalon.robotroutine.ui

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import com.amalon.robotroutine.alarm.AlarmForegroundService
import com.amalon.robotroutine.alarm.AlarmScheduler
import com.amalon.robotroutine.data.BlockCategory
import com.amalon.robotroutine.data.RoutineBlock
import com.amalon.robotroutine.data.ScheduleRepository

class AlarmActivity : ComponentActivity() {
    private var currentBlock by mutableStateOf<RoutineBlock?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOnLockScreen()
        currentBlock = blockFromIntent(intent)
        setContent {
            AlarmScreen(
                block = currentBlock,
                onComplete = ::completeBlock,
                onSnooze = ::snoozeBlock
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        currentBlock = blockFromIntent(intent)
    }

    private fun showOnLockScreen() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun blockFromIntent(source: Intent?): RoutineBlock? {
        val id = source?.getStringExtra(AlarmScheduler.EXTRA_BLOCK_ID) ?: return null
        val stored = ScheduleRepository.activeProfile(this)?.blocks?.firstOrNull { it.id == id }
        val category = runCatching {
            BlockCategory.valueOf(source.getStringExtra(AlarmScheduler.EXTRA_CATEGORY).orEmpty())
        }.getOrDefault(stored?.category ?: BlockCategory.ROUTINE)
        return RoutineBlock(
            id = id,
            time = source.getStringExtra(AlarmScheduler.EXTRA_TIME) ?: stored?.time ?: "--:--",
            durationMinutes = stored?.durationMinutes ?: 1,
            title = source.getStringExtra(AlarmScheduler.EXTRA_TITLE) ?: stored?.title ?: "RIASZTÁS",
            instruction = source.getStringExtra(AlarmScheduler.EXTRA_INSTRUCTION)
                ?: stored?.instruction.orEmpty(),
            category = category
        )
    }

    private fun completeBlock() {
        currentBlock?.let { ScheduleRepository.markCompleted(this, it.id) }
        stopAlarmService()
        AlarmScheduler.scheduleNext(this)
        finish()
    }

    private fun snoozeBlock() {
        currentBlock?.let { AlarmScheduler.scheduleSnooze(this, it) }
        stopAlarmService()
        finish()
    }

    private fun stopAlarmService() {
        startService(Intent(this, AlarmForegroundService::class.java).apply {
            action = AlarmForegroundService.ACTION_STOP
        })
    }
}

@Composable
private fun AlarmScreen(
    block: RoutineBlock?,
    onComplete: () -> Unit,
    onSnooze: () -> Unit
) {
    val categoryColor = block?.category?.color() ?: Color(0xFFA855F7)
    MaterialTheme {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
        ) {
            TimeText()
            Text(
                text = block?.category?.hungarianName() ?: "RUTIN",
                color = categoryColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .background(categoryColor.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
            Text(
                text = block?.time ?: "--:--",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = block?.title ?: "RIASZTÁS",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = block?.instruction.orEmpty(),
                color = Color(0xFFD4D4D8),
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onComplete,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF10B981)),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text("INDÍTOM / KÉSZ", color = Color.Black, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onSnooze,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF27272A)),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text("+5 PERC", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

internal fun BlockCategory.color(): Color = when (this) {
    BlockCategory.PEAK -> Color(0xFF10B981)
    BlockCategory.DICTATION -> Color(0xFFF59E0B)
    BlockCategory.LOW_ENERGY -> Color(0xFF3B82F6)
    BlockCategory.ROUTINE -> Color(0xFFA855F7)
}

internal fun BlockCategory.hungarianName(): String = when (this) {
    BlockCategory.PEAK -> "CSÚCSFÓKUSZ"
    BlockCategory.DICTATION -> "DIKTÁLÁS"
    BlockCategory.LOW_ENERGY -> "ALACSONY ENERGIA"
    BlockCategory.ROUTINE -> "RUTIN"
}
