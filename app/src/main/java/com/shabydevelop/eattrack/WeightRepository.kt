package com.shabydevelop.eattrack

import android.content.Context
import android.content.ContentValues

internal class WeightRepository(context: Context) : AutoCloseable, WeightDataSource {
    private val db = EatingDatabase(context.applicationContext)
    override fun page(days: Int, after: WeightEntry?): WeightPage {
        db.archiveExpired()
        val clauses = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (days > 0) {
            val start = PlatformDateTime.startOfDays(days)
            clauses.add("created_at >= ?")
            args.add(start.toString())
        }
        if (after != null) {
            clauses.add("(created_at < ? OR (created_at = ? AND id < ?))")
            args.addAll(listOf(after.timestamp.toString(), after.timestamp.toString(), after.id.toString()))
        }
        val rows = query(clauses.joinToString(" AND ").ifEmpty { null }, args.toTypedArray(), "created_at DESC, id DESC", "31")
        return WeightPage(rows.take(30), rows.size > 30)
    }
    override fun summary(): WeightSummary? {
        db.archiveExpired()
        val latest = query(null, null, "created_at DESC, id DESC", "1").firstOrNull() ?: return null
        val first = db.readableDatabase.rawQuery("SELECT grams FROM (SELECT id, created_at, grams FROM weight_entries UNION ALL SELECT id, created_at, grams FROM weight_entries_archive) ORDER BY created_at ASC, id ASC LIMIT 1", null).use { it.moveToFirst(); it.getInt(0) }
        return WeightSummary(latest.grams, latest.grams - first)
    }
    private fun query(selection: String?, args: Array<String>?, order: String, limit: String): List<WeightEntry> =
        db.readableDatabase.query("weight_entries", arrayOf("id","created_at","grams"), selection,args,null,null,order,limit).use { c ->
            buildList { while (c.moveToNext()) add(WeightEntry(c.getLong(0),c.getLong(1),c.getInt(2))) }
        }
    override fun add(grams: Int): Long {
        require(grams > 0)
        return db.writableDatabase.insertOrThrow("weight_entries",null,ContentValues().apply {
            put("created_at",PlatformClock.nowMillis()); put("grams",grams)
        })
    }
    override fun update(entry: WeightEntry) {
        require(entry.grams > 0 && entry.timestamp <= PlatformClock.nowMillis())
        val values = ContentValues().apply { put("grams", entry.grams); put("created_at", entry.timestamp) }
        if (db.writableDatabase.update("weight_entries", values, "id = ?", arrayOf(entry.id.toString())) != 1)
            throw android.database.SQLException("Weight entry not found")
    }
    override fun delete(id: Long) { if (db.writableDatabase.delete("weight_entries","id = ?",arrayOf(id.toString())) != 1) throw android.database.SQLException("Weight entry not found") }
    override fun close() = db.close()
}
