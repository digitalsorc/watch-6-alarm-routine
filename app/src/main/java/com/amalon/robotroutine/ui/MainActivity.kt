package com.amalon.robotroutine.ui

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.ScalingLazyColumn
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import androidx.wear.compose.material.rememberScalingLazyListState
import com.amalon.robotroutine.alarm.AlarmScheduler
import com.amalon.robotroutine.data.ScheduleRepository
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var refreshKey by mutableLongStateOf(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        consumeSyncUrl(intent)
        AlarmScheduler.scheduleNext(this)
        setContent {
            MainScreen(
                refreshKey = refreshKey,
                onProfileCycle = {
                    ScheduleRepository.cycleProfile(this)
                    AlarmScheduler.scheduleNext(this)
                    refreshKey++
                },
                onSync = { onResult -> syncSchedule(onResult) },
                onTestAlarm = { AlarmScheduler.scheduleTest(this) },
                onToggleCompletion = { id ->
                    ScheduleRepository.toggleCompleted(this, id)
                    refreshKey++
                },
                onPermission = ::openPermissionSettings
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeSyncUrl(intent)
    }

    override fun onResume() {
        super.onResume()
        AlarmScheduler.scheduleNext(this)
        refreshKey++
    }

    private fun consumeSyncUrl(source: Intent?) {
        source?.getStringExtra("sync_url")
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?.let {
                ScheduleRepository.setSyncUrl(this, it)
                syncSchedule()
            }
    }

    private fun syncSchedule(onResult: (String) -> Unit = {}) {
        lifecycleScope.launch {
            runCatching { ScheduleRepository.sync(this@MainActivity) }
                .onSuccess {
                    AlarmScheduler.scheduleNext(this@MainActivity)
                    refreshKey++
                    val message = "Frissítve: ${LocalTime.now().toString().take(5)}"
                    onResult(message)
                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                }
                .onFailure {
                    refreshKey++
                    val message = "Hiba: ${it.message ?: "a szinkronizálás sikertelen"}"
                    onResult(message)
                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                }
        }
    }

    private fun openPermissionSettings(permission: String) {
        val intent = when (permission) {
            Manifest.permission.POST_NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= 33) {
                    Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
                } else return
            }
            AlarmManager::class.java.name -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Intent(
                        android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:$packageName")
                    )
                } else return
            }
            "full_screen" -> {
                if (Build.VERSION.SDK_INT >= 34) {
                    Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                        .setData(Uri.parse("package:$packageName"))
                } else return
            }
            else -> return
        }
        runCatching { startActivity(intent) }
    }
}

