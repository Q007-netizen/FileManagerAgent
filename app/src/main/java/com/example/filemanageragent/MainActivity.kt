package com.example.filemanageragent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.filemanageragent.ui.FileManagerApp
import com.example.filemanageragent.ui.theme.FileManagerAgentTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FileManagerAgentTheme {
                FileManagerApp((application as FileManagerApplication).container)
            }
        }
    }
}
