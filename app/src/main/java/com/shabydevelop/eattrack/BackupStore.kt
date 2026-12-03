package com.shabydevelop.eattrack

import android.content.Context
import android.content.ContentValues
import android.net.Uri
import android.database.sqlite.SQLiteDatabase
import org.json.JSONObject
import org.json.JSONArray

internal class BackupStore(private val context: Context) {
    private val tables = linkedMapOf(
        "unhealthy_eating_events" to listOf("id","created_at","event_type","reasons","activity_kind","minutes","milliliters","food_kind","healthy_percent"),
        "eating_events_archive" to listOf("id","created_at","event_type","reasons","activity_kind","minutes","milliliters","food_kind","healthy_percent"),
        "weight_entries" to listOf("id","created_at","grams"),
        "weight_entries_archive" to listOf("id","created_at","grams")
    )
    private val maxBytes = 64 * 1024 * 1024
    fun export(uri: Uri) {
        val root = JSONObject().put("format","LifeTrack").put("version",1)
        EatingDatabase(context).use { helper ->
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                for ((table, columns) in tables) {
                    val rows = JSONArray()
                    db.query(table,columns.toTypedArray(),null,null,null,null,"id").use { cursor ->
                        while (cursor.moveToNext()) {
                            val row = JSONArray()
                            for (i in columns.indices) row.put(when {
                                cursor.isNull(i) -> JSONObject.NULL
                                cursor.getType(i) == android.database.Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                                else -> cursor.getString(i)
                            })
                            rows.put(row)
                        }
                    }
                    root.put(table,rows)
                }
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
        }
        val bytes = root.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= maxBytes)
        checkNotNull(context.contentResolver.openOutputStream(uri,"wt")).use { it.write(bytes) }
    }

    fun restore(uri: Uri) {
        val bytes = checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= maxBytes)
                output.write(buffer,0,count)
            }
            output.toByteArray()
        }
        val root = JSONObject(String(bytes,Charsets.UTF_8))
        require(root.getString("format") == "LifeTrack" && root.getInt("version") == 1)
        val ids = mutableMapOf<String,MutableSet<Long>>()
        val parsed = tables.mapValues { (table, columns) ->
            val rows = root.getJSONArray(table)
            val group = if (table.startsWith("weight")) "weight" else "event"
            val seen = ids.getOrPut(group) { mutableSetOf() }
            List(rows.length()) { index ->
                val row = rows.getJSONArray(index)
                require(row.length() == columns.size)
                val values = ContentValues()
                columns.forEachIndexed { i, column ->
                    val value = row.get(i)
                    when (column) {
                        "event_type","reasons","activity_kind","food_kind" -> {
                            require(value is String)
                            values.put(column,value)
                        }
                        else -> {
                            if (column == "healthy_percent" && value == JSONObject.NULL) values.putNull(column)
                            else {
                                require(value is Int || value is Long)
                                val number = (value as Number).toLong()
                                require(number >= 0)
                                if (column == "id") require(number > 0 && seen.add(number))
                                if (column == "grams") require(number in 1..Int.MAX_VALUE.toLong())
                                if (column == "healthy_percent") require(number <= 100)
                                if (column == "minutes" || column == "milliliters") require(number <= Int.MAX_VALUE.toLong())
                                values.put(column,number)
                            }
                        }
                    }
                }
                if (group == "event") {
                    val type = values.getAsString("event_type")
                    require(type in setOf("HEALTHY","UNHEALTHY","AVOIDED","AEROBIC","WATER"))
                    val activity = values.getAsString("activity_kind")
                    val minutes = values.getAsLong("minutes")
                    val water = values.getAsLong("milliliters")
                    require(if (type == "AEROBIC") activity in ActivityKind.entries.map { it.name } && minutes > 0 else activity.isEmpty() && minutes == 0L)
                    require(if (type == "WATER") water > 0 else water == 0L)
                    require(values.getAsString("food_kind") in setOf("","MEAL","SNACK"))
                }
                values
            }
        }
        EatingDatabase(context).use { helper ->
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                tables.keys.forEach { db.delete(it,null,null) }
                parsed.forEach { (table, rows) -> rows.forEach { db.insertOrThrow(table,null,it) } }
                for ((table, group) in listOf("unhealthy_eating_events" to "event","weight_entries" to "weight")) {
                    val max = ids[group]?.maxOrNull() ?: 0L
                    db.execSQL("DELETE FROM sqlite_sequence WHERE name = ?", arrayOf(table))
                    db.execSQL("INSERT INTO sqlite_sequence(name,seq) VALUES (?,?)", arrayOf(table,max))
                }
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
        }
    }
}