@Composable
private fun MainScreen(
    refreshKey: Long,
    onProfileCycle: () -> Unit,
    onSync: ((String) -> Unit) -> Unit,
    onTestAlarm: () -> Unit,
    onToggleCompletion: (String) -> Unit,
    onPermission: (String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? ComponentActivity
    val postNotificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    val listState = rememberScalingLazyListState()
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    var feedback by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            kotlinx.coroutines.delay(1000)
        }
    }
    val document = remember(refreshKey) { ScheduleRepository.load(context) }
    val profile = document.profiles.firstOrNull { it.id == document.activeProfileId }
    val todayBlocks = profile?.blocks.orEmpty().sortedBy { it.time }
    val completed = remember(refreshKey, now.toLocalDate()) {
        ScheduleRepository.completedIds(context, LocalDate.now())
    }
    val current = todayBlocks.firstOrNull { block ->
        runCatching {
            val start = now.toLocalDate().atTime(LocalTime.parse(block.time)).atZone(now.zone)
            !now.isBefore(start) && now.isBefore(start.plusMinutes(block.durationMinutes.toLong()))
        }.getOrDefault(false)
    }
    val upcoming = todayBlocks.firstOrNull { block ->
        runCatching {
            now.toLocalDate().atTime(LocalTime.parse(block.time)).atZone(now.zone).isAfter(now)
        }.getOrDefault(false)
    }
    val focusDate = if (current == null && upcoming == null) {
        now.toLocalDate().plusDays(1)
    } else {
        now.toLocalDate()
    }
    val focusBlock = current ?: upcoming ?: todayBlocks.firstOrNull()
    val countdownSeconds = focusBlock?.let { block ->
        runCatching {
            val start = focusDate.atTime(LocalTime.parse(block.time)).atZone(now.zone)
            val target = if (current != null) start.plusMinutes(block.durationMinutes.toLong()) else start
            Duration.between(now, target).seconds.coerceAtLeast(0)
        }.getOrDefault(0)
    } ?: 0
    val alarmManager = context.getSystemService(AlarmManager::class.java)
    val exactAlarmMissing = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        !alarmManager.canScheduleExactAlarms()
    val notificationsMissing = Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        android.content.pm.PackageManager.PERMISSION_GRANTED
    val fullScreenMissing = Build.VERSION.SDK_INT >= 34 &&
        !context.getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent()

    MaterialTheme {
        Scaffold(
            timeText = { TimeText() },
            vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
            positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
        ) {
            ScalingLazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item {
                    TextLine(profile?.name ?: "Robot Rutin", 15.sp, Color.White, true)
                }
                item {
                    TextLine(
                        focusBlock?.let {
                            when {
                                current != null -> "MOST: ${it.title}"
                                focusDate.isAfter(now.toLocalDate()) -> "HOLNAP: ${it.title}"
                                else -> "KÖVETKEZIK: ${it.title}"
                            }
                        }
                            ?: "Nincs mai feladat",
                        13.sp,
                        Color(0xFF10B981),
                        true
                    )
                }
                item {
                    TextLine(
                        "${countdownSeconds / 3600}:${(countdownSeconds / 60 % 60).toString().padStart(2, '0')}:${(countdownSeconds % 60).toString().padStart(2, '0')}",
                        22.sp,
                        Color.White,
                        true
                    )
                }
                if (notificationsMissing) {
                    item {
                        PermissionChip("Értesítések engedélyezése") {
                            if (activity != null && Build.VERSION.SDK_INT >= 33) {
                                postNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else onPermission(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }
                if (exactAlarmMissing) {
                    item { PermissionChip("Pontos riasztás engedélyezése") {
                        onPermission(AlarmManager::class.java.name)
                    } }
                }
                if (fullScreenMissing) {
                    item { PermissionChip("Teljes képernyős riasztás engedélyezése") {
                        onPermission("full_screen")
                    } }
                }
                todayBlocks.forEach { block ->
                    item {
                        val isDone = block.id in completed
                        Chip(
                            onClick = { onToggleCompletion(block.id) },
                            label = {
                                Text(
                                    text = "${if (isDone) "✓" else "●"} ${block.time} ${block.title}",
                                    color = if (isDone) Color(0xFF71717A) else block.category.color(),
                                    fontSize = 11.sp
                                )
                            },
                            secondaryLabel = { Text(block.instruction, fontSize = 9.sp, maxLines = 2) },
                            colors = ChipDefaults.chipColors()
                        )
                    }
                }
                item {
                    Chip(onClick = onProfileCycle, label = { Text("Profil váltás") })
                }
                item {
                    Chip(onClick = {
                        feedback = "Szinkron folyamatban…"
                        onSync { feedback = it }
                    }, label = { Text("Szinkron") })
                }
                item {
                    Chip(onClick = onTestAlarm, label = { Text("Teszt riasztás (10 mp)") })
                }
                if (feedback.isNotBlank()) {
                    item { TextLine(feedback, 10.sp, Color(0xFFA1A1AA), false) }
                }
            }
        }
    }
}

@Composable
private fun TextLine(text: String, size: androidx.compose.ui.unit.TextUnit, color: Color, bold: Boolean) {
    androidx.wear.compose.material.Text(
        text = text,
        color = color,
        fontSize = size,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
    )
}

@Composable
private fun PermissionChip(text: String, onClick: () -> Unit) {
    Chip(
        onClick = onClick,
        label = { androidx.wear.compose.material.Text(text, color = Color(0xFFF59E0B), fontSize = 10.sp) }
    )
}
