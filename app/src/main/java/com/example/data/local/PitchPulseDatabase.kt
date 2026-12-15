package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.BallEventEntity
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ContentReportEntity
import com.example.data.model.MatchEntity
import com.example.data.model.NotificationEntity
import com.example.data.model.PlayerEntity
import com.example.data.model.PlayerMatchStatEntity
import com.example.data.model.TeamEntity
import com.example.data.model.TeamJoinRequestEntity
import com.example.data.model.UserEntity

@Database(
    entities = [
        UserEntity::class,
        TeamEntity::class,
        PlayerEntity::class,
        MatchEntity::class,
        BallEventEntity::class,
        PlayerMatchStatEntity::class,
        ChatMessageEntity::class,
        NotificationEntity::class,
        ContentReportEntity::class,
        TeamJoinRequestEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class PitchPulseDatabase : RoomDatabase() {
    abstract fun dao(): PitchPulseDao

    companion object {
        @Volatile
        private var INSTANCE: PitchPulseDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE users ADD COLUMN username TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE users SET username = email WHERE username = ''")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `team_join_requests` (
                        `id` TEXT NOT NULL,
                        `teamId` TEXT NOT NULL,
                        `teamName` TEXT NOT NULL,
                        `teamLocation` TEXT NOT NULL,
                        `teamCategory` TEXT NOT NULL,
                        `captainId` TEXT NOT NULL,
                        `captainUsername` TEXT NOT NULL,
                        `playerUserId` TEXT NOT NULL,
                        `playerUsername` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE users ADD COLUMN location TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE users ADD COLUMN playerRole TEXT NOT NULL DEFAULT 'ALL_ROUNDER'")
                db.execSQL("ALTER TABLE users ADD COLUMN battingStyle TEXT NOT NULL DEFAULT 'Right-hand bat'")
                db.execSQL("ALTER TABLE users ADD COLUMN bowlingStyle TEXT NOT NULL DEFAULT 'Right-arm medium'")
            }
        }

        fun getInstance(context: Context): PitchPulseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PitchPulseDatabase::class.java,
                    "pitchpulse_cricket.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
