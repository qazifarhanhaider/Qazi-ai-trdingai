package com.example.overlay

import com.example.ai.ChartAnalysisResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface OverlayUiState {
    data object Collapsed : OverlayUiState
    data object Capturing : OverlayUiState
    data object Analyzing : OverlayUiState
    data class Result(val analysis: ChartAnalysisResult) : OverlayUiState
    data class Error(val message: String) : OverlayUiState
}

data class AgentRuntimeSnapshot(
    val isServiceRunning: Boolean = false,
    val hasActiveProjection: Boolean = false,
    val isDemoFloatingMode: Boolean = false,
    val isMainAppForeground: Boolean = false,
    val lastCaptureTimestampMs: Long = 0L,
    val overlayState: OverlayUiState = OverlayUiState.Collapsed
)

object AgentRuntimeState {
    private val _snapshot = MutableStateFlow(AgentRuntimeSnapshot())
    val snapshot: StateFlow<AgentRuntimeSnapshot> = _snapshot.asStateFlow()

    fun setServiceRunning(running: Boolean, demoOnly: Boolean = false) {
        _snapshot.value = _snapshot.value.copy(
            isServiceRunning = running,
            isDemoFloatingMode = if (running) demoOnly else false,
            hasActiveProjection = if (!running) false else _snapshot.value.hasActiveProjection,
            overlayState = if (!running) OverlayUiState.Collapsed else _snapshot.value.overlayState
        )
    }

    fun setProjectionActive(active: Boolean) {
        _snapshot.value = _snapshot.value.copy(
            hasActiveProjection = active,
            isDemoFloatingMode = if (active) false else _snapshot.value.isDemoFloatingMode
        )
    }

    fun setMainAppForeground(inForeground: Boolean) {
        _snapshot.value = _snapshot.value.copy(isMainAppForeground = inForeground)
    }

    fun recordCaptureTimestamp(timestampMs: Long) {
        _snapshot.value = _snapshot.value.copy(lastCaptureTimestampMs = timestampMs)
    }

    fun setOverlayState(state: OverlayUiState) {
        _snapshot.value = _snapshot.value.copy(overlayState = state)
    }
}
