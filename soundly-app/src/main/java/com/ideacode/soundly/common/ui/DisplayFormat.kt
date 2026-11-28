package com.ideacode.soundly.common.ui

import android.content.Context
import android.icu.text.RelativeDateTimeFormatter
import android.text.format.DateFormat as AndroidDateFormat
import android.text.format.DateUtils
import com.ideacode.soundly.R
import com.ideacode.soundly_sdk.api.model.domain.AudioFormat
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object DisplayFormat {
    fun audioFormat(context: Context, format: AudioFormat): String =
        if (format == AudioFormat.UNKNOWN) context.getString(R.string.unknown) else format.name

    fun durationMillis(milliseconds: Long, alwaysShowHours: Boolean = false): String {
        val seconds = milliseconds.coerceAtLeast(0) / 1_000
        val hours = seconds / 3600
        val minutes = (seconds / 60) % 60
        return if (hours > 0 || alwaysShowHours) {
            String.format(Locale.ROOT, "%02d:%02d:%02d", hours, minutes, seconds % 60)
        } else {
            String.format(Locale.ROOT, "%02d:%02d", minutes, seconds % 60)
        }
    }

    fun time(context: Context, timestamp: Long): String =
        AndroidDateFormat.getTimeFormat(context).format(Date(timestamp))

    private fun date(context: Context, timestamp: Long): String =
        DateFormat.getDateInstance(DateFormat.MEDIUM, context.resources.configuration.locales[0])
            .format(Date(timestamp))

    fun dateTime(context: Context, timestamp: Long): String =
        context.getString(R.string.date_and_time, date(context, timestamp), time(context, timestamp))

    fun relativeDate(context: Context, timestamp: Long, now: Long = System.currentTimeMillis()): String {
        val elapsed = timestamp - now
        val distance = abs(elapsed)
        return if (distance >= DateUtils.WEEK_IN_MILLIS) {
            date(context, timestamp)
        } else {
            val (unit, interval) = when {
                distance >= DateUtils.DAY_IN_MILLIS -> RelativeDateTimeFormatter.RelativeUnit.DAYS to DateUtils.DAY_IN_MILLIS
                distance >= DateUtils.HOUR_IN_MILLIS -> RelativeDateTimeFormatter.RelativeUnit.HOURS to DateUtils.HOUR_IN_MILLIS
                else -> RelativeDateTimeFormatter.RelativeUnit.MINUTES to DateUtils.MINUTE_IN_MILLIS
            }
            val direction = if (elapsed < 0) RelativeDateTimeFormatter.Direction.LAST else RelativeDateTimeFormatter.Direction.NEXT
            val formatter = RelativeDateTimeFormatter.getInstance(context.resources.configuration.locales[0])
            if (distance < DateUtils.MINUTE_IN_MILLIS) {
                formatter.format(RelativeDateTimeFormatter.Direction.PLAIN, RelativeDateTimeFormatter.AbsoluteUnit.NOW)
            } else {
                formatter.format((distance / interval).toDouble(), direction, unit)
            }
        }
    }

    fun byteSize(context: Context, bytes: Long): String =
        byteSize(bytes, context.resources.configuration.locales[0])

    fun byteSize(bytes: Long, locale: Locale): String {
        val safeBytes = bytes.coerceAtLeast(0)
        val units = arrayOf("B", "KB", "MB", "GB", "TB", "PB", "EB")
        var value = safeBytes.toDouble()
        var unit = 0
        while (value >= 1024 && unit < units.lastIndex) {
            value /= 1024
            unit++
        }
        return if (unit == 0) "$safeBytes B" else String.format(locale, "%.1f %s", value, units[unit])
    }
}
