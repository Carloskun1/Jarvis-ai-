package com.dcm.jarvis.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ConversationEntity::class, MessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao

    companion object {
        fun create(context: Context): JarvisDatabase =
            Room.databaseBuilder(context, JarvisDatabase::class.java, "jarvis.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
