/*
 * FuadMusic Project (C) 2026
 * Based on Metrolist (C) MetrolistGroup, GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.metrolist.android.playback.MusicService
import com.metrolist.shared.settings.Settings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Fires the FuadMusic music alarm: starts [MusicService] so the persisted queue
 * starts playing, then reschedules the next occurrence.
 *
 * Weekday bit layout (matches [Settings.alarmRepeatDays]): bit 0 = Monday .. bit 6 = Sunday,
 * 0 means a one-shot alarm.
 */
class MusicAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        when (intent.action) {
            ACTION_FIRE_ALARM -> {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, MusicService::class.java).setAction(MusicService.ACTION_START_ALARM_PLAYBACK),
                )
                MusicAlarmScheduler.scheduleNext(context)
            }

            ACTION_RESCHEDULE -> MusicAlarmScheduler.scheduleNext(context)
        }
    }

    companion object {
        const val ACTION_FIRE_ALARM = "com.fuadmusic.app.action.FIRE_ALARM"
        const val ACTION_RESCHEDULE = "com.fuadmusic.app.action.RESCHEDULE_ALARM"

        internal fun firePendingIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_FIRE,
                Intent(context, MusicAlarmReceiver::class.java).setAction(ACTION_FIRE_ALARM),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        internal const val REQUEST_CODE_FIRE = 7311
    }
}

object MusicAlarmScheduler {
    fun scheduleNext(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = MusicAlarmReceiver.firePendingIntent(context)

        if (!Settings.shared.alarmEnabled) {
            alarmManager.cancel(pendingIntent)
            return
        }

        val triggerAt = nextTriggerTime(
            hour = Settings.shared.alarmHour,
            minute = Settings.shared.alarmMinute,
            repeatDays = Settings.shared.alarmRepeatDays,
        ) ?: return

        val canScheduleExact =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canScheduleExact) {
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAt, alarmOpenAppIntent(context)),
                pendingIntent,
            )
        } else {
            // Exact alarms denied: fall back to an inexact window instead of failing silently.
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, triggerAt, 10 * 60_000L, pendingIntent)
        }
    }

    /** Next fire time in epoch millis, or null when nothing matches. */
    fun nextTriggerTime(
        hour: Int,
        minute: Int,
        repeatDays: Int,
        now: LocalDateTime = LocalDateTime.now(),
    ): Long? {
        val zone = ZoneId.systemDefault()
        for (offsetDays in 0..7L) {
            val candidate = now.toLocalDate().plusDays(offsetDays).atTime(hour, minute)
            if (!candidate.isAfter(now) && offsetDays == 0L) continue
            if (offsetDays > 0L || candidate.isAfter(now)) {
                if (repeatDays == 0 || repeatDays.matches(LocalDate.from(candidate))) {
                    return candidate.atZone(zone).toInstant().toEpochMilli()
                }
            }
        }
        return null
    }

    private fun Int.matches(date: LocalDate): Boolean {
        val bit = when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> 0
            DayOfWeek.TUESDAY -> 1
            DayOfWeek.WEDNESDAY -> 2
            DayOfWeek.THURSDAY -> 3
            DayOfWeek.FRIDAY -> 4
            DayOfWeek.SATURDAY -> 5
            DayOfWeek.SUNDAY -> 6
        }
        return (this shr bit) and 1 == 1
    }

    private fun alarmOpenAppIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            MusicAlarmReceiver.REQUEST_CODE_FIRE,
            context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
