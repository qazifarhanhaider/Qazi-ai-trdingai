package com.example.capture

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import com.example.overlay.FloatingAssistantService

class ProjectionPromptActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val analyzeAfterGrant = intent.getBooleanExtra(EXTRA_ANALYZE_AFTER_GRANT, false)
        setContent {
            val launcher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                    val serviceIntent = FloatingAssistantService.createStartWithProjectionIntent(
                        context = this,
                        resultCode = result.resultCode,
                        resultData = result.data!!,
                        triggerAnalysisImmediately = analyzeAfterGrant
                    )
                    ContextCompat.startForegroundService(this, serviceIntent)
                }
                finish()
            }

            LaunchedEffect(Unit) {
                val projectionManager = getSystemService(MediaProjectionManager::class.java)
                launcher.launch(projectionManager.createScreenCaptureIntent())
            }
        }
    }

    companion object {
        private const val EXTRA_ANALYZE_AFTER_GRANT = "extra_analyze_after_grant"

        fun createIntent(context: Context, analyzeAfterGrant: Boolean = false): Intent {
            return Intent(context, ProjectionPromptActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(EXTRA_ANALYZE_AFTER_GRANT, analyzeAfterGrant)
            }
        }
    }
}
