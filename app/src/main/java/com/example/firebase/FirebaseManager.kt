package com.example.firebase

import android.content.Context
import android.util.Log
import com.example.data.TopicEntity
import com.example.data.UserProgressEntity
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.tasks.await

object FirebaseManager {
    private const val TAG = "FirebaseManager"
    
    var isFirebaseAvailable: Boolean = false
        private set
        
    fun initialize(context: Context) {
        try {
            // Check if Firebase is already initialized
            val apps = FirebaseApp.getApps(context)
            if (apps.isNotEmpty()) {
                isFirebaseAvailable = true
                Log.d(TAG, "Firebase already initialized.")
                return
            }
            
            // Programmatic Firebase initialization
            FirebaseApp.initializeApp(context)
            isFirebaseAvailable = true
            Log.d(TAG, "Firebase initialized successfully.")
        } catch (e: Exception) {
            isFirebaseAvailable = false
            Log.w(TAG, "Firebase initialization failed: Normal if google-services.json is missing. Falling back to local mode. ${e.message}")
        }
    }
    
    val auth: FirebaseAuth?
        get() = if (isFirebaseAvailable) {
            try { FirebaseAuth.getInstance() } catch (e: Exception) { null }
        } else null
        
    val firestore: FirebaseFirestore?
        get() = if (isFirebaseAvailable) {
            try { FirebaseFirestore.getInstance() } catch (e: Exception) { null }
        } else null

    val storage: FirebaseStorage?
        get() = if (isFirebaseAvailable) {
            try { FirebaseStorage.getInstance() } catch (e: Exception) { null }
        } else null

    /**
     * Fetch topics from Firebase Firestore collection 'daily_topics'
     */
    suspend fun fetchTopicsFromFirestore(courseName: String): List<TopicEntity> {
        val db = firestore ?: throw IllegalStateException("Firestore is not available")
        return try {
            val snapshot = db.collection("daily_topics")
                .whereEqualTo("course_name", courseName)
                .limit(10)
                .get()
                .await()
            
            snapshot.documents.mapNotNull { doc ->
                val id = doc.id
                val cName = doc.getString("course_name") ?: courseName
                val imageUrl = doc.getString("image_url") ?: ""
                val question = doc.getString("question") ?: ""
                
                // Read options safely
                @Suppress("UNCHECKED_CAST")
                val optionsList = doc.get("options") as? List<String>
                val optionA = optionsList?.getOrNull(0) ?: doc.getString("option_a") ?: ""
                val optionB = optionsList?.getOrNull(1) ?: doc.getString("option_b") ?: ""
                val optionC = optionsList?.getOrNull(2) ?: doc.getString("option_c") ?: ""
                val optionD = optionsList?.getOrNull(3) ?: doc.getString("option_d") ?: ""
                
                val correctAnswer = doc.getString("correct_answer") ?: "A"
                
                if (question.isNotEmpty()) {
                    TopicEntity(
                        id = id,
                        courseName = cName,
                        imageUrl = imageUrl,
                        question = question,
                        optionA = optionA,
                        optionB = optionB,
                        optionC = optionC,
                        optionD = optionD,
                        correctAnswer = correctAnswer
                    )
                } else null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching topics from Firestore: ${e.message}", e)
            throw e
        }
    }

    /**
     * Upload user progress to Cloud Firestore.
     * Profile in collection 'users_profiles' with doc value containing score elements.
     */
    suspend fun saveProgressToFirestore(progress: UserProgressEntity) {
        val db = firestore ?: return
        val currentUserId = progress.currentUserId ?: auth?.currentUser?.uid ?: return
        
        try {
            val data = mapOf(
                "selected_course" to progress.selectedCourse,
                "streak" to progress.streak,
                "points" to progress.points,
                "last_sync" to System.currentTimeMillis(),
                "email" to (progress.currentUserEmail ?: auth?.currentUser?.email ?: "")
            )
            
            db.collection("users_profiles")
                .document(currentUserId)
                .set(data)
                .await()
            Log.d(TAG, "Uploaded user progress successfully to Firestore.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed syncing to Firestore: ${e.message}")
        }
    }

    /**
     * Download User Profile from Firestore.
     */
    suspend fun fetchProgressFromFirestore(userId: String): Map<String, Any>? {
        val db = firestore ?: return null
        return try {
            val doc = db.collection("users_profiles")
                .document(userId)
                .get()
                .await()
            if (doc.exists()) doc.data else null
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching user progress: ${e.message}")
            null
        }
    }
}
