package com.example.itv.video

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import com.example.itv.presentation.jev.JevTestActivity

class VideoStudioActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Pine, background = Paper)) {
                IntroScreen {
                    startActivity(Intent(this, JevTestActivity::class.java)
                        .putExtra(JevTestActivity.OPEN_CONTEXT_EDITOR, true))
                }
            }
        }
    }
}
