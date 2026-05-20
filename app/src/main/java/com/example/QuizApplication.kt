package com.example

import android.app.Application
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.firebase.FirebaseManager
import com.example.work.DailyFetchWorker
import com.example.work.WidgetTimerReceiver
import java.util.concurrent.TimeUnit

class QuizApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Log.d("QuizApplication", "Initializing Daily Prep application dependencies...")
        
        // Initialize programmatic Firebase check
        FirebaseManager.initialize(this)
        
        // Schedule periodic fetch request (once-a-day sync) to load fresh collections
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
                
            val dailySyncRequest = PeriodicWorkRequestBuilder<DailyFetchWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
                
            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "DailyFetchSync",
                ExistingPeriodicWorkPolicy.KEEP,
                dailySyncRequest
            )
            Log.d("QuizApplication", "Periodic WorkManager enqueued successfully.")
        } catch (e: Exception) {
            Log.e("QuizApplication", "Failed to enqueue WorkManager task: ${e.message}")
        }
        
        // Boot up our cyclic 60-second widget rotation system!
        try {
            WidgetTimerReceiver.scheduleNextAlarm(this)
        } catch (e: Exception) {
            Log.e("QuizApplication", "Failed to start 60s rotation clock: ${e.message}")
        }
    }
}
