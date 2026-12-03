package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.call.CallUiState
import com.example.data.CallType
import com.example.data.VideoCallSession
import kotlinx.coroutines.delay
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

/**
 * Floating incoming call invitation card displayed over any active tab.
 */
@Composable
fun IncomingCallBanner(
    session: VideoCallSession,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isVideo = session.resolvedType() == CallType.VIDEO
    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("incoming_call_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.callerName.ifBlank { "Pasangan" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isVideo) "Video Call Masuk • P2P Privat" else "Panggilan Suara Masuk • P2P Privat",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onDecline,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("decline_call_button")
            ) {
                Icon(Icons.Rounded.CallEnd, contentDescription = "Tolak panggilan")
            }
            IconButton(
                onClick = onAccept,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("accept_call_button")
            ) {
                Icon(
                    imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                    contentDescription = "Terima panggilan"
                )
            }
        }
    }
}

/**
 * Full-screen peer-to-peer WebRTC video/voice call overlay with PiP local preview and call controls.
 */
@Composable
fun ActiveVideoCallOverlay(
    callState: CallUiState,
    autoEndRemainingSec: Long? = null,
    isInSystemPipMode: Boolean = false,
    onSetAutoEndTimer: (Int?) -> Unit = {},
    onMinimize: () -> Unit = {},
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEndCall: () -> Unit
) {
    val isVideoCall = callState.callType == CallType.VIDEO
    var elapsedSec by remember(callState.connectedAtMs) { mutableLongStateOf(0L) }
    var showTimerDialog by remember { mutableStateOf(false) }

    LaunchedEffect(callState.isConnected, callState.connectedAtMs) {
        if (callState.isConnected && callState.connectedAtMs > 0L) {
            while (true) {
                elapsedSec = ((System.currentTimeMillis() - callState.connectedAtMs) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        } else {
            elapsedSec = 0L
        }
    }

    val durationOrStatus = if (callState.isConnected) {
        val mins = elapsedSec / 60L
        val secs = elapsedSec % 60L
        String.format("%02d:%02d", mins, secs)
    } else {
        callState.statusText.ifBlank { "Menghubungkan…" }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF2B1D1B), Color(0xFF171110))
                )
            )
            .testTag("active_video_call_overlay")
    ) {
        // Remote Video Surface (full-bleed) or Warm Romantic Voice/Waiting Canvas
        if (isVideoCall && callState.remoteVideoTrack != null && callState.eglContext != null) {
            WebRtcVideoRenderer(
                videoTrack = callState.remoteVideoTrack,
                eglContext = callState.eglContext,
                mirror = false,
                isOverlay = false,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    modifier = Modifier.size(116.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }
                Text(
                    text = callState.partnerName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = durationOrStatus,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.8f)
                )
            }
        }

        // Top Gradient Scrim + Partner Header
        if (!isInSystemPipMode) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onMinimize,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("call_minimize_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Perkecil panggilan"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = callState.partnerName,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${callState.callType.label} • $durationOrStatus",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "P2P Privat",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Auto-End Call Countdown Pill (Top-Start below header)
        if (!isInSystemPipMode && autoEndRemainingSec != null) {
            val remMins = autoEndRemainingSec / 60L
            val remSecs = autoEndRemainingSec % 60L
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xCC241A18),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(top = 74.dp, start = 18.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = String.format("Mati otomatis %02d:%02d", remMins, remSecs),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }
        }

        // Local Camera Floating Picture-in-Picture (PiP)
        if (!isInSystemPipMode && isVideoCall && callState.isCameraEnabled && callState.localVideoTrack != null && callState.eglContext != null) {
            Card(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.5f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 74.dp, end = 16.dp)
                    .width(114.dp)
                    .height(162.dp)
                    .testTag("local_video_pip")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    WebRtcVideoRenderer(
                        videoTrack = callState.localVideoTrack,
                        eglContext = callState.eglContext,
                        mirror = true,
                        isOverlay = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Bottom Controls Bar
        if (!isInSystemPipMode) {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = Color(0xCC241A18),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 22.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallControlCircle(
                        icon = if (callState.isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (callState.isMicMuted) "Nyalakan mikrofon" else "Bisukan mikrofon",
                        active = !callState.isMicMuted,
                        onClick = onToggleMic,
                        testTag = "call_toggle_mic_button"
                    )

                    if (isVideoCall) {
                        CallControlCircle(
                            icon = if (callState.isCameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            contentDescription = if (callState.isCameraEnabled) "Matikan kamera" else "Nyalakan kamera",
                            active = callState.isCameraEnabled,
                            onClick = onToggleCamera,
                            testTag = "call_toggle_camera_button"
                        )
                        CallControlCircle(
                            icon = Icons.Rounded.Cameraswitch,
                            contentDescription = "Ganti kamera depan/belakang",
                            active = true,
                            onClick = onSwitchCamera,
                            testTag = "call_switch_camera_button"
                        )
                    }

                    CallControlCircle(
                        icon = if (callState.isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.Hearing,
                        contentDescription = if (callState.isSpeakerOn) "Matikan speaker" else "Aktifkan speaker",
                        active = callState.isSpeakerOn,
                        onClick = onToggleSpeaker,
                        testTag = "call_toggle_speaker_button"
                    )

                    CallControlCircle(
                        icon = Icons.Rounded.Timer,
                        contentDescription = "Timer mati otomatis",
                        active = autoEndRemainingSec != null,
                        onClick = { showTimerDialog = true },
                        testTag = "call_auto_end_timer_button"
                    )

                    IconButton(
                        onClick = onEndCall,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("call_end_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "Akhiri panggilan",
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }

        if (showTimerDialog) {
            AlertDialog(
                onDismissRequest = { showTimerDialog = false },
                title = { Text("Timer Matiin Panggilan") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Pilih durasi sebelum panggilan otomatis diakhiri:",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        listOf(15, 30, 45, 60).forEach { mins ->
                            OutlinedButton(
                                onClick = {
                                    onSetAutoEndTimer(mins)
                                    showTimerDialog = false
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("$mins menit")
                            }
                        }
                        if (autoEndRemainingSec != null) {
                            TextButton(
                                onClick = {
                                    onSetAutoEndTimer(null)
                                    showTimerDialog = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Matikan Timer", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showTimerDialog = false }) {
                        Text("Tutup")
                    }
                }
            )
        }
    }
}

/**
 * Compact floating in-app window when the user minimizes an active call to browse tabs.
 */
@Composable
fun MinimizedCallPipOverlay(
    callState: CallUiState,
    onExpand: () -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isVideoCall = callState.callType == CallType.VIDEO
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF241A18)),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 68.dp, end = 14.dp)
            .width(126.dp)
            .height(if (isVideoCall) 176.dp else 96.dp)
            .clickable(onClick = onExpand)
            .testTag("minimized_call_pip")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (isVideoCall && callState.remoteVideoTrack != null && callState.eglContext != null) {
                WebRtcVideoRenderer(
                    videoTrack = callState.remoteVideoTrack,
                    eglContext = callState.eglContext,
                    mirror = false,
                    isOverlay = true,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = callState.partnerName,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (callState.isConnected) "Terhubung" else "Menghubungkan…",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1
                    )
                }
            }

            IconButton(
                onClick = onExpand,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.45f),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInFull,
                    contentDescription = "Perbesar panggilan",
                    modifier = Modifier.size(15.dp)
                )
            }

            IconButton(
                onClick = onEndCall,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CallEnd,
                    contentDescription = "Akhiri panggilan",
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun CallControlCircle(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (active) Color.White.copy(alpha = 0.2f) else Color.White,
            contentColor = if (active) Color.White else Color(0xFF2B1D1B)
        ),
        modifier = Modifier
            .size(50.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun WebRtcVideoRenderer(
    videoTrack: VideoTrack,
    eglContext: EglBase.Context,
    mirror: Boolean,
    isOverlay: Boolean,
    modifier: Modifier = Modifier
) {
    var rendererRef: SurfaceViewRenderer? by remember { androidx.compose.runtime.mutableStateOf(null) }
    var boundTrack: VideoTrack? by remember { androidx.compose.runtime.mutableStateOf(null) }

    DisposableEffect(videoTrack, rendererRef) {
        val view = rendererRef
        if (view != null) {
            if (boundTrack !== videoTrack) {
                boundTrack?.removeSink(view)
                videoTrack.addSink(view)
                boundTrack = videoTrack
            }
        }
        onDispose {
            val v = rendererRef
            if (v != null && boundTrack === videoTrack) {
                try {
                    videoTrack.removeSink(v)
                } catch (_: Exception) {}
                boundTrack = null
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                rendererRef?.let { v ->
                    boundTrack?.removeSink(v)
                    v.release()
                }
            } catch (_: Exception) {}
            rendererRef = null
            boundTrack = null
        }
    }

    AndroidView(
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(eglContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                setMirror(mirror)
                if (isOverlay) {
                    setZOrderMediaOverlay(true)
                }
                videoTrack.addSink(this)
                boundTrack = videoTrack
                rendererRef = this
            }
        },
        update = { view ->
            view.setMirror(mirror)
        },
        modifier = modifier
    )
}
