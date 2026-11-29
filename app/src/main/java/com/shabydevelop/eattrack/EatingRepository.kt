package com.shabydevelop.eattrack

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.database.DatabaseUtils

class EatingRepository(context: Context) : EatingDataSource {
    private val db = EatingDatabase(context.applicationContext)

    override fun addEvent(type: EventType, activity: ActivityKind?, minutes: Int, milliliters: Int): Long {
        val values = ContentValues().apply {
            put("created_at", PlatformClock.nowMillis())
            put("event_type", type.name)
            if (type.isFood) put("healthy_percent", if (type == EventType.HEALTHY) 100 else 0)
            put("activity_kind", activity?.name ?: "")
            put("minutes", minutes)
            put("milliliters", milliliters)
        }
        return db.writableDatabase.insertOrThrow("unhealthy_eating_events", null, values)
    }

    override fun addFood(kind: FoodKind, percent: Int): Long {
        require(percent in 0..100)
        val values = ContentValues().apply {
            put("created_at", PlatformClock.nowMillis())
            put("event_type", if (percent == 100) "HEALTHY" else "UNHEALTHY")
            put("food_kind", kind.name)
            put("healthy_percent", percent)
        }
        return db.writableDatabase.insertOrThrow("unhealthy_eating_events", null, values)
    }

    override fun saveReasons(id: Long, reasons: Set<EatingReason>, type: EventType) {
        val values = ContentValues().apply { put("reasons", if (type.supportsReasons) reasons.sortedBy { it.ordinal }.joinToString(",") { it.name } else "") }
        if (db.writableDatabase.update("unhealthy_eating_events", values, "id = ? AND event_type = ?", arrayOf(id.toString(), type.name)) != 1)
            throw android.database.SQLException("Report not found")
    }

    override fun updateEvent(event: EatingEvent) {
        val aerobic = event.type == EventType.AEROBIC
        require(!aerobic || (event.activity != null && event.minutes > 0))
        val values = ContentValues().apply {
            put("created_at", event.timestamp)
            put("event_type", event.type.name)
            put("food_kind", if (event.type.isFood) event.foodKind?.name ?: "" else "")
            if (event.type.isFood) put("healthy_percent", event.healthyPercent ?: if (event.type == EventType.HEALTHY) 100 else 0) else putNull("healthy_percent")
            put("reasons", if (event.classifiedType.supportsReasons) event.reasons.joinToString(",") { it.name } else "")
            put("activity_kind", if (aerobic) event.activity!!.name else "")
            put("minutes", if (aerobic) event.minutes else 0)
            put("milliliters", if (event.type == EventType.WATER) event.milliliters else 0)
        }
        if (db.writableDatabase.update("unhealthy_eating_events", values, "id = ?", arrayOf(event.id.toString())) != 1)
            throw android.database.SQLException("Report not found")
    }

    override fun deleteEvent(id: Long): Boolean =
        db.writableDatabase.delete("unhealthy_eating_events", "id = ?", arrayOf(id.toString())) == 1

    override fun undoLast(): Boolean {
        return db.writableDatabase.delete("unhealthy_eating_events",
            "id = (SELECT id FROM unhealthy_eating_events ORDER BY id DESC LIMIT 1)", null) > 0
    }

    override fun reset() {
        val database = db.writableDatabase
        database.beginTransaction()
        try {
            database.delete("unhealthy_eating_events", null, null)
            database.delete("eating_events_archive", null, null)
            database.setTransactionSuccessful()
        } finally { database.endTransaction() }
    }

    override fun report(): EatingReport = reportPage(0, 0)

