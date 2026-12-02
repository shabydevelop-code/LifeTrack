package com.shabydevelop.eattrack

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RepositoryRegressionTest {
    private val context get() = RuntimeEnvironment.getApplication()
    @Before fun clean() { context.deleteDatabase("lifetrack.db") }
    @After fun cleanup() { context.deleteDatabase("lifetrack.db") }

    @Test fun reportsEditsAndPagination() {
        val repo = EatingRepository(context)
        val ids = (1..35).map { repo.addEvent(EventType.HEALTHY) }
        val water = repo.addEvent(EventType.WATER, milliliters = 250)
        repo.addEvent(EventType.AEROBIC, ActivityKind.WALK, 30)
        val first = repo.historyPage(null, EventType.HEALTHY, null)
        assertEquals(30, first.events.size)
        assertTrue(first.hasMore)
        val next = repo.historyPage(null, EventType.HEALTHY, first.events.last())
        assertEquals(5, next.events.size)
        assertFalse(next.hasMore)
        assertEquals(ids, (first.events + next.events).map { it.id })
        val report = repo.report()
        assertEquals(35L, report.healthyToday)
        assertEquals(250L, report.water.today.milliliters)
        assertEquals(30L, report.activity.today.minutes)
        val event = repo.historyPage(null, EventType.WATER, null).events.single()
        repo.updateEvent(event.copy(milliliters = 500))
        assertEquals(500L, repo.report().water.today.milliliters)
        assertTrue(repo.deleteEvent(water))
        assertEquals(0L, repo.count(EventType.WATER))
        repo.reset()
        assertEquals(0L, repo.count(EventType.HEALTHY))
    }

    @Test fun historyOrdersDaysDescendingAndTimesAscendingAcrossPages() {
        val repo = EatingRepository(context)
        val today = PlatformDateTime.startOfDays(1)
        val yesterday = PlatformDateTime.startOfDays(2)
        val ids = (0 until 35).map { repo.addEvent(EventType.HEALTHY) }
        val old = repo.addEvent(EventType.HEALTHY)
        EatingDatabase(context).use { helper ->
            ids.forEachIndexed { index, id ->
                helper.writableDatabase.execSQL("UPDATE unhealthy_eating_events SET created_at = ? WHERE id = ?", arrayOf(today + (34 - index) * 60000L, id))
            }
            helper.writableDatabase.execSQL("UPDATE unhealthy_eating_events SET created_at = ? WHERE id = ?", arrayOf(yesterday + 60000L, old))
        }
        val first = repo.historyPage(null, EventType.HEALTHY, null)
        val next = repo.historyPage(null, EventType.HEALTHY, first.events.last())
        assertTrue(first.hasMore)
        assertFalse(next.hasMore)
        assertEquals(ids.reversed() + old, (first.events + next.events).map { it.id })
    }

    @Test fun weightPaginationAndEatingResetIsolation() {
        WeightRepository(context).use { repo ->
            repeat(35) { repo.add(70000 + it) }
            val first = repo.page(0)
            val next = repo.page(0, first.entries.last())
            assertEquals(30, first.entries.size)
            assertTrue(first.hasMore)
            assertEquals(5, next.entries.size)
            assertFalse(next.hasMore)
            assertEquals(35, (first.entries + next.entries).map { it.id }.distinct().size)
            assertEquals(34, repo.summary()!!.change)
            val latest = first.entries.first()
            repo.update(latest.copy(grams = 71000))
            assertEquals(71000, repo.summary()!!.latest)
            EatingRepository(context).reset()
            assertEquals(71000, repo.summary()!!.latest)
            repo.delete(latest.id)
            assertEquals(70033, repo.summary()!!.latest)
        }
    }

    @Test fun upgradeVersionEightPreservesWeightAndAddsIndex() {
        val path = context.getDatabasePath("lifetrack.db")
        path.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("CREATE TABLE weight_entries (id INTEGER PRIMARY KEY AUTOINCREMENT, created_at INTEGER NOT NULL, grams INTEGER NOT NULL CHECK (grams > 0))")
            db.execSQL("INSERT INTO weight_entries VALUES (42, 1000, 72501)")
            db.execSQL("CREATE TABLE unhealthy_eating_events (id INTEGER PRIMARY KEY AUTOINCREMENT, created_at INTEGER NOT NULL, event_type TEXT NOT NULL, reasons TEXT NOT NULL DEFAULT '', activity_kind TEXT NOT NULL DEFAULT '', minutes INTEGER NOT NULL DEFAULT 0, milliliters INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("INSERT INTO unhealthy_eating_events (id, created_at, event_type) VALUES (1, 1000, 'HEALTHY'), (2, 2000, 'UNHEALTHY')")
            db.version = 8
        }
        EatingDatabase(context).use { helper ->
            val db = helper.writableDatabase
            assertEquals(11, db.version)
            db.rawQuery("SELECT food_kind, healthy_percent FROM eating_events_archive ORDER BY id", null).use {
                assertTrue(it.moveToFirst()); assertEquals("", it.getString(0)); assertEquals(100, it.getInt(1))
                assertTrue(it.moveToNext()); assertEquals("", it.getString(0)); assertEquals(0, it.getInt(1))
            }
            db.rawQuery("SELECT grams FROM weight_entries_archive WHERE id = 42", null).use {
                assertTrue(it.moveToFirst()); assertEquals(72501, it.getInt(0))
            }
            db.rawQuery("SELECT name FROM sqlite_master WHERE type='index' AND name='idx_weight_time'", null).use {
                assertTrue(it.moveToFirst())
            }
        }
    }
    @Test fun archivePreservesRowsAndIsIdempotent() {
        val repo = EatingRepository(context)
        val id = repo.addEvent(EventType.WATER, milliliters = 250)
        WeightRepository(context).use { weights ->
            val first = weights.add(75000)
            weights.add(70000)
            EatingDatabase(context).use { helper ->
                val db = helper.writableDatabase
                db.execSQL("UPDATE unhealthy_eating_events SET created_at = 1000 WHERE id = ?", arrayOf(id))
                db.execSQL("UPDATE weight_entries SET created_at = 1000 WHERE id = ?", arrayOf(first))
                repeat(2) { helper.archiveExpired(db) }
                db.rawQuery("SELECT milliliters FROM eating_events_archive WHERE id = ?", arrayOf(id.toString())).use {
                    assertTrue(it.moveToFirst()); assertEquals(250, it.getInt(0)); assertFalse(it.moveToNext())
                }
                assertEquals(0L, repo.count(EventType.WATER))
                assertEquals(-5000, weights.summary()!!.change)
                repo.reset()
                db.rawQuery("SELECT COUNT(*) FROM eating_events_archive", null).use {
                    assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0))
                }
            }
        }
    }
}
