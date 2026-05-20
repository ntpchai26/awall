package com.example.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.AppDatabase
import com.example.data.QuizRepository
import com.example.widget.DailyQuizWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WidgetTimerReceiver : BroadcastReceiver() {
    private val TAG = "WidgetTimerReceiver"

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "Alarm triggered! Rotating daily prep widget topic...")
        
        // Go async to access Room database
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getInstance(context)
                val repo = QuizRepository(context, db.quizDao)
                
                // Select random active topic
                repo.selectRandomActiveTopic()
                
                // Tell Glance to refresh
                DailyQuizWidget.triggerRefresh(context)
                
            } catch (e: Exception) {
                Log.e(TAG, "Error in alarm trigger: ${e.message}", e)
            } finally {
                // Schedule the next alarm exactly 60 seconds from now
                scheduleNextAlarm(context)
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val ALARM_INTERVAL_MS = 60000L // 60 seconds
        const val ACTION_ALARM_TICK = "com.example.ACTION_ALARM_TICK"

        fun scheduleNextAlarm(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, WidgetTimerReceiver::class.java).apply {
                action = ACTION_ALARM_TICK
            }
            
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val triggerAtMs = System.currentTimeMillis() + ALARM_INTERVAL_MS

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMs,
                        pendingIntent
                    )
                } else {
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMs,
                        pendingIntent
                    )
                }
                Log.d("WidgetTimerReceiver", "Scheduled next 60s rotation alarm.")
            } catch (e: SecurityException) {
                // If special exact alarm permission is missing, fall back to default inexact helper
                alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMs,
                    pendingIntent
                )
                Log.w("WidgetTimerReceiver", "SecurityException setExact; fell back to inexact set: ${e.message}")
            }
        }

        fun cancelAlarm(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, WidgetTimerReceiver::class.java).apply {
                action = ACTION_ALARM_TICK
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                0,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                Log.d("WidgetTimerReceiver", "Cancelled existing rotation alarm.")
            }
        }
    }
}
