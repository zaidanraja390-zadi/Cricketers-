package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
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
    version = 1,
    exportSchema = false
)
abstract class PitchPulseDatabase : RoomDatabase() {
    abstract fun dao(): PitchPulseDao

    companion object {
        @Volatile
        private var INSTANCE: PitchPulseDatabase? = null

        fun getInstance(context: Context): PitchPulseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PitchPulseDatabase::class.java,
                    "pitchpulse_db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
