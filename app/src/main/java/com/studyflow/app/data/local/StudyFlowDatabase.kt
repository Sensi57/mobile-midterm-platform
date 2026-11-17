package com.studyflow.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.studyflow.app.data.SampleData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Database(
    entities = [
        TaskEntity::class,
        TaskDependencyEntity::class,
        FocusSessionEntity::class,
        ActivityEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class StudyFlowDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun sessionDao(): SessionDao
    abstract fun activityDao(): ActivityDao

    companion object {
        private const val NAME = "studyflow.db"

        fun create(context: Context): StudyFlowDatabase {
            lateinit var database: StudyFlowDatabase
            database = Room.databaseBuilder(context.applicationContext, StudyFlowDatabase::class.java, NAME)
                .addCallback(object : RoomDatabase.Callback() {
                    // Runs once, when the database file is created for the first time.
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            SampleData.populate(database)
                        }
                    }
                })
                .build()
            return database
        }
    }
}
