package com.shabydevelop.eattrack

import java.util.Calendar
import java.util.Locale
import java.text.SimpleDateFormat

object PlatformReportCalendar {
    fun snapshot(first: Long? = null): ReportPeriods {
        val now = Calendar.getInstance()
        val today = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY,0); set(Calendar.MINUTE,0); set(Calendar.SECOND,0); set(Calendar.MILLISECOND,0)
        }
        fun shifted(base: Calendar, days: Int) = (base.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, days) }
        val week = shifted(today, -6)
        val month = shifted(today, -29)
        val monthEnd = (month.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH,getActualMaximum(Calendar.DAY_OF_MONTH)) }
        val format = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        val short = SimpleDateFormat("dd/MM", Locale.getDefault())
        return ReportPeriods(now.timeInMillis,today.timeInMillis,week.timeInMillis,month.timeInMillis,
            format.format(today.time),format.format(week.time)+" – "+format.format(today.time),
            format.format(month.time)+" – "+format.format(today.time),
            buildList {
                var start = today
                val earliest = minOf(first ?: month.timeInMillis, month.timeInMillis)
                while (shifted(start,1).timeInMillis > earliest) {
                    add(ReportDay(start.timeInMillis, shifted(start,1).timeInMillis, format.format(start.time)))
                    start = shifted(start,-1)
                }
            })
    }
}