    override fun reportPage(days: Int?, offset: Int): EatingReport {
        db.archiveExpired()
        val first = db.readableDatabase.rawQuery("SELECT MIN(created_at) FROM unhealthy_eating_events", null).use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
        }
        val periods = PlatformReportCalendar.snapshot(first, days, offset)
        val summary = if (days == 0) buildEatingReport(
            periods, ::countRange, ::count, first, PlatformDateTime::date,
            ::activityStats, ::waterStats, ::foodStats, ::activityDurations
        ) else EatingReport()
        if (periods.days.isEmpty()) return summary
        val buckets = periods.days
        val counts = Array(buckets.size) { mutableMapOf<String, Long>() }
        val foods = Array(buckets.size) { mutableMapOf<String, FoodGroup>() }
        val activities = Array(buckets.size) { mutableMapOf<ActivityKind, Long>() }
        val water = LongArray(buckets.size)
        val waterCount = LongArray(buckets.size)
        val activityCount = LongArray(buckets.size)
        val args = buckets.flatMap { listOf(it.start.toString(), it.end.toString()) }.toTypedArray()
        val ranges = buckets.indices.joinToString(" UNION ALL ") { "SELECT $it AS bucket, CAST(? AS INTEGER) AS start, CAST(? AS INTEGER) AS end" }
        val sql = "WITH ranges AS ($ranges) SELECT bucket, event_type, food_kind, activity_kind, COUNT(*), SUM(minutes), SUM(milliliters), SUM(COALESCE(healthy_percent, CASE event_type WHEN 'HEALTHY' THEN 100 ELSE 0 END)), SUM(CASE WHEN COALESCE(healthy_percent, CASE event_type WHEN 'HEALTHY' THEN 100 ELSE 0 END) >= 50 THEN 1 ELSE 0 END) FROM ranges JOIN unhealthy_eating_events ON created_at >= start AND created_at < end GROUP BY bucket, event_type, food_kind, activity_kind"
        db.readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                val i = c.getInt(0)
                val type = c.getString(1)
                val count = c.getLong(4)
                counts[i][type] = (counts[i][type] ?: 0L) + count
                when (type) {
                    "HEALTHY", "UNHEALTHY" -> {
                        val kind = c.getString(2)
                        val old = foods[i][kind] ?: FoodGroup()
                        foods[i][kind] = FoodGroup(old.count + count, old.percentSum + c.getLong(7), old.healthyCount + c.getLong(8))
                    }
                    "WATER" -> { water[i] += c.getLong(6); waterCount[i] += count }
                    "AEROBIC" -> {
                        val kind = ActivityKind.entries.firstOrNull { it.name == c.getString(3) } ?: ActivityKind.OTHER
                        activities[i][kind] = (activities[i][kind] ?: 0L) + c.getLong(5)
                        activityCount[i] += count
                    }
                }
            }
        }
        return summary.copy(
            days = buckets.mapIndexed { i, d -> DayCount(d.label, counts[i]["UNHEALTHY"] ?: 0L, counts[i]["HEALTHY"] ?: 0L, counts[i]["AVOIDED"] ?: 0L, FoodStats(foods[i]["MEAL"] ?: FoodGroup(), foods[i]["SNACK"] ?: FoodGroup(), foods[i][""] ?: FoodGroup())) },
            water = summary.water.copy(days = buckets.mapIndexed { i, d -> WaterDay(d.label, WaterStats(waterCount[i], water[i])) }),
            activity = summary.activity.copy(days = buckets.mapIndexed { i, d -> ActivityDay(d.label, ActivityStats(activityCount[i], activities[i].values.sum()), ActivityKind.entries.mapNotNull { kind -> activities[i][kind]?.let { ActivityDuration(kind, it) } }) })
        )
    }

    private fun foodStats(start: Long, end: Long): FoodStats {
        val groups = mutableMapOf<String, FoodGroup>()
        db.readableDatabase.rawQuery("SELECT food_kind, COUNT(*), SUM(COALESCE(healthy_percent, CASE event_type WHEN 'HEALTHY' THEN 100 ELSE 0 END)), SUM(CASE WHEN COALESCE(healthy_percent, CASE event_type WHEN 'HEALTHY' THEN 100 ELSE 0 END) >= 50 THEN 1 ELSE 0 END) FROM unhealthy_eating_events WHERE event_type IN ('HEALTHY','UNHEALTHY') AND created_at >= ? AND created_at < ? GROUP BY food_kind", arrayOf(start.toString(), end.toString())).use {
            while (it.moveToNext()) groups[it.getString(0)] = FoodGroup(it.getLong(1), it.getLong(2), it.getLong(3))
        }
        return FoodStats(groups["MEAL"] ?: FoodGroup(), groups["SNACK"] ?: FoodGroup(), groups[""] ?: FoodGroup())
    }

    private fun waterStats(start: Long, end: Long = PlatformClock.nowMillis() + 1): WaterStats =
        db.readableDatabase.rawQuery("SELECT COUNT(*), COALESCE(SUM(milliliters),0) FROM unhealthy_eating_events WHERE event_type = 'WATER' AND created_at >= ? AND created_at < ?", arrayOf(start.toString(), end.toString())).use { it.moveToFirst(); WaterStats(it.getLong(0), it.getLong(1)) }

    private fun activityStats(start: Long, end: Long = PlatformClock.nowMillis() + 1): ActivityStats =
        db.readableDatabase.rawQuery("SELECT COUNT(*), COALESCE(SUM(minutes),0) FROM unhealthy_eating_events WHERE event_type = 'AEROBIC' AND created_at >= ? AND created_at < ?", arrayOf(start.toString(), end.toString())).use { it.moveToFirst(); ActivityStats(it.getLong(0), it.getLong(1)) }

    private fun activityDurations(start: Long, end: Long): List<ActivityDuration> {
        val totals = mutableMapOf<ActivityKind, Long>()
        db.readableDatabase.rawQuery("SELECT activity_kind, SUM(minutes) FROM unhealthy_eating_events WHERE event_type = 'AEROBIC' AND created_at >= ? AND created_at < ? GROUP BY activity_kind", arrayOf(start.toString(), end.toString())).use { cursor ->
            while (cursor.moveToNext()) {
                val kind = ActivityKind.entries.firstOrNull { it.name == cursor.getString(0) } ?: ActivityKind.OTHER
                totals[kind] = (totals[kind] ?: 0L) + cursor.getLong(1)
            }
        }
        return ActivityKind.entries.mapNotNull { kind -> totals[kind]?.let { ActivityDuration(kind, it) } }
    }

    override fun historyPage(days: Int?, type: EventType?, before: EatingEvent?): HistoryPage =
        queryHistory(days, type, before, false, null)

    override fun foodHistoryPage(days: Int?, kind: FoodKind?, before: EatingEvent?): HistoryPage =
        queryHistory(days, null, before, true, kind)

    private fun queryHistory(days: Int?, type: EventType?, before: EatingEvent?, foodOnly: Boolean, kind: FoodKind?): HistoryPage {
        db.archiveExpired()
        val clauses = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (days != null) {
            val start = PlatformDateTime.startOfDays(days)
            clauses.add("created_at >= ?"); args.add(start.toString())
        }
        if (type != null) { clauses.add("event_type = ?"); args.add(type.name) }
        if (foodOnly) {
            clauses.add("event_type IN ('HEALTHY','UNHEALTHY') AND food_kind = ?")
            args.add(kind?.name ?: "")
        }
        val localDay = "date(created_at / 1000.0, 'unixepoch', 'localtime')"
        if (before != null) {
            val cursorDay = "date(CAST(? AS REAL) / 1000.0, 'unixepoch', 'localtime')"
            clauses.add("($localDay < $cursorDay OR ($localDay = $cursorDay AND (created_at > ? OR (created_at = ? AND id > ?))))")
            repeat(4) { args.add(before.timestamp.toString()) }
            args.add(before.id.toString())
        }
        val rows = mutableListOf<EatingEvent>()
        db.readableDatabase.query("unhealthy_eating_events", arrayOf("id", "created_at", "event_type", "reasons", "activity_kind", "minutes", "milliliters", "food_kind", "healthy_percent"),
            clauses.takeIf { it.isNotEmpty() }?.joinToString(" AND "), args.toTypedArray(), null, null,
            "$localDay DESC, created_at ASC, id ASC", "31").use {
            while (it.moveToNext()) rows.add(EatingEvent(it.getLong(0), it.getLong(1), EventType.valueOf(it.getString(2)), it.getString(3).split(',').mapNotNull { code -> EatingReason.entries.firstOrNull { reason -> reason.name == code } }, ActivityKind.entries.firstOrNull { kind -> kind.name == it.getString(4) }, it.getInt(5), it.getInt(6), FoodKind.entries.firstOrNull { kind -> kind.name == it.getString(7) }, if (it.isNull(8)) null else it.getInt(8)))
        }
        return HistoryPage(rows.take(30), rows.size > 30)
    }

    private fun countRange(start: Long, end: Long, type: EventType): Long =
        DatabaseUtils.queryNumEntries(db.readableDatabase, "unhealthy_eating_events", "created_at >= ? AND created_at < ? AND event_type = ?", arrayOf(start.toString(), end.toString(), type.name))

    override fun count(type: EventType): Long = DatabaseUtils.queryNumEntries(db.readableDatabase, "unhealthy_eating_events", "event_type = ?", arrayOf(type.name))
}

