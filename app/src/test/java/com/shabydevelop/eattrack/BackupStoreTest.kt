package com.shabydevelop.eattrack

import android.app.Application
import android.net.Uri
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BackupStoreTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private lateinit var file: File
    @Before fun setup() {
        context.deleteDatabase("lifetrack.db")
        file = File.createTempFile("lifetrack-backup", ".ltb", context.cacheDir)
    }
    @After fun cleanup() {
        file.delete()
        context.deleteDatabase("lifetrack.db")
    }
    @Test fun roundTripPreservesReportsWeightsAndArchive() {
        val store = BackupStore(context)
        val uri = Uri.fromFile(file)
        EatingDatabase(context).use { helper ->
            val db = helper.writableDatabase
            val now = System.currentTimeMillis()
            db.execSQL("INSERT INTO unhealthy_eating_events(id,created_at,event_type,milliliters) VALUES (7,?,'WATER',250)", arrayOf(now))
            db.execSQL("INSERT INTO weight_entries(id,created_at,grams) VALUES (9,?,72501)", arrayOf(now))
            db.execSQL("INSERT INTO weight_entries_archive(id,created_at,grams) VALUES (20,1000,73000)")
            db.execSQL("INSERT INTO eating_events_archive VALUES (30,1000,'HEALTHY','','',0,0,'MEAL',100)")
        }
        store.export(uri)
        context.deleteDatabase("lifetrack.db")
        store.restore(uri)
        EatingDatabase(context).use { helper ->
            val db = helper.readableDatabase
            fun scalar(sql: String): Long = db.rawQuery(sql,null).use { it.moveToFirst(); it.getLong(0) }
            assertEquals(250L, scalar("SELECT milliliters FROM unhealthy_eating_events WHERE id=7"))
            assertEquals(72501L, scalar("SELECT grams FROM weight_entries WHERE id=9"))
            assertEquals(73000L, scalar("SELECT grams FROM weight_entries_archive WHERE id=20"))
            assertEquals(100L, scalar("SELECT healthy_percent FROM eating_events_archive WHERE id=30"))
            assertEquals(30L, scalar("SELECT seq FROM sqlite_sequence WHERE name='unhealthy_eating_events'"))
        }
    }
    @Test fun invalidBackupDoesNotReplaceExistingData() {
        val repo = EatingRepository(context)
        repo.addEvent(EventType.HEALTHY)
        file.writeText("""{"format":"LifeTrack","version":1,"unhealthy_eating_events":[]}""")
        try {
            BackupStore(context).restore(Uri.fromFile(file))
            fail("Invalid backup accepted")
        } catch (expected: org.json.JSONException) {
            assertEquals(1L, repo.count(EventType.HEALTHY))
        }
    }
}
