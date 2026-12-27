package com.example.hanzihoeren.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Local offline-first Room database (version 6, seeded from `assets/seed.db` v1).
 * Migrations `1→2` through `5→6` preserve user data without destructive fallbacks;
 * `app/schemas/com.example.hanzihoeren.data.AppDatabase/` holds the exported schema snapshots.
 */
@Database(
    entities = [
        WordEntity::class,
        SentenceEntity::class,
        SentenceWordCrossRef::class,
        KnownListEntity::class,
        KnownListWordCrossRef::class,
        CharacterStatEntity::class,
        PronunciationStatEntity::class,
        CustomReferenceEntity::class
    ],
    version = 6,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun wordDao(): WordDao
    abstract fun sentenceDao(): SentenceDao
    abstract fun knownListDao(): KnownListDao
    abstract fun characterStatDao(): CharacterStatDao
    abstract fun pronunciationStatDao(): PronunciationStatDao
    abstract fun customReferenceDao(): CustomReferenceDao

    companion object {
        private const val DB_NAME = "hanzi_hoeren.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `known_lists` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `known_list_words` (
                        `listId` INTEGER NOT NULL,
                        `wordId` INTEGER NOT NULL,
                        PRIMARY KEY(`listId`, `wordId`),
                        FOREIGN KEY(`listId`) REFERENCES `known_lists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`wordId`) REFERENCES `words`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_known_list_words_wordId` ON `known_list_words` (`wordId`)")

                db.execSQL("UPDATE words SET status = 'UNKNOWN'")
                db.execSQL(
                    """
                    UPDATE sentences
                    SET unknownCount = (
                        SELECT COUNT(*)
                        FROM sentence_words AS sw
                        JOIN words AS w ON w.id = sw.wordId
                        WHERE sw.sentenceId = sentences.id AND w.status = 'UNKNOWN'
                    )
                    """
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `character_stats` (
                        `character` TEXT NOT NULL PRIMARY KEY,
                        `attempts` INTEGER NOT NULL,
                        `successCount` INTEGER NOT NULL,
                        `lastScore` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS character_stats")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `character_stats` (
                        `character` TEXT NOT NULL PRIMARY KEY,
                        `attempts` INTEGER NOT NULL,
                        `totalScoreSum` INTEGER NOT NULL DEFAULT 0,
                        `lastScore` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pronunciation_stats` (
                        `targetText` TEXT NOT NULL PRIMARY KEY,
                        `attempts` INTEGER NOT NULL,
                        `totalScoreSum` INTEGER NOT NULL DEFAULT 0,
                        `lastScore` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_reference_audio` (
                        `targetText` TEXT NOT NULL PRIMARY KEY,
                        `audioPath` TEXT NOT NULL
                    )
                    """
                )
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                )
                    .createFromAsset("seed.db")
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .addCallback(object : RoomDatabase.Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            db.execSQL("UPDATE words SET status = 'UNKNOWN'")
                            db.execSQL(
                                """
                                UPDATE sentences
                                SET unknownCount = (
                                    SELECT COUNT(*)
                                    FROM sentence_words AS sw
                                    JOIN words AS w ON w.id = sw.wordId
                                    WHERE sw.sentenceId = sentences.id AND w.status = 'UNKNOWN'
                                )
                                """
                            )
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `character_stats` (
                                    `character` TEXT NOT NULL PRIMARY KEY,
                                    `attempts` INTEGER NOT NULL,
                                    `totalScoreSum` INTEGER NOT NULL DEFAULT 0,
                                    `lastScore` INTEGER NOT NULL,
                                    `updatedAt` INTEGER NOT NULL
                                )
                                """
                            )
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `pronunciation_stats` (
                                    `targetText` TEXT NOT NULL PRIMARY KEY,
                                    `attempts` INTEGER NOT NULL,
                                    `totalScoreSum` INTEGER NOT NULL DEFAULT 0,
                                    `lastScore` INTEGER NOT NULL,
                                    `updatedAt` INTEGER NOT NULL
                                )
                                """
                            )
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `custom_reference_audio` (
                                    `targetText` TEXT NOT NULL PRIMARY KEY,
                                    `audioPath` TEXT NOT NULL
                                )
                                """
                            )
                        }
                    })
                    .build()
                    .also { instance = it }
            }
    }
}
