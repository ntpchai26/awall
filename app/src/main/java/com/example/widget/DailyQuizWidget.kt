package com.example.widget

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.updateAll
import androidx.glance.appwidget.provideContent
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.launch
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.data.AppDatabase
import com.example.data.QuizRepository
import com.example.data.TopicEntity
import com.example.data.UserProgressEntity

class DailyQuizWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = AppDatabase.getInstance(context)
        val progress = db.quizDao.getProgressSingle() ?: UserProgressEntity()
        val topic = progress.activeTopicId?.let { db.quizDao.getTopicById(it) }

        provideContent {
            QuizWidgetLayout(progress, topic)
        }
    }

    companion object {
        fun triggerRefresh(context: Context) {
            val intent = Intent(context, DailyQuizWidgetReceiver::class.java).apply {
                action = "android.appwidget.action.APPWIDGET_UPDATE"
            }
            context.sendBroadcast(intent)
        }
    }
}

class DailyQuizWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DailyQuizWidget()
    
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        Log.d("DailyQuizWidgetReceiver", "OnReceive update triggered.")
        
        // Kick off update
        val appWidgetManager = GlanceAppWidgetManager(context)
        val goAsync = goAsync()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                DailyQuizWidget().updateAll(context)
            } catch (e: Exception) {
                Log.e("DailyQuizWidgetReceiver", "Failed updating widget: ${e.message}")
            } finally {
                goAsync.finish()
            }
        }
    }
}

@Composable
fun QuizWidgetLayout(progress: UserProgressEntity, topic: TopicEntity?) {
    // Beautiful elegant dark-blue learning slate container
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(12.dp)
            .background(ColorProvider(Color(0xFF0F172A))), // Slate Dark
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
        verticalAlignment = Alignment.Vertical.Top
    ) {
        // App / Meta Header
        Row(
            modifier = GlanceModifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Text(
                text = progress.selectedCourse.uppercase(),
                style = TextStyle(
                    color = ColorProvider(Color(0xFF60A5FA)), // Sky light blue
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                modifier = GlanceModifier.padding(end = 4.dp)
            )
            
            Spacer(modifier = GlanceModifier.defaultWeight())
            
            Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                Text(
                    text = "🔥 ${progress.streak}",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFF97316)), // Rich Amber
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = " | ⭐ ${progress.points}",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFFACC15)), // Yellow
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        // Horizontal Rule/Divider
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(1.dp)
                .background(ColorProvider(Color(0xFF334155))) // Slate Border
        ) {}

        Spacer(modifier = GlanceModifier.height(8.dp))

        if (topic == null) {
            // Widget Empty Setup View
            Column(
                modifier = GlanceModifier.fillMaxSize().padding(8.dp),
                horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Text(
                    text = "No Daily Topic Loaded",
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                Text(
                    text = "Launch app & select your goal course to activate learning rotation feed.",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFF94A3B8)),
                        fontSize = 11.sp
                    ),
                    modifier = GlanceModifier.padding(horizontal = 8.dp)
                )
            }
        } else {
            // Active Quiz Core Layout
            Column(
                modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                verticalAlignment = Alignment.Vertical.Top
            ) {
                // Topic Question
                Text(
                    text = topic.question,
                    maxLines = 3,
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = GlanceModifier.fillMaxWidth().padding(bottom = 8.dp)
                )

                // Render dynamic status banner instead of option options if answered!
                if (progress.lastAnsweredStatus != null) {
                    val isCorrect = progress.lastAnsweredStatus == "CORRECT"
                    val bannerBg = if (isCorrect) Color(0xFF065F46) else Color(0xFF7F1D1D) // Green vs Red Slates
                    val bannerText = if (isCorrect) {
                        "✅ Correct! (+10 pts)"
                    } else {
                        "❌ Incorrect! Correct option: ${topic.correctAnswer}"
                    }
                    
                    Column(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .background(ColorProvider(bannerBg))
                            .padding(8.dp),
                        horizontalAlignment = Alignment.Horizontal.CenterHorizontally
                    ) {
                        Text(
                            text = bannerText,
                            style = TextStyle(
                                color = ColorProvider(Color.White),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Text(
                            text = "A: ${topic.optionA.take(18)}... | B: ${topic.optionB.take(18)}...",
                            style = TextStyle(
                                color = ColorProvider(Color(0xFFE2E8F0)),
                                fontSize = 10.sp
                            )
                        )
                        Text(
                            text = "C: ${topic.optionC.take(18)}... | D: ${topic.optionD.take(18)}...",
                            style = TextStyle(
                                color = ColorProvider(Color(0xFFE2E8F0)),
                                fontSize = 10.sp
                            )
                        )
                        Spacer(modifier = GlanceModifier.height(6.dp))
                        Text(
                            text = "Next topic rotating in under 60 seconds.",
                            style = TextStyle(
                                color = ColorProvider(Color(0xFFCBD5E1)),
                                fontSize = 9.sp
                            )
                        )
                    }
                } else {
                    // Answer Options Interaction Buttons
                    Column(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            Box(modifier = GlanceModifier.defaultWeight().padding(end = 4.dp)) {
                                Button(
                                    text = "A. " + topic.optionA.take(16),
                                    onClick = actionRunCallback<OptionClickCallback>(
                                        actionParametersOf(PARAMETER_OPTION to "A")
                                    ),
                                    modifier = GlanceModifier.fillMaxWidth()
                                )
                            }
                            Box(modifier = GlanceModifier.defaultWeight().padding(start = 4.dp)) {
                                Button(
                                    text = "B. " + topic.optionB.take(16),
                                    onClick = actionRunCallback<OptionClickCallback>(
                                        actionParametersOf(PARAMETER_OPTION to "B")
                                    ),
                                    modifier = GlanceModifier.fillMaxWidth()
                                )
                            }
                        }
                        
                        Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            Box(modifier = GlanceModifier.defaultWeight().padding(end = 4.dp)) {
                                Button(
                                    text = "C. " + topic.optionC.take(16),
                                    onClick = actionRunCallback<OptionClickCallback>(
                                        actionParametersOf(PARAMETER_OPTION to "C")
                                    ),
                                    modifier = GlanceModifier.fillMaxWidth()
                                )
                            }
                            Box(modifier = GlanceModifier.defaultWeight().padding(start = 4.dp)) {
                                Button(
                                    text = "D. " + topic.optionD.take(16),
                                    onClick = actionRunCallback<OptionClickCallback>(
                                        actionParametersOf(PARAMETER_OPTION to "D")
                                    ),
                                    modifier = GlanceModifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// Action Parameter definition
val PARAMETER_OPTION = ActionParameters.Key<String>("selected_option")

class OptionClickCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val selected = parameters[PARAMETER_OPTION] ?: return
        Log.d("OptionClickCallback", "Selected option on widget: $selected")
        
        try {
            val db = AppDatabase.getInstance(context)
            val repo = QuizRepository(context, db.quizDao)
            
            // Grade user response
            repo.submitWidgetAnswer(selected)
            
            // Instantly tell Glance to redraw with score and status banner
            DailyQuizWidget().updateAll(context)
            
        } catch (e: Exception) {
            Log.e("OptionClickCallback", "Grading action failed: ${e.message}")
        }
    }
}