internal class EatingDatabase(context: Context) : SQLiteOpenHelper(context, "eattrack.db", null, 11) {
    override fun onCreate(db: SQLiteDatabase) {
        createEvents(db)
        addFoodColumns(db)
        createIndex(db)
        createWeights(db)
        createWeightIndex(db)
        createArchives(db)
    }

    private fun createEvents(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE unhealthy_eating_events (id INTEGER PRIMARY KEY AUTOINCREMENT, created_at INTEGER NOT NULL, event_type TEXT NOT NULL CHECK (event_type IN ('UNHEALTHY','HEALTHY','AVOIDED','AEROBIC','WATER')), reasons TEXT NOT NULL DEFAULT '', activity_kind TEXT NOT NULL DEFAULT '', minutes INTEGER NOT NULL DEFAULT 0, milliliters INTEGER NOT NULL DEFAULT 0, CHECK ((event_type = 'WATER' AND milliliters > 0) OR (event_type != 'WATER' AND milliliters = 0)), CHECK ((event_type = 'AEROBIC' AND minutes > 0 AND activity_kind != '') OR (event_type != 'AEROBIC' AND minutes = 0 AND activity_kind = '')))")
    }

    private fun addFoodColumns(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE unhealthy_eating_events ADD COLUMN food_kind TEXT NOT NULL DEFAULT '' CHECK (food_kind IN ('','MEAL','SNACK'))")
        db.execSQL("ALTER TABLE unhealthy_eating_events ADD COLUMN healthy_percent INTEGER CHECK (healthy_percent BETWEEN 0 AND 100)")
        db.execSQL("UPDATE unhealthy_eating_events SET healthy_percent = CASE event_type WHEN 'HEALTHY' THEN 100 WHEN 'UNHEALTHY' THEN 0 ELSE NULL END")
    }

