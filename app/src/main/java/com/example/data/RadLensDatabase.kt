package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [RadiologyCaseEntity::class], version = 1, exportSchema = false)
abstract class RadLensDatabase : RoomDatabase() {
    abstract fun radiologyCaseDao(): RadiologyCaseDao

    companion object {
        @Volatile
        private var INSTANCE: RadLensDatabase? = null

        fun getInstance(context: Context): RadLensDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RadLensDatabase::class.java,
                    "radlens_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
