package com.example.apkhub

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                var tab by remember { mutableIntStateOf(0) }
                var openProject by remember { mutableStateOf<String?>(null) }

                val project = openProject
                if (project != null) {
                    EditorScreen(project, onBack = { openProject = null })
                } else {
                    Scaffold(
                        bottomBar = {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = tab == 0, onClick = { tab = 0 },
                                    icon = {}, label = { Text("التطبيقات") }
                                )
                                NavigationBarItem(
                                    selected = tab == 1, onClick = { tab = 1 },
                                    icon = {}, label = { Text("المشاريع") }
                                )
                            }
                        }
                    ) { padding ->
                        Box(Modifier.padding(padding)) {
                            if (tab == 0) HubScreen()
                            else ProjectsScreen(onOpen = { openProject = it })
                        }
                    }
                }
            }
        }
    }
}
