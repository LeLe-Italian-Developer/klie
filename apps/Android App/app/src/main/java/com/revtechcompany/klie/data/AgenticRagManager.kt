package com.revtechcompany.klie.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

/**
 * Agentic RAG SQLite store for semantic/text search
 * strictly filtered by <|checkpoint_id|>.
 */
class RagDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        const val DATABASE_NAME = "klie_agentic_rag.db"
        const val DATABASE_VERSION = 2

        const val TABLE_MEMORIES = "memories"
        const val COL_ID = "id"
        const val COL_CHECKPOINT_ID = "checkpoint_id"
        const val COL_CONTENT = "content"
        const val COL_TAG = "tag"
        const val COL_CREATED_AT = "created_at"

        const val TABLE_LOCATIONS = "locations"
        const val COL_LOC_CHECKPOINT_ID = "checkpoint_id"
        const val COL_LOC_DETAILS = "details"
        const val COL_LOC_UPDATED_AT = "updated_at"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_MEMORIES (
                $COL_ID TEXT PRIMARY KEY,
                $COL_CHECKPOINT_ID TEXT NOT NULL,
                $COL_CONTENT TEXT NOT NULL,
                $COL_TAG TEXT,
                $COL_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_mem_checkpoint ON $TABLE_MEMORIES ($COL_CHECKPOINT_ID)")
        db.execSQL("CREATE INDEX idx_mem_content ON $TABLE_MEMORIES ($COL_CONTENT)")

        db.execSQL(
            """
            CREATE TABLE $TABLE_LOCATIONS (
                $COL_LOC_CHECKPOINT_ID TEXT PRIMARY KEY,
                $COL_LOC_DETAILS TEXT NOT NULL,
                $COL_LOC_UPDATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS memories_fts")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_LOCATIONS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_MEMORIES")
        onCreate(db)
    }
}

object AgenticRagManager {

    @Volatile
    private var helper: RagDatabaseHelper? = null

    private fun getDb(context: Context): SQLiteDatabase {
        if (helper == null) {
            synchronized(this) {
                if (helper == null) {
                    helper = RagDatabaseHelper(context.applicationContext)
                }
            }
        }
        return helper!!.writableDatabase
    }

    /**
     * Query memory chunks filtered strictly by checkpoint_id.
     */
    fun searchMemories(context: Context, checkpointId: String, query: String, limit: Int = 3): List<String> {
        val sanitizedQuery = query.replace("\"", "").trim()
        if (sanitizedQuery.isEmpty() || checkpointId.isEmpty()) return emptyList()

        val db = runCatching { getDb(context) }.getOrNull() ?: return emptyList()
        val results = mutableListOf<String>()

        val tokens = sanitizedQuery.split("\\s+".toRegex()).filter { it.isNotBlank() }
        if (tokens.isNotEmpty()) {
            val whereClauses = tokens.map { "content LIKE ?" }.joinToString(" OR ")
            val args = arrayOf(checkpointId) + tokens.map { "%$it%" }.toTypedArray() + arrayOf(limit.toString())
            val sql = """
                SELECT content FROM ${RagDatabaseHelper.TABLE_MEMORIES} 
                WHERE checkpoint_id = ? AND ($whereClauses)
                ORDER BY created_at DESC LIMIT ?
            """.trimIndent()
            runCatching {
                db.rawQuery(sql, args).use { cursor ->
                    while (cursor.moveToNext()) {
                        results.add(cursor.getString(0))
                    }
                }
            }
        }

        // Fallback to full query LIKE
        if (results.isEmpty()) {
            val likeSql = """
                SELECT content FROM ${RagDatabaseHelper.TABLE_MEMORIES} 
                WHERE checkpoint_id = ? AND content LIKE ? 
                ORDER BY created_at DESC LIMIT ?
            """.trimIndent()
            runCatching {
                db.rawQuery(likeSql, arrayOf(checkpointId, "%$sanitizedQuery%", limit.toString())).use { cursor ->
                    while (cursor.moveToNext()) {
                        results.add(cursor.getString(0))
                    }
                }
            }
        }

        return results
    }

    /**
     * Retrieve the most recent memories for the initial prompt context
     */
    fun getRecentMemories(context: Context, checkpointId: String, limit: Int = 4): List<String> {
        if (checkpointId.isEmpty()) return emptyList()
        val db = runCatching { getDb(context) }.getOrNull() ?: return emptyList()
        val results = mutableListOf<String>()
        val sql = """
            SELECT content FROM ${RagDatabaseHelper.TABLE_MEMORIES} 
            WHERE checkpoint_id = ? 
            ORDER BY created_at DESC LIMIT ?
        """.trimIndent()

        runCatching {
            db.rawQuery(sql, arrayOf(checkpointId, limit.toString())).use { cursor ->
                while (cursor.moveToNext()) {
                    results.add(cursor.getString(0))
                }
            }
        }
        return results
    }

    /**
     * Insert new memory chunk committed from <|memory_delta|>
     */
    fun insertMemory(context: Context, checkpointId: String, content: String, tag: String = "general") {
        if (checkpointId.isEmpty() || content.isBlank()) return
        val db = runCatching { getDb(context) }.getOrNull() ?: return
        val values = ContentValues().apply {
            put(RagDatabaseHelper.COL_ID, UUID.randomUUID().toString())
            put(RagDatabaseHelper.COL_CHECKPOINT_ID, checkpointId)
            put(RagDatabaseHelper.COL_CONTENT, content.trim())
            put(RagDatabaseHelper.COL_TAG, tag)
            put(RagDatabaseHelper.COL_CREATED_AT, System.currentTimeMillis())
        }
        runCatching {
            db.insertWithOnConflict(
                RagDatabaseHelper.TABLE_MEMORIES,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    /**
     * Update location details associated with a checkpoint
     */
    fun updateLocation(context: Context, checkpointId: String, locationDetails: String) {
        if (checkpointId.isEmpty() || locationDetails.isBlank()) return
        val db = runCatching { getDb(context) }.getOrNull() ?: return
        val values = ContentValues().apply {
            put(RagDatabaseHelper.COL_LOC_CHECKPOINT_ID, checkpointId)
            put(RagDatabaseHelper.COL_LOC_DETAILS, locationDetails.trim())
            put(RagDatabaseHelper.COL_LOC_UPDATED_AT, System.currentTimeMillis())
        }
        runCatching {
            db.insertWithOnConflict(
                RagDatabaseHelper.TABLE_LOCATIONS,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    /**
     * Get active location details for a checkpoint
     */
    fun getLocation(context: Context, checkpointId: String): String {
        if (checkpointId.isEmpty()) return ""
        val db = runCatching { getDb(context) }.getOrNull() ?: return ""
        val sql = "SELECT ${RagDatabaseHelper.COL_LOC_DETAILS} FROM ${RagDatabaseHelper.TABLE_LOCATIONS} WHERE ${RagDatabaseHelper.COL_LOC_CHECKPOINT_ID} = ?"
        runCatching {
            db.rawQuery(sql, arrayOf(checkpointId)).use { cursor ->
                if (cursor.moveToNext()) {
                    return cursor.getString(0)
                }
            }
        }
        return ""
    }

    /**
     * Remove the most recent memory entry for a checkpoint (used on Rewrite / Delete).
     */
    fun deleteLatestMemory(context: Context, checkpointId: String) {
        if (checkpointId.isEmpty()) return
        val db = runCatching { getDb(context) }.getOrNull() ?: return
        runCatching {
            db.execSQL(
                """
                DELETE FROM ${RagDatabaseHelper.TABLE_MEMORIES}
                WHERE ${RagDatabaseHelper.COL_ID} IN (
                    SELECT ${RagDatabaseHelper.COL_ID} FROM ${RagDatabaseHelper.TABLE_MEMORIES}
                    WHERE ${RagDatabaseHelper.COL_CHECKPOINT_ID} = ?
                    ORDER BY ${RagDatabaseHelper.COL_CREATED_AT} DESC LIMIT 1
                )
                """.trimIndent(),
                arrayOf(checkpointId)
            )
        }
    }
}
