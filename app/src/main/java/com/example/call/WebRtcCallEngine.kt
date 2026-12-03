package com.example.call

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpParameters
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Self-contained peer-to-peer WebRTC media and connection engine using free public STUN servers.
 * Manages local camera/microphone capture, remote track binding, audio routing, and safe teardown.
 */
class WebRtcCallEngine(private val appContext: Context) {

    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeakerphoneOn: Boolean = false

    val eglBase: EglBase = EglBase.create()

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var localVideoTrackInternal: VideoTrack? = null

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private val _iceState = MutableStateFlow(PeerConnection.IceConnectionState.NEW)
    val iceState: StateFlow<PeerConnection.IceConnectionState> = _iceState.asStateFlow()

    private val pendingRemoteIce = mutableListOf<IceCandidate>()
    private var isRemoteDescriptionSet = false
    private var isReleased = false

    init {
        ensureFactoryInitialized(appContext)
        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
    }

    fun startLocalMedia(enableVideo: Boolean) {
        if (isReleased) return
        val pcFactory = factory ?: return

        configureAudioForCall(speakerphone = enableVideo)

        // Audio capture
        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        val aSource = pcFactory.createAudioSource(audioConstraints)
        audioSource = aSource
        localAudioTrack = pcFactory.createAudioTrack("DEKAT_AUDIO_0", aSource).apply {
            setEnabled(true)
        }

        // Video capture (front camera preferred)
        if (enableVideo) {
            val capturer = createBestCameraCapturer()
            if (capturer != null) {
                videoCapturer = capturer
                val helper = SurfaceTextureHelper.create("DekatCaptureThread", eglBase.eglBaseContext)
                surfaceTextureHelper = helper
                val vSource = pcFactory.createVideoSource(capturer.isScreencast)
                videoSource = vSource
                capturer.initialize(helper, appContext, vSource.capturerObserver)
                try {
                    capturer.startCapture(VIDEO_WIDTH, VIDEO_HEIGHT, VIDEO_FPS)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to start camera capture", e)
                }
                val vTrack = pcFactory.createVideoTrack("DEKAT_VIDEO_0", vSource).apply {
                    setEnabled(true)
                }
                localVideoTrackInternal = vTrack
                _localVideoTrack.value = vTrack
            }
        }
    }

