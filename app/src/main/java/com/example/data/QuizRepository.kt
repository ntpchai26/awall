package com.example.data

import android.content.Context
import android.util.Log
import com.example.firebase.FirebaseManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import java.util.UUID

class QuizRepository(private val context: Context, private val quizDao: QuizDao) {
    private val TAG = "QuizRepository"

    val progressFlow: Flow<UserProgressEntity?> = quizDao.getProgressFlow()
    val allTopics: Flow<List<TopicEntity>> = quizDao.getAllTopics()

    suspend fun getProgressSingle(): UserProgressEntity {
        return quizDao.getProgressSingle() ?: UserProgressEntity().also {
            quizDao.insertOrUpdateProgress(it)
        }
    }

    /**
     * Set user's course/goal. Updates profile and pulls new topics.
     */
    suspend fun updateCourseGoal(courseName: String) {
        val current = getProgressSingle()
        val updated = current.copy(
            selectedCourse = courseName,
            activeTopicId = null,
            lastAnsweredStatus = null,
            lastAnsweredOption = null
        )
        quizDao.insertOrUpdateProgress(updated)
        
        // Cache topics for this course immediately
        cacheTopicsByCourse(courseName)
    }

    /**
     * Download topics (Firestore or local fallback) and write to Room DB
     */
    suspend fun cacheTopicsByCourse(courseName: String) = withContext(Dispatchers.IO) {
        try {
            if (FirebaseManager.isFirebaseAvailable) {
                Log.d(TAG, "Trying Firebase fetch for: $courseName")
                val topics = FirebaseManager.fetchTopicsFromFirestore(courseName)
                if (topics.isNotEmpty()) {
                    quizDao.clearAllTopics()
                    quizDao.insertTopics(topics)
                    // Pick the first topic as active
                    selectRandomActiveTopic()
                    return@withContext
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Firebase fetch failed, falling back to offline: ${e.message}")
        }

        // Fallback or offline default topics
        Log.d(TAG, "Loading standard local offline topics for: $courseName")
        val localTopics = getOfflineTopics(courseName)
        quizDao.clearAllTopics()
        quizDao.insertTopics(localTopics)
        selectRandomActiveTopic()
    }

    /**
     * Select a random topic from the cached list and set as the active widget topic
     */
    suspend fun selectRandomActiveTopic(): TopicEntity? = withContext(Dispatchers.IO) {
        val progress = getProgressSingle()
        val topics = quizDao.getTopicsByCourse(progress.selectedCourse)
        if (topics.isEmpty()) return@withContext null

        // Avoid selecting the exact same topic back-to-back if we have multiple
        val filtered = if (topics.size > 1) {
            topics.filter { it.id != progress.activeTopicId }
        } else {
            topics
        }

        val selected = filtered.randomOrNull() ?: topics.random()
        
        val updated = progress.copy(
            activeTopicId = selected.id,
            lastAnsweredStatus = null,
            lastAnsweredOption = null
        )
        quizDao.insertOrUpdateProgress(updated)
        
        Log.d(TAG, "Rotated active topic to: ${selected.question}")
        selected
    }

    /**
     * Grade the answered option from the widget.
     * Updates point metrics, increases daily streak if correct, resets streak if wrong,
     * updates Firestore.
     */
    suspend fun submitWidgetAnswer(selectedOption: String): Boolean = withContext(Dispatchers.IO) {
        val progress = getProgressSingle()
        val topicId = progress.activeTopicId ?: return@withContext false
        val topic = quizDao.getTopicById(topicId) ?: return@withContext false

        val isCorrect = selectedOption.trim().uppercase() == topic.correctAnswer.trim().uppercase()
        val pointsGained = if (isCorrect) 10 else 0
        val newStreak = if (isCorrect) progress.streak + 1 else 0

        val updatedProgress = progress.copy(
            points = progress.points + pointsGained,
            streak = newStreak,
            lastAnsweredStatus = if (isCorrect) "CORRECT" else "INCORRECT",
            lastAnsweredOption = selectedOption,
            lastAnsweredTime = System.currentTimeMillis()
        )

        quizDao.insertOrUpdateProgress(updatedProgress)

        // Upload statistical sync to Firebase
        if (FirebaseManager.isFirebaseAvailable && progress.currentUserId != null) {
            FirebaseManager.saveProgressToFirestore(updatedProgress)
        }

        isCorrect
    }

    /**
     * Set credentials in Room progress and sync to Firestore.
     */
    suspend fun updateLoginState(uid: String?, email: String?) {
        val progress = getProgressSingle()
        var updated = progress.copy(
            currentUserId = uid,
            currentUserEmail = email
        )
        
        // If logged in, look up existing stats from Firestore
        if (uid != null) {
            val stats = FirebaseManager.fetchProgressFromFirestore(uid)
            if (stats != null) {
                val fbCourse = stats["selected_course"] as? String ?: progress.selectedCourse
                val fbStreak = (stats["streak"] as? Long)?.toInt() ?: progress.streak
                val fbPoints = (stats["points"] as? Long)?.toInt() ?: progress.points
                
                updated = updated.copy(
                    selectedCourse = fbCourse,
                    streak = fbStreak,
                    points = fbPoints
                )
            }
        }
        
        quizDao.insertOrUpdateProgress(updated)
        if (uid != null) {
            cacheTopicsByCourse(updated.selectedCourse)
        }
    }

    /**
     * Mock offline infographics bank for testing.
     * High-quality content which serves as visual learning indicators.
     */
    private fun getOfflineTopics(courseName: String): List<TopicEntity> {
        return when (courseName) {
            "SSC Exam" -> listOf(
                TopicEntity(
                    id = "ssc_1",
                    courseName = "SSC Exam",
                    imageUrl = "https://images.unsplash.com/photo-1541829019-259276a7f013?w=500&auto=format&fit=crop",
                    question = "Which article of the Indian Constitution is known as the 'Heart and Soul' of the Constitution?",
                    optionA = "Article 14 - Equality Right",
                    optionB = "Article 19 - Freedom",
                    optionC = "Article 21 - Right to Life",
                    optionD = "Article 32 - Constitutional Remedies",
                    correctAnswer = "D"
                ),
                TopicEntity(
                    id = "ssc_2",
                    courseName = "SSC Exam",
                    imageUrl = "https://images.unsplash.com/photo-1451187580459-43490279c0fa?w=500&auto=format&fit=crop",
                    question = "Which is the largest gland in the human body?",
                    optionA = "Thyroid",
                    optionB = "Liver",
                    optionC = "Pancreas",
                    optionD = "Pituitary",
                    correctAnswer = "B"
                ),
                TopicEntity(
                    id = "ssc_3",
                    courseName = "SSC Exam",
                    imageUrl = "https://images.unsplash.com/photo-1507679799987-c73779587ccf?w=500&auto=format&fit=crop",
                    question = "Where is the headquarters of the World Trade Organization (WTO) located?",
                    optionA = "Geneva, Switzerland",
                    optionB = "Paris, France",
                    optionC = "New York, USA",
                    optionD = "Rome, Italy",
                    correctAnswer = "A"
                ),
                TopicEntity(
                    id = "ssc_4",
                    courseName = "SSC Exam",
                    imageUrl = "https://images.unsplash.com/photo-1461360370896-922624d12aa1?w=500&auto=format&fit=crop",
                    question = "Who was the founder of the Maurya Empire?",
                    optionA = "Ashoka",
                    optionB = "Chandragupta Maurya",
                    optionC = "Bindusara",
                    optionD = "Harsha",
                    correctAnswer = "B"
                ),
                TopicEntity(
                    id = "ssc_5",
                    courseName = "SSC Exam",
                    imageUrl = "https://images.unsplash.com/photo-1506744038136-46273834b3fb?w=500&auto=format&fit=crop",
                    question = "Which river flows through the Grand Canyon?",
                    optionA = "Mississippi River",
                    optionB = "Colorado River",
                    optionC = "Columbia River",
                    optionD = "Hudson River",
                    correctAnswer = "B"
                )
            )
            "Class 10 History" -> listOf(
                TopicEntity(
                    id = "hist_1",
                    courseName = "Class 10 History",
                    imageUrl = "https://images.unsplash.com/photo-1564507592333-c60657eea523?w=500&auto=format&fit=crop",
                    question = "In which year did the French Revolution begin?",
                    optionA = "1776",
                    optionB = "1789",
                    optionC = "1799",
                    optionD = "1815",
                    correctAnswer = "B"
                ),
                TopicEntity(
                    id = "hist_2",
                    courseName = "Class 10 History",
                    imageUrl = "https://images.unsplash.com/photo-1599733589046-9b8308b5b50d?w=500&auto=format&fit=crop",
                    question = "Who wrote the famous book 'Hind Swaraj' in 1909?",
                    optionA = "Mahatma Gandhi",
                    optionB = "Jawaharlal Nehru",
                    optionC = "Subhas Chandra Bose",
                    optionD = "Bal Gangadhar Tilak",
                    correctAnswer = "A"
                ),
                TopicEntity(
                    id = "hist_3",
                    courseName = "Class 10 History",
                    imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=500&auto=format&fit=crop",
                    question = "Where did Mahatma Gandhi launch the Civil Disobedience Movement?",
                    optionA = "Champaran",
                    optionB = "Dandi",
                    optionC = "Satyagraha Ashram",
                    optionD = "Chauri Chaura",
                    correctAnswer = "B"
                ),
                TopicEntity(
                    id = "hist_4",
                    courseName = "Class 10 History",
                    imageUrl = "https://images.unsplash.com/photo-1572116469696-31de0f17cc34?w=500&auto=format&fit=crop",
                    question = "Germany was unified in 1871 under the leadership of which statesman?",
                    optionA = "Otto von Bismarck",
                    optionB = "Kaiser Wilhelm I",
                    optionC = "Napoleon Bonaparte",
                    optionD = "Garibaldi",
                    correctAnswer = "A"
                ),
                TopicEntity(
                    id = "hist_5",
                    courseName = "Class 10 History",
                    imageUrl = "https://images.unsplash.com/photo-1507842217343-583bb7270b66?w=500&auto=format&fit=crop",
                    question = "What was the main reason for calling off the Non-Cooperation Movement in 1922?",
                    optionA = "Swarajist opposition",
                    optionB = "Chauri Chaura violent clash",
                    optionC = "Round Table Conference failure",
                    optionD = "Jallianwala Bagh massacre",
                    correctAnswer = "B"
                )
            )
            else -> listOf(
                TopicEntity(
                    id = "gen_1",
                    courseName = "General Knowledge",
                    imageUrl = "https://images.unsplash.com/photo-1614064641938-3bbee52942c7?w=500&auto=format&fit=crop",
                    question = "What is the capital city of Japan?",
                    optionA = "Kyoto",
                    optionB = "Osaka",
                    optionC = "Tokyo",
                    optionD = "Hiroshima",
                    correctAnswer = "C"
                ),
                TopicEntity(
                    id = "gen_2",
                    courseName = "General Knowledge",
                    imageUrl = "https://images.unsplash.com/photo-1451187580459-43490279c0fa?w=500&auto=format&fit=crop",
                    question = "Which element has the chemical symbol 'O'?",
                    optionA = "Gold",
                    optionB = "Oxygen",
                    optionC = "Osmium",
                    optionD = "Opal",
                    correctAnswer = "B"
                )
            )
        }
    }
}
