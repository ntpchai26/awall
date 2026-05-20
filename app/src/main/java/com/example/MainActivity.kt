package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.example.ui.QuizViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CourseScreen
import com.example.ui.screens.ScoreboardScreen
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    private val viewModel: QuizViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        setContent {
            MyApplicationTheme {
                val progress by viewModel.progressState.collectAsState()
                val topics by viewModel.currentTopics.collectAsState()
                val syncMessage by viewModel.syncMessage.collectAsState()

                // Toast-effect for state synchronicities
                LaunchedEffect(syncMessage) {
                    syncMessage?.let {
                        Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show()
                        viewModel.clearSyncMessage()
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF0F172A) // Slate background
                ) {
                    val progressValue = progress
                    if (progressValue == null || progressValue.currentUserId == null) {
                        // User is NOT logged in - show Auth screen
                        AuthScreen(viewModel = viewModel) {
                            Toast.makeText(this, "Success! Welcome student.", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        // Logged-in Core App Container Screen
                        var activeTab by remember { mutableStateOf(0) }
                        
                        Scaffold(
                            topBar = {
                                CenterAlignedTopAppBar(
                                    title = {
                                        Text(
                                            text = "Daily MicroPrep",
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    },
                                    actions = {
                                        IconButton(onClick = { viewModel.logoutStudent() }) {
                                            Icon(
                                                imageVector = Icons.Default.ExitToApp,
                                                contentDescription = "Log Out",
                                                tint = Color(0xFFEF4444)
                                            )
                                        }
                                    },
                                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                        containerColor = Color(0xFF1E293B)
                                    )
                                )
                            },
                            bottomBar = {
                                NavigationBar(
                                    containerColor = Color(0xFF1E293B)
                                ) {
                                    NavigationBarItem(
                                        selected = activeTab == 0,
                                        onClick = { activeTab = 0 },
                                        icon = { Icon(Icons.Default.List, contentDescription = "Goals") },
                                        label = { Text("Goal Course", fontWeight = FontWeight.Bold) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Color.White,
                                            unselectedIconColor = Color(0xFF94A3B8),
                                            indicatorColor = Color(0xFF2563EB)
                                        )
                                    )
                                    NavigationBarItem(
                                        selected = activeTab == 1,
                                        onClick = { activeTab = 1 },
                                        icon = { Icon(Icons.Default.Star, contentDescription = "Scoreboard") },
                                        label = { Text("Scoreboard", fontWeight = FontWeight.Bold) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Color.White,
                                            unselectedIconColor = Color(0xFF94A3B8),
                                            indicatorColor = Color(0xFF2563EB)
                                        )
                                    )
                                }
                            },
                            containerColor = Color(0xFF0F172A)
                        ) { innerPadding ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding),
                                color = Color(0xFF0F172A)
                            ) {
                                when (activeTab) {
                                    0 -> CourseScreen(viewModel = viewModel, progress = progressValue)
                                    1 -> ScoreboardScreen(viewModel = viewModel, progress = progressValue, cachedTopics = topics)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
