package com.example.itv.video

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.itv.presentation.coaching.CoachingAutoStart
import com.example.itv.presentation.coaching.CoachingMonitorService

class VideoStudioActivity : ComponentActivity() {
    private var resumeCoaching = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        resumeCoaching = savedInstanceState?.getBoolean("resumeCoaching") == true
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Pine, surface = Paper, background = Paper)) {
                Studio()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        VideoCueService.connected?.clear()
        restoreCoaching()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("resumeCoaching", resumeCoaching)
    }

    private fun restoreCoaching() {
        if (resumeCoaching) {
            resumeCoaching = false
            CoachingAutoStart.sync(this)
        }
    }

    @Composable
    private fun Studio() {
        var page by rememberSaveable { mutableStateOf("intro") }
        var scene by rememberSaveable { mutableStateOf(Scenario()) }
        var sample by rememberSaveable { mutableStateOf(false) }
        var destination by rememberSaveable { mutableStateOf(Destination.SHORTS) }
        var prompt by rememberSaveable { mutableStateOf<String?>(null) }

        fun back() { page = if (page == "sample") "studio" else "intro" }
        BackHandler(enabled = page != "intro") { back() }
        fun open(target: Destination) {
            destination = target
            if (sample) { page = "sample"; return }
            val intent = targetIntent(target)
            val targetPackage = intent?.component?.packageName
            if (intent == null || targetPackage == null) { prompt = "missing"; return }
            val cue = scene.evaluate().cue
            val service = VideoCueService.connected
            if (cue != null && service == null) { prompt = "permission"; return }
            if (cue != null) service?.arm(targetPackage, cue) else service?.clear()
            try {
                // Only the simulated decision should appear during this external take.
                if (CoachingAutoStart.enabled(this)) {
                    resumeCoaching = stopService(Intent(this, CoachingMonitorService::class.java))
                }
                startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                service?.clear()
                restoreCoaching()
                prompt = "missing"
            } catch (_: SecurityException) {
                service?.clear()
                restoreCoaching()
                prompt = "missing"
            }
        }
        when (page) {
            "intro" -> IntroScreen { page = "studio" }
            "studio" -> ControlsScreen(scene, { scene = it }, sample, { sample = it }, ::open, ::back)
            "sample" -> SampleScreen(scene, destination, ::back)
        }
        if (prompt != null) {
            val permission = prompt == "permission"
            AlertDialog(onDismissRequest = { prompt = null },
                title = { Text(if (permission) "다른 앱 위에 말풍선 표시" else "페이지를 열 앱이 없어요") },
                text = { Text(if (permission) "접근성 설정에서 ‘ITV 촬영 말풍선’을 켠 뒤 돌아와 같은 버튼을 눌러 주세요. 샘플 화면에서는 바로 촬영할 수 있어요."
                    else "이 기기에서는 앱이나 브라우저가 링크를 열 수 없어요. 같은 조건으로 샘플을 열 수 있어요.") },
                confirmButton = { TextButton(onClick = {
                    prompt = null
                    if (permission) startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    else page = "sample"
                }) { Text(if (permission) "설정 열기" else "샘플 열기") } },
                dismissButton = { TextButton(onClick = {
                    prompt = null
                    if (permission) page = "sample"
                }) { Text(if (permission) "샘플로 보기" else "닫기") } }
            )
        }
    }

    private fun targetIntent(target: Destination): Intent? {
        val link = Intent(Intent.ACTION_VIEW, Uri.parse(target.url)).addCategory(Intent.CATEGORY_BROWSABLE)
        val handlers = packageManager.queryIntentActivities(link, PackageManager.MATCH_DEFAULT_ONLY)
        val preferred = handlers.firstOrNull { it.activityInfo.packageName == target.app }
        val default = packageManager.resolveActivity(link, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
        val handler = preferred ?: handlers.firstOrNull { it.activityInfo.packageName == default?.packageName }
            ?: handlers.firstOrNull() ?: return null
        return link.setClassName(handler.activityInfo.packageName, handler.activityInfo.name)
    }
}
