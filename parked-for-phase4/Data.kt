package com.learnvault.app

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

@Entity(tableName = "clips")
data class Clip(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long, val sourceApp: String = "", val durationSec: Int, val transcript: String,
    val summary: String = "", val tag: String = "", val topic: String = "", val keyPointsJson: String = "[]",
    val status: String = "PENDING", // PENDING / DONE / SKIPPED
    val userEdited: Boolean = false, val tries: Int = 0,
    val kind: String = "video" // reel / short / video. Android cannot tell which app is playing, so the user can tap to change it
)

@Entity(tableName = "notes")
data class Note(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String, val body: String, val createdAt: Long = System.currentTimeMillis())

@Dao interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY createdAt DESC") fun all(): Flow<List<Note>>
    @Query("SELECT * FROM notes ORDER BY createdAt DESC") suspend fun list(): List<Note>
    @Insert suspend fun insert(n: Note): Long
    @Query("DELETE FROM notes") suspend fun wipe()
}

@Dao interface ClipDao {
    @Query("SELECT * FROM clips WHERE status!='SKIPPED' ORDER BY startedAt DESC") fun all(): Flow<List<Clip>>
    @Query("SELECT * FROM clips WHERE status='PENDING' ORDER BY startedAt LIMIT 1") suspend fun nextPending(): Clip?
    @Query("SELECT * FROM clips WHERE status!='SKIPPED' AND startedAt<:t ORDER BY startedAt DESC LIMIT 1") suspend fun prev(t: Long): Clip?
    @Query("SELECT * FROM clips WHERE status!='SKIPPED' AND startedAt>=:since ORDER BY startedAt") suspend fun since(since: Long): List<Clip>
    @Insert suspend fun insert(c: Clip): Long
    @Update suspend fun update(c: Clip)
    @Query("DELETE FROM clips") suspend fun wipe()
}

@Database(entities = [Clip::class, Note::class], version = 3, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun dao(): ClipDao
    abstract fun notes(): NoteDao
    companion object {
        @Volatile private var i: Db? = null
        fun get(c: Context): Db = i ?: synchronized(this) {
            i ?: Room.databaseBuilder(c.applicationContext, Db::class.java, "lv.db").fallbackToDestructiveMigration().build().also { i = it }
        }
    }
}

/** Learning score = (Useful*1 + Okay*0.5 + Useless*0) / counted clips * 100. Null = "No data yet". */
object Score {
    fun of(clips: List<Clip>): Int? {
        val d = clips.filter { it.status == "DONE" }
        if (d.isEmpty()) return null
        return Math.round((d.count { it.tag == "useful" } + d.count { it.tag == "okay" } * 0.5f) / d.size * 100f)
    }
}

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("lv", Context.MODE_PRIVATE)
    fun str(c: Context, k: String, d: String = "") = sp(c).getString(k, d) ?: d
    fun setStr(c: Context, k: String, v: String) = sp(c).edit().putString(k, v).apply()
    fun bool(c: Context, k: String, d: Boolean = false) = sp(c).getBoolean(k, d)
    fun setBool(c: Context, k: String, v: Boolean) = sp(c).edit().putBoolean(k, v).apply()
    fun goal(c: Context) = str(c, "goal")
    fun setGoal(c: Context, v: String) = setStr(c, "goal", v)
    fun lang(c: Context) = str(c, "lang", "hi")
    fun setLang(c: Context, v: String) = setStr(c, "lang", v)
    fun fake(c: Context) = bool(c, "fake")
    fun setFake(c: Context, v: Boolean) = setBool(c, "fake", v)
    fun clear(c: Context) = sp(c).edit().clear().apply()
}

/** Test keys: typed in Settings (kept on this phone) or baked in from local.properties. REMOVE before public release; use a backend proxy. */
object Keys {
    const val GEMINI_MODEL = "models/gemini-3.1-flash-live-preview"   // same default Mayra uses; change here if Google renames it
    fun claude(c: Context) = Prefs.str(c, "ckey").ifBlank { BuildConfig.CLAUDE_API_KEY }
    fun gemini(c: Context) = Prefs.str(c, "gkey").ifBlank { BuildConfig.GEMINI_API_KEY }
}

/** Live status shown in the UI. */
object Status {
    val tracking = MutableStateFlow(false)
    val msg = MutableStateFlow("Idle")
    val skipped = MutableStateFlow(0)
}