    fun createPeerConnection(
        onLocalIceCandidate: (IceCandidate) -> Unit,
        onConnectionStateChange: (PeerConnection.IceConnectionState) -> Unit
    ): Boolean {
        if (isReleased) return false
        val pcFactory = factory ?: return false

        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer()
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val pc = pcFactory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                onLocalIceCandidate(candidate)
            }

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState) {
                _iceState.value = newState
                onConnectionStateChange(newState)
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    track.setEnabled(true)
                    _remoteVideoTrack.value = track
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    track.setEnabled(true)
                    _remoteVideoTrack.value = track
                }
            }

            override fun onAddStream(stream: MediaStream?) {
                val track = stream?.videoTracks?.firstOrNull()
                if (track != null) {
                    track.setEnabled(true)
                    _remoteVideoTrack.value = track
                }
            }

            override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(dc: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
        }) ?: return false

        peerConnection = pc
        val streamIds = listOf("DEKAT_STREAM")
        localAudioTrack?.let { pc.addTrack(it, streamIds) }
        localVideoTrackInternal?.let { track ->
            pc.addTrack(track, streamIds)?.let(::applyVideoSenderQuality)
        }
        return true
    }

    /**
     * Caps the outgoing video bitrate/framerate and lets WebRTC trade resolution and
     * framerate evenly when bandwidth drops, instead of freezing the picture.
     */
    private fun applyVideoSenderQuality(sender: RtpSender) {
        try {
            val params = sender.parameters
            params.degradationPreference = RtpParameters.DegradationPreference.BALANCED
            params.encodings.forEach { enc ->
                enc.maxBitrateBps = VIDEO_MAX_BITRATE_BPS
                enc.minBitrateBps = VIDEO_MIN_BITRATE_BPS
                enc.maxFramerate = VIDEO_FPS
            }
            sender.parameters = params
        } catch (e: Exception) {
            Log.w(TAG, "Failed to apply video sender quality", e)
        }
    }

    suspend fun createOffer(receiveVideo: Boolean): String? {
        val pc = peerConnection ?: return null
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (receiveVideo) "true" else "false"))
        }
        val offer = suspendCancellableCoroutine<SessionDescription?> { cont ->
            pc.createOffer(object : SimpleSdpObserver() {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    if (cont.isActive) cont.resume(sdp)
                }

                override fun onCreateFailure(error: String?) {
                    Log.w(TAG, "createOffer failed: $error")
                    if (cont.isActive) cont.resume(null)
                }
            }, constraints)
        } ?: return null

        val localSet = setLocalDescription(pc, offer)
        return if (localSet) offer.description else null
    }

    suspend fun createAnswer(remoteOfferSdp: String, receiveVideo: Boolean): String? {
        val pc = peerConnection ?: return null
        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, remoteOfferSdp)
        if (!setRemoteDescription(pc, remoteOffer)) return null
        isRemoteDescriptionSet = true
        flushPendingIceCandidates(pc)

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (receiveVideo) "true" else "false"))
        }
        val answer = suspendCancellableCoroutine<SessionDescription?> { cont ->
            pc.createAnswer(object : SimpleSdpObserver() {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    if (cont.isActive) cont.resume(sdp)
                }

                override fun onCreateFailure(error: String?) {
                    Log.w(TAG, "createAnswer failed: $error")
                    if (cont.isActive) cont.resume(null)
                }
            }, constraints)
        } ?: return null

        val localSet = setLocalDescription(pc, answer)
        return if (localSet) answer.description else null
    }

    suspend fun applyRemoteAnswer(remoteAnswerSdp: String): Boolean {
        val pc = peerConnection ?: return false
        if (isRemoteDescriptionSet) return true
        val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, remoteAnswerSdp)
        val ok = setRemoteDescription(pc, remoteAnswer)
        if (ok) {
            isRemoteDescriptionSet = true
            flushPendingIceCandidates(pc)
        }
        return ok
    }

    fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidateSdp: String) {
        if (isReleased) return
        val ice = IceCandidate(sdpMid, sdpMLineIndex, candidateSdp)
        val pc = peerConnection
        synchronized(pendingRemoteIce) {
            if (pc != null && isRemoteDescriptionSet) {
                pc.addIceCandidate(ice)
            } else {
                pendingRemoteIce.add(ice)
            }
        }
    }

    private fun flushPendingIceCandidates(pc: PeerConnection) {
        synchronized(pendingRemoteIce) {
            pendingRemoteIce.forEach { pc.addIceCandidate(it) }
            pendingRemoteIce.clear()
        }
    }

    fun setMicMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun setVideoEnabled(enabled: Boolean) {
        localVideoTrackInternal?.setEnabled(enabled)
    }

    fun switchCamera() {
        try {
            videoCapturer?.switchCamera(null)
        } catch (e: Exception) {
            Log.w(TAG, "Camera switch failed", e)
        }
    }

    fun setSpeakerphone(enabled: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (enabled) {
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                } else {
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                val device = audioManager.availableCommunicationDevices
                    .firstOrNull { it.type == targetType }
                if (device != null) {
                    audioManager.setCommunicationDevice(device)
                } else if (!enabled) {
                    audioManager.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = enabled
            }
        } catch (e: Exception) {
            Log.w(TAG, "Speakerphone toggle failed", e)
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null

        try {
            videoCapturer?.stopCapture()
        } catch (_: Exception) {}
        try {
            videoCapturer?.dispose()
        } catch (_: Exception) {}
        videoCapturer = null

        try { localVideoTrackInternal?.dispose() } catch (_: Exception) {}
        localVideoTrackInternal = null
        try { localAudioTrack?.dispose() } catch (_: Exception) {}
        localAudioTrack = null
        try { videoSource?.dispose() } catch (_: Exception) {}
        videoSource = null
        try { audioSource?.dispose() } catch (_: Exception) {}
        audioSource = null
        try { surfaceTextureHelper?.dispose() } catch (_: Exception) {}
        surfaceTextureHelper = null

        try { peerConnection?.close() } catch (_: Exception) {}
        try { peerConnection?.dispose() } catch (_: Exception) {}
        peerConnection = null

        try { factory?.dispose() } catch (_: Exception) {}
        factory = null

        try { eglBase.release() } catch (_: Exception) {}
        restoreAudioAfterCall()
    }

    private fun configureAudioForCall(speakerphone: Boolean) {
        try {
            previousAudioMode = audioManager.mode
            @Suppress("DEPRECATION")
            previousSpeakerphoneOn = audioManager.isSpeakerphoneOn
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            setSpeakerphone(speakerphone)
        } catch (e: Exception) {
            Log.w(TAG, "Audio setup failed", e)
        }
    }

    private fun restoreAudioAfterCall() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = previousSpeakerphoneOn
            }
            audioManager.mode = previousAudioMode
        } catch (_: Exception) {}
    }

    private fun createBestCameraCapturer(): CameraVideoCapturer? {
        val enumerator = if (Camera2Enumerator.isSupported(appContext)) {
            Camera2Enumerator(appContext)
        } else {
            Camera1Enumerator(true)
        }
        val names = enumerator.deviceNames
        val front = names.firstOrNull { enumerator.isFrontFacing(it) }
        val fallback = names.firstOrNull()
        val chosen = front ?: fallback ?: return null
        return enumerator.createCapturer(chosen, null)
    }

    private suspend fun setLocalDescription(pc: PeerConnection, sdp: SessionDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            pc.setLocalDescription(object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onSetFailure(error: String?) {
                    Log.w(TAG, "setLocalDescription failed: $error")
                    if (cont.isActive) cont.resume(false)
                }
            }, sdp)
        }

    private suspend fun setRemoteDescription(pc: PeerConnection, sdp: SessionDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            pc.setRemoteDescription(object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onSetFailure(error: String?) {
                    Log.w(TAG, "setRemoteDescription failed: $error")
                    if (cont.isActive) cont.resume(false)
                }
            }, sdp)
        }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }

    companion object {
        private const val TAG = "WebRtcCallEngine"
        private const val VIDEO_WIDTH = 1280
        private const val VIDEO_HEIGHT = 720
        private const val VIDEO_FPS = 30
        private const val VIDEO_MAX_BITRATE_BPS = 2_500_000
        private const val VIDEO_MIN_BITRATE_BPS = 150_000
        private val initialized = AtomicBoolean(false)

        private fun ensureFactoryInitialized(context: Context) {
            if (initialized.compareAndSet(false, true)) {
                val initOptions = PeerConnectionFactory.InitializationOptions
                    .builder(context.applicationContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
                PeerConnectionFactory.initialize(initOptions)
            }
        }
    }
}
