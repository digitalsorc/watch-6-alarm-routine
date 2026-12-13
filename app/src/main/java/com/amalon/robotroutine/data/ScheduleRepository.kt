package com.amalon.robotroutine.data

import android.content.Context
import com.amalon.robotroutine.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object ScheduleRepository {
    private const val PREFERENCES = "robot_routine"
    private const val KEY_SCHEDULE = "schedule"
    private const val KEY_ACTIVE_PROFILE = "active_profile"
    private const val KEY_SYNC_URL = "sync_url"
    private const val KEY_COMPLETED = "completed_"

    private val json = Json { ignoreUnknownKeys = true }

    fun load(context: Context): ScheduleDocument {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val saved = preferences.getString(KEY_SCHEDULE, null)
        val document = runCatching {
            if (saved == null) {
                json.decodeFromString<ScheduleDocument>(
                    context.assets.open("default_schedule.json").bufferedReader().use { it.readText() }
                )
            } else {
                json.decodeFromString<ScheduleDocument>(saved)
            }
        }.getOrElse {
            json.decodeFromString<ScheduleDocument>(
                context.assets.open("default_schedule.json").bufferedReader().use { it.readText() }
            )
        }
        val activeId = preferences.getString(KEY_ACTIVE_PROFILE, document.activeProfileId)
        return document.copy(
            activeProfileId = activeId
                ?.takeIf { id -> document.profiles.any { it.id == id } }
                ?: document.profiles.firstOrNull()?.id.orEmpty()
        )
    }

    fun save(context: Context, document: ScheduleDocument) {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        preferences.edit()
            .putString(KEY_SCHEDULE, json.encodeToString(document))
            .putString(KEY_ACTIVE_PROFILE, document.activeProfileId)
            .apply()
    }

    fun activeProfile(context: Context): RoutineProfile? {
        val document = load(context)
        return document.profiles.firstOrNull { it.id == document.activeProfileId }
    }

    fun setActiveProfile(context: Context, profileId: String): ScheduleDocument {
        val document = load(context)
        if (document.profiles.none { it.id == profileId }) return document
        return document.copy(activeProfileId = profileId).also { save(context, it) }
    }

    fun cycleProfile(context: Context): ScheduleDocument {
        val document = load(context)
        if (document.profiles.isEmpty()) return document
        val currentIndex = document.profiles.indexOfFirst { it.id == document.activeProfileId }
            .coerceAtLeast(0)
        val next = document.profiles[(currentIndex + 1) % document.profiles.size]
        return setActiveProfile(context, next.id)
    }

    fun syncUrl(context: Context): String {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getString(KEY_SYNC_URL, BuildConfig.DEFAULT_SYNC_URL)
            .orEmpty()
    }

    fun setSyncUrl(context: Context, url: String) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SYNC_URL, url)
            .apply()
    }

    fun completedIds(context: Context, date: LocalDate = LocalDate.now()): Set<String> {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getStringSet(KEY_COMPLETED + date, emptySet())
            .orEmpty()
    }

    fun markCompleted(context: Context, blockId: String, date: LocalDate = LocalDate.now()) {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val key = KEY_COMPLETED + date
        val updated = preferences.getStringSet(key, emptySet()).orEmpty().toMutableSet()
        updated.add(blockId)
        preferences.edit().putStringSet(key, updated).apply()
    }

    fun toggleCompleted(context: Context, blockId: String, date: LocalDate = LocalDate.now()) {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val key = KEY_COMPLETED + date
        val updated = preferences.getStringSet(key, emptySet()).orEmpty().toMutableSet()
        if (!updated.add(blockId)) updated.remove(blockId)
        preferences.edit().putStringSet(key, updated).apply()
    }

    suspend fun sync(context: Context): ScheduleDocument = withContext(Dispatchers.IO) {
        val syncUrl = syncUrl(context).trim()
        require(syncUrl.isNotEmpty()) { "Nincs megadva szinkronizálási URL." }
        val connection = (URL(syncUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            require(status in 200..299) { "A szerver hibát adott: HTTP $status" }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val remote = json.decodeFromString<ScheduleDocument>(body)
            require(remote.profiles.isNotEmpty()) { "A menetrend nem tartalmaz profilt." }
            require(remote.profiles.any { it.id == remote.activeProfileId }) {
                "A menetrend aktív profilja nem található."
            }
            save(context, remote)
            remote
        } finally {
            connection.disconnect()
        }
    }
}
