package com.amalon.robotroutine.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.amalon.robotroutine.data.ScheduleRepository

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in SUPPORTED_ACTIONS) {
            ScheduleRepository.load(context)
            AlarmScheduler.scheduleNext(context)
        }
    }

    companion object {
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )
    }
}
