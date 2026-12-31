package com.exo.stream.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Persistent SQLite database backing Watch History with exact resume positions
 * and Offline Downloads metadata. Zero kapt/ksp overhead for fast reliable builds.
 */
class ExoDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    private val _historyFlow = MutableStateFlow<List<WatchHistoryEntry>>(emptyList())
    val historyFlow: StateFlow<List<WatchHistoryEntry>> = _historyFlow.asStateFlow()

    private val _downloadsFlow = MutableStateFlow<List<DownloadRecord>>(emptyList())
    val downloadsFlow: StateFlow<List<DownloadRecord>> = _downloadsFlow.asStateFlow()

    init {
        refreshHistorySync()
        refreshDownloadsSync()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_HISTORY (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                channel TEXT NOT NULL,
                stream_url TEXT NOT NULL,
                web_url TEXT NOT NULL,
                thumbnail_url TEXT NOT NULL,
                source_type TEXT NOT NULL,
                position_ms INTEGER NOT NULL,
                duration_ms INTEGER NOT NULL,
                watched_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_DOWNLOADS (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                channel TEXT NOT NULL,
                source_url TEXT NOT NULL,
                thumbnail_url TEXT NOT NULL,
                local_path TEXT NOT NULL,
                downloaded_bytes INTEGER NOT NULL,
                total_bytes INTEGER NOT NULL,
                status TEXT NOT NULL,
                error_message TEXT,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Keep user data intact on in-place app updates; add non-destructive migrations here.
        onCreate(db)
    }

    suspend fun upsertHistory(entry: WatchHistoryEntry) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("id", entry.id)
            put("title", entry.title)
            put("channel", entry.channel)
            put("stream_url", entry.streamUrl)
            put("web_url", entry.webUrl)
            put("thumbnail_url", entry.thumbnailUrl)
            put("source_type", entry.sourceType.name)
            put("position_ms", entry.positionMs.coerceAtLeast(0L))
            put("duration_ms", entry.durationMs.coerceAtLeast(0L))
            put("watched_at", entry.watchedAt)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_HISTORY,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
        refreshHistorySync()
    }

    suspend fun getSavedPosition(id: String): Long = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            "SELECT position_ms FROM $TABLE_HISTORY WHERE id = ? LIMIT 1",
            arrayOf(id)
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }
    }

    suspend fun removeHistoryItem(id: String) = withContext(Dispatchers.IO) {
        writableDatabase.delete(TABLE_HISTORY, "id = ?", arrayOf(id))
        refreshHistorySync()
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        writableDatabase.delete(TABLE_HISTORY, null, null)
        refreshHistorySync()
    }

    suspend fun upsertDownload(record: DownloadRecord) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("id", record.id)
            put("title", record.title)
            put("channel", record.channel)
            put("source_url", record.sourceUrl)
            put("thumbnail_url", record.thumbnailUrl)
            put("local_path", record.localPath)
            put("downloaded_bytes", record.downloadedBytes.coerceAtLeast(0L))
            put("total_bytes", record.totalBytes.coerceAtLeast(0L))
            put("status", record.status.name)
            put("error_message", record.errorMessage)
            put("updated_at", record.updatedAt)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_DOWNLOADS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
        refreshDownloadsSync()
    }

    suspend fun deleteDownload(id: String) = withContext(Dispatchers.IO) {
        writableDatabase.delete(TABLE_DOWNLOADS, "id = ?", arrayOf(id))
        refreshDownloadsSync()
    }

    @Synchronized
    private fun refreshHistorySync() {
        val items = mutableListOf<WatchHistoryEntry>()
        readableDatabase.rawQuery(
            "SELECT id, title, channel, stream_url, web_url, thumbnail_url, source_type, position_ms, duration_ms, watched_at FROM $TABLE_HISTORY ORDER BY watched_at DESC LIMIT 200",
            null
        ).use { c ->
            while (c.moveToNext()) {
                items.add(
                    WatchHistoryEntry(
                        id = c.getString(0),
                        title = c.getString(1),
                        channel = c.getString(2),
                        streamUrl = c.getString(3),
                        webUrl = c.getString(4),
                        thumbnailUrl = c.getString(5),
                        sourceType = runCatching { StreamSourceType.valueOf(c.getString(6)) }
                            .getOrDefault(StreamSourceType.EXO_STREAM),
                        positionMs = c.getLong(7),
                        durationMs = c.getLong(8),
                        watchedAt = c.getLong(9)
                    )
                )
            }
        }
        _historyFlow.value = items
    }

    @Synchronized
    private fun refreshDownloadsSync() {
        val items = mutableListOf<DownloadRecord>()
        readableDatabase.rawQuery(
            "SELECT id, title, channel, source_url, thumbnail_url, local_path, downloaded_bytes, total_bytes, status, error_message, updated_at FROM $TABLE_DOWNLOADS ORDER BY updated_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                items.add(
                    DownloadRecord(
                        id = c.getString(0),
                        title = c.getString(1),
                        channel = c.getString(2),
                        sourceUrl = c.getString(3),
                        thumbnailUrl = c.getString(4),
                        localPath = c.getString(5),
                        downloadedBytes = c.getLong(6),
                        totalBytes = c.getLong(7),
                        status = runCatching { DownloadStatus.valueOf(c.getString(8)) }
                            .getOrDefault(DownloadStatus.FAILED),
                        errorMessage = if (c.isNull(9)) null else c.getString(9),
                        updatedAt = c.getLong(10)
                    )
                )
            }
        }
        _downloadsFlow.value = items
    }

    companion object {
        private const val DB_NAME = "exo_stream.db"
        private const val DB_VERSION = 1
        private const val TABLE_HISTORY = "watch_history"
        private const val TABLE_DOWNLOADS = "offline_downloads"
    }
}
