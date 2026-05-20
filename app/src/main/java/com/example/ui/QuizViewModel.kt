package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.QuizRepository
import com.example.data.TopicEntity
import com.example.data.UserProgressEntity
import com.example.firebase.FirebaseManager
import com.example.widget.DailyQuizWidget
import com.example.work.WidgetTimerReceiver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class QuizViewModel(application: Application) : AndroidViewModel(application) {
    private val TAG = "QuizViewModel"
    private val database = AppDatabase.getInstance(application)
    private val repository = QuizRepository(application, database.quizDao)

    // Flow states
    val progressState: StateFlow<UserProgressEntity?> = repository.progressFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UserProgressEntity()
        )

    val currentTopics: StateFlow<List<TopicEntity>> = repository.allTopics
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Loading & Async UI states
    private val _authLoading = MutableStateFlow(false)
    val authLoading: StateFlow<Boolean> = _authLoading.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    init {
        // Run initial caching of topics immediately on load based on currently selected course
        viewModelScope.launch {
            try {
                // Initialize credentials from Firebase if already logged in from previous session
                val firebaseAuth = FirebaseManager.auth
                if (firebaseAuth != null && firebaseAuth.currentUser != null) {
                    val user = firebaseAuth.currentUser
                    repository.updateLoginState(user?.uid, user?.email)
                } else {
                    val progress = repository.getProgressSingle()
                    repository.cacheTopicsByCourse(progress.selectedCourse)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed initializing first view topics cache: ${e.message}")
            }
        }
    }

    /**
     * Firebase Email Account Registration
     */
    fun registerStudent(email: String, password: String, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        val auth = FirebaseManager.auth
        if (auth == null) {
            // Local offline demo mode signUp fallback
            viewModelScope.launch {
                repository.updateLoginState("demo_user_123", email)
                onSuccess()
            }
            return
        }

        _authLoading.value = true
        auth.createUserWithEmailAndPassword(email, password)
            .addOnSuccessListener { result ->
                _authLoading.value = false
                viewModelScope.launch {
                    val user = result.user
                    repository.updateLoginState(user?.uid, user?.email)
                    onSuccess()
                }
            }
            .addOnFailureListener { e ->
                _authLoading.value = false
                onFailure(e.localizedMessage ?: "Unknown registration failure")
            }
    }

    /**
     * Firebase Email Log In
     */
    fun loginStudent(email: String, password: String, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        val auth = FirebaseManager.auth
        if (auth == null) {
            // Local offline demo mode logIn fallback
            viewModelScope.launch {
                repository.updateLoginState("demo_user_123", email)
                onSuccess()
            }
            return
        }

        _authLoading.value = true
        auth.signInWithEmailAndPassword(email, password)
            .addOnSuccessListener { result ->
                _authLoading.value = false
                viewModelScope.launch {
                    val user = result.user
                    repository.updateLoginState(user?.uid, user?.email)
                    onSuccess()
                }
            }
            .addOnFailureListener { e ->
                _authLoading.value = false
                onFailure(e.localizedMessage ?: "Log In failed")
            }
    }

    /**
     * Sign Out and reset profile local statistics
     */
    fun logoutStudent() {
        FirebaseManager.auth?.signOut()
        viewModelScope.launch {
            repository.updateLoginState(null, null)
        }
    }

    /**
     * Update goals / selects learning course
     */
    fun selectCourseGoal(courseName: String) {
        viewModelScope.launch {
            repository.updateCourseGoal(courseName)
            _syncMessage.value = "Updated goal to $courseName!"
            // Instant widget force refresh
            DailyQuizWidget.triggerRefresh(getApplication())
        }
    }

    /**
     * Forces immediate random widget rotation
     */
    fun manualWidgetRotate() {
        viewModelScope.launch {
            repository.selectRandomActiveTopic()
            DailyQuizWidget.triggerRefresh(getApplication())
            _syncMessage.value = "Rotated widget topic randomly!"
        }
    }

    /**
     * Force stats backups to Cloud Firestore
     */
    fun forceSyncProgress() {
        viewModelScope.launch {
            val progress = repository.getProgressSingle()
            if (FirebaseManager.isFirebaseAvailable && progress.currentUserId != null) {
                FirebaseManager.saveProgressToFirestore(progress)
                _syncMessage.value = "Successfully synced progress to cloud!"
            } else {
                _syncMessage.value = "Local database updated! (Firebase Offline)"
            }
        }
    }

    fun clearSyncMessage() {
        _syncMessage.value = null
    }
}
