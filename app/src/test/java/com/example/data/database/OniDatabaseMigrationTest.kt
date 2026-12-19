package com.example.data.database

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OniDatabaseMigrationTest {

    private fun createInMemoryV5Db(): SupportSQLiteDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(null)
            .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE songs (
                            id TEXT NOT NULL PRIMARY KEY,
                            title TEXT NOT NULL,
                            artist TEXT NOT NULL,
                            album TEXT NOT NULL,
                            genre TEXT NOT NULL,
                            duration INTEGER NOT NULL,
                            filePath TEXT NOT NULL,
                            albumArtUri TEXT,
                            lyrics TEXT,
                            playCount INTEGER NOT NULL DEFAULT 0,
                            isFavorite INTEGER NOT NULL DEFAULT 0
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE playlists (
                            id TEXT NOT NULL PRIMARY KEY,
                            name TEXT NOT NULL,
                            songIdsJson TEXT NOT NULL,
                            dateCreated INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO songs (id, title, artist, album, genre, duration, filePath, isFavorite, playCount)
                        VALUES ('101', 'Night Drive', 'Local Artist', 'Midnight', 'Synth', 210000, '/storage/emulated/0/Music/night.mp3', 1, 7)
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO playlists (id, name, songIdsJson, dateCreated)
                        VALUES ('pl_1', 'Favorites Mix', '["101"]', 1700000000000)
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        return FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase
    }

    private fun tableExists(db: SupportSQLiteDatabase, tableName: String): Boolean {
        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(tableName)).use { cursor ->
            return cursor.moveToFirst()
        }
    }

    @Test
    fun migrations5To9PreserveUserSongsAndPlaylistsAndCleanRemovedTables() {
        val db = createInMemoryV5Db()
        try {
            OniDatabase.MIGRATION_5_6.migrate(db)
            assertTrue(tableExists(db, "followed_artists"))

            OniDatabase.MIGRATION_6_7.migrate(db)
            assertTrue(tableExists(db, "followed_artist_releases"))

            OniDatabase.MIGRATION_7_8.migrate(db)
            assertTrue(tableExists(db, "download_tasks"))

            OniDatabase.MIGRATION_8_9.migrate(db)
            assertFalse(tableExists(db, "followed_artists"))
            assertFalse(tableExists(db, "followed_artist_releases"))
            assertFalse(tableExists(db, "download_tasks"))

            // Verify user song and playlist rows survive intact across 5->6->7->8->9.
            db.query("SELECT title, isFavorite, playCount FROM songs WHERE id = '101'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Night Drive", cursor.getString(0))
                assertEquals(1, cursor.getInt(1))
                assertEquals(7, cursor.getInt(2))
            }
            db.query("SELECT name, songIdsJson FROM playlists WHERE id = 'pl_1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Favorites Mix", cursor.getString(0))
                assertEquals("[\"101\"]", cursor.getString(1))
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun allMigrationsCoverConsecutiveVersionsUpTo9() {
        val migrations = OniDatabase.ALL_MIGRATIONS.sortedBy { it.startVersion }
        assertEquals(4, migrations.size)
        assertEquals(5, migrations.first().startVersion)
        assertEquals(9, migrations.last().endVersion)
        for (i in 0 until migrations.size - 1) {
            assertEquals(migrations[i].endVersion, migrations[i + 1].startVersion)
        }
    }
}