    private fun createIndex(db: SQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_eating_time ON unhealthy_eating_events(created_at DESC, id DESC)")
    }

    private fun createWeights(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS weight_entries (id INTEGER PRIMARY KEY AUTOINCREMENT, created_at INTEGER NOT NULL, grams INTEGER NOT NULL CHECK (grams > 0))")
    }

    private fun createWeightIndex(db: SQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_weight_time ON weight_entries(created_at DESC, id DESC)")
    }

    private fun createArchives(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS eating_events_archive (id INTEGER PRIMARY KEY, created_at INTEGER NOT NULL, event_type TEXT NOT NULL, reasons TEXT NOT NULL, activity_kind TEXT NOT NULL, minutes INTEGER NOT NULL, milliliters INTEGER NOT NULL, food_kind TEXT NOT NULL, healthy_percent INTEGER)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_eating_archive_time ON eating_events_archive(created_at, id)")
        db.execSQL("CREATE TABLE IF NOT EXISTS weight_entries_archive (id INTEGER PRIMARY KEY, created_at INTEGER NOT NULL, grams INTEGER NOT NULL CHECK (grams > 0))")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_weight_archive_time ON weight_entries_archive(created_at, id)")
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        archiveExpired(db)
    }

    internal fun archiveExpired(db: SQLiteDatabase = writableDatabase, now: Long = PlatformClock.nowMillis()) {
        if (db.isReadOnly) return
        val cutoff = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.DAY_OF_MONTH, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
            add(java.util.Calendar.MONTH, -11)
        }.timeInMillis
        db.beginTransaction()
        try {
            val columns = "id, created_at, event_type, reasons, activity_kind, minutes, milliliters, food_kind, healthy_percent"
            db.execSQL("INSERT INTO eating_events_archive ($columns) SELECT $columns FROM unhealthy_eating_events WHERE created_at < ?", arrayOf(cutoff))
            db.execSQL("DELETE FROM unhealthy_eating_events WHERE created_at < ?", arrayOf(cutoff))
            db.execSQL("INSERT INTO weight_entries_archive (id, created_at, grams) SELECT id, created_at, grams FROM weight_entries WHERE created_at < ?", arrayOf(cutoff))
            db.execSQL("DELETE FROM weight_entries WHERE created_at < ?", arrayOf(cutoff))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 8) createWeights(db)
        if (oldVersion < 9) createWeightIndex(db)
        if (oldVersion == 1) {
            db.execSQL("ALTER TABLE unhealthy_eating_events ADD COLUMN healthy INTEGER NOT NULL DEFAULT 0 CHECK (healthy IN (0,1))")
        }
        if (oldVersion < 3) createIndex(db)
        if (oldVersion < 4) db.execSQL("ALTER TABLE unhealthy_eating_events ADD COLUMN reasons TEXT NOT NULL DEFAULT ''")
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE unhealthy_eating_events ADD COLUMN event_type TEXT NOT NULL DEFAULT 'UNHEALTHY' CHECK (event_type IN ('UNHEALTHY','HEALTHY','AVOIDED'))")
            db.execSQL("UPDATE unhealthy_eating_events SET event_type = 'HEALTHY' WHERE healthy = 1")
        }
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE unhealthy_eating_events RENAME TO events_v5")
            createEvents(db)
            db.execSQL("INSERT INTO unhealthy_eating_events (id, created_at, event_type, reasons) SELECT id, created_at, event_type, reasons FROM events_v5")
            db.execSQL("DROP TABLE events_v5")
            createIndex(db)
        } else if (oldVersion < 7) {
            db.execSQL("ALTER TABLE unhealthy_eating_events RENAME TO events_v6")
            createEvents(db)
            db.execSQL("INSERT INTO unhealthy_eating_events (id, created_at, event_type, reasons, activity_kind, minutes) SELECT id, created_at, event_type, reasons, activity_kind, minutes FROM events_v6")
            db.execSQL("DROP TABLE events_v6")
            createIndex(db)
        }
        if (oldVersion < 10) addFoodColumns(db)
        if (oldVersion < 11) createArchives(db)
    }
}
