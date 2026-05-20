package com.example.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.AppDatabase
import com.example.data.QuizRepository

class DailyFetchWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        Log.d("DailyFetchWorker", "Starting scheduled periodic fetch for course topics...")
        return try {
            val db = AppDatabase.getInstance(applicationContext)
            val repository = QuizRepository(applicationContext, db.quizDao)
            
            val progress = repository.getProgressSingle()
            val course = progress.selectedCourse
            
            repository.cacheTopicsByCourse(course)
            Result.success()
        } catch (e: Exception) {
            Log.e("DailyFetchWorker", "Daily topic sync failed: ${e.message}", e)
            Result.retry()
        }
    }
}
