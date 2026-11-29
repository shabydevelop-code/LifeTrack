package com.shabydevelop.eattrack

import java.util.Calendar
import java.util.Locale
import java.text.SimpleDateFormat

object PlatformReportCalendar {
    fun snapshot(first: Long? = null, days: Int? = 0, offset: Int = 0): ReportPeriods {
        val now = Calendar.getInstance()
        val today = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY,0); set(Calendar.MINUTE,0); set(Calendar.SECOND,0); set(Calendar.MILLISECOND,0)
        }
        fun shifted(base: Calendar, days: Int) = (base.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, days) }
        val trackingStart = first?.let { timestamp ->
            (today.clone() as Calendar).apply {
                timeInMillis = timestamp
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
        }
        fun boundedStart(days: Int): Calendar {
            val requested = shifted(today, -(days - 1).coerceAtLeast(0))
            return if (trackingStart != null && trackingStart.after(requested)) trackingStart else requested
        }
        val week = boundedStart(7)
        val month = boundedStart(30)
        val short = SimpleDateFormat("dd/MM/yy", Locale.getDefault())
        val format = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        return ReportPeriods(now.timeInMillis,today.timeInMillis,week.timeInMillis,month.timeInMillis,
            format.format(today.time),format.format(week.time)+" – "+format.format(today.time),
            format.format(month.time)+" – "+format.format(today.time),
            buildList {
                var start = shifted(today, -offset)
                val earliest = if (days == 1) today.timeInMillis else trackingStart?.timeInMillis
                val pageSize = (days ?: 30).coerceIn(0, 30)
                while (days != 0 && trackingStart != null && earliest != null && size < pageSize && start.timeInMillis >= earliest) {
                    add(ReportDay(start.timeInMillis, shifted(start,1).timeInMillis, short.format(start.time)))
                    start = shifted(start,-1)
                }
            })
    }
}

internal actual fun calendarInsightBuckets(start: Long, now: Long): List<InsightBucket> {
    val first = Calendar.getInstance().apply { timeInMillis = start }
    val last = Calendar.getInstance().apply { timeInMillis = now }
    val months = (last.get(Calendar.YEAR)-first.get(Calendar.YEAR))*12 + last.get(Calendar.MONTH)-first.get(Calendar.MONTH)+1
    val step = when {
        months <= 13 -> 1
        months <= 37 -> 3
        else -> 12 * ((months+143)/144)
    }
    val cursor = (first.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (step >= 3) set(Calendar.MONTH, if (step >= 12) 0 else get(Calendar.MONTH)/3*3)
    }
    val format = SimpleDateFormat("MM/yyyy", Locale.getDefault())
    return buildList {
        while (cursor.timeInMillis <= now) {
            val label = format.format(cursor.time)
            val boundary = maxOf(start, cursor.timeInMillis)
            cursor.add(Calendar.MONTH, step)
            add(InsightBucket(boundary, label + if (cursor.timeInMillis > now) " (חלקי)" else ""))
        }
    }
}
