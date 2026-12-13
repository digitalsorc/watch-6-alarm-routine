package com.amalon.robotroutine.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.amalon.robotroutine.data.RoutineBlock
import com.amalon.robotroutine.data.ScheduleRepository
import com.amalon.robotroutine.ui.AlarmActivity
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object AlarmScheduler {
    const val ACTION_BLOCK = "com.amalon.robotroutine.ACTION_BLOCK"
    const val ACTION_SNOOZE = "com.amalon.robotroutine.ACTION_SNOOZE"
    const val ACTION_TEST = "com.amalon.robotroutine.ACTION_TEST"
    const val EXTRA_BLOCK_ID = "block_id"
    const val EXTRA_TIME = "block_time"
    const val EXTRA_TITLE = "block_title"
    const val EXTRA_INSTRUCTION = "block_instruction"
    const val EXTRA_CATEGORY = "block_category"

    fun scheduleNext(context: Context): Boolean {
        val profile = ScheduleRepository.activeProfile(context)
            ?: return cancel(context, ACTION_BLOCK)
        val next = nextBlock(profile.blocks, ZonedDateTime.now())
            ?: return cancel(context, ACTION_BLOCK)
        schedule(context, next.at.toInstant().toEpochMilli(), ACTION_BLOCK, next.block)
        return !canScheduleExact(context)
    }

    fun scheduleSnooze(context: Context, block: RoutineBlock) {
        schedule(context, System.currentTimeMillis() + 5 * 60_000L, ACTION_SNOOZE, block)
    }

    fun scheduleTest(context: Context) {
        val block = RoutineBlock(
            id = "test",
            time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),
            durationMinutes = 1,
            title = "TESZT RIASZTÁS",
            instruction = "Ellenőrizd a riasztást.",
            category = com.amalon.robotroutine.data.BlockCategory.ROUTINE
        )
        schedule(context, System.currentTimeMillis() + 10_000L, ACTION_TEST, block)
    }

    fun nextBlock(
        blocks: List<RoutineBlock>,
        now: ZonedDateTime = ZonedDateTime.now()
    ): ScheduledBlock? {
        return blocks.mapNotNull { block ->
            runCatching {
                val time = LocalTime.parse(block.time)
                val today = now.toLocalDate().atTime(time).atZone(now.zone)
                val at = if (today.isAfter(now)) today else {
                    now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
                }
                ScheduledBlock(block, at)
            }.getOrNull()
        }.minByOrNull { it.at }
    }

    private fun schedule(context: Context, triggerAtMillis: Long, action: String, block: RoutineBlock) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val requestCode = action.hashCode()
        val receiverIntent = Intent(context, AlarmReceiver::class.java)
            .setAction(action)
            .putExtra(EXTRA_BLOCK_ID, block.id)
            .putExtra(EXTRA_TIME, block.time)
            .putExtra(EXTRA_TITLE, block.title)
            .putExtra(EXTRA_INSTRUCTION, block.instruction)
            .putExtra(EXTRA_CATEGORY, block.category.name)
        val fireIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, AlarmActivity::class.java).apply {
                putExtras(receiverIntent)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (canScheduleExact(context)) {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), fireIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, fireIntent)
        }
    }

    private fun canScheduleExact(context: Context): Boolean {
        val manager = context.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
    }

    private fun cancel(context: Context, action: String): Boolean {
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            action.hashCode(),
            Intent(context, AlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return false
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent)
        pendingIntent.cancel()
        return false
    }

    data class ScheduledBlock(val block: RoutineBlock, val at: ZonedDateTime)
}
