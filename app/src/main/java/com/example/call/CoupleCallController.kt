package com.example.call

import android.content.Context
import android.util.Log
import com.example.data.CallStatus
import com.example.data.CallType
import com.example.data.CoupleRoom
import com.example.data.DekatRepository
import com.example.data.VideoCallSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.PeerConnection
import org.webrtc.VideoTrack

data class CallUiState(
    val incomingCall: VideoCallSession? = null,
    val activeCall: VideoCallSession? = null,
    val isOutgoing: Boolean = false,
    val callType: CallType = CallType.VIDEO,
    val statusText: String = "",
    val isConnected: Boolean = false,
    val connectedAtMs: Long = 0L,
    val isMicMuted: Boolean = false,
    val isCameraEnabled: Boolean = true,
    val isSpeakerOn: Boolean = true,
    val eglContext: EglBase.Context? = null,
    val localVideoTrack: VideoTrack? = null,
    val remoteVideoTrack: VideoTrack? = null,
    val partnerName: String = "Pasangan"
) {
    val isInCall: Boolean get() = activeCall != null
}

/**
 * Coordinates Firestore WebRTC signaling with [WebRtcCallEngine] for 1-to-1 couple video/voice calls.
 */
class CoupleCallController(
    private val appContext: Context,
    private val repository: DekatRepository,
    private val currentUserId: String,
    private val scope: CoroutineScope,
    private val onNotifyMessage: (String) -> Unit,
    private val onNotifyError: (String) -> Unit
) {
    private val _callState = MutableStateFlow(CallUiState())
    val callState: StateFlow<CallUiState> = _callState.asStateFlow()

    private var engine: WebRtcCallEngine? = null
    private var incomingWatchJob: Job? = null
    private var activeSessionJob: Job? = null
    private var iceCandidatesJob: Job? = null
    private var trackMirrorJob: Job? = null

    private val appliedRemoteCandidateIds = mutableSetOf<String>()
    private val dismissedIncomingCallIds = mutableSetOf<String>()

    fun observeIncomingCalls(coupleId: String) {
        incomingWatchJob?.cancel()
        if (coupleId.isBlank()) {
            _callState.update { it.copy(incomingCall = null) }
            return
        }
        incomingWatchJob = scope.launch {
            repository.observeCoupleCalls(coupleId, currentUserId)
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "observeCoupleCalls error", err)
                }
                .collect { calls ->
                    val nowSec = System.currentTimeMillis() / 1000L
                    val latestRinging = calls.firstOrNull { call ->
                        call.callerId != currentUserId &&
                            call.resolvedStatus() == CallStatus.RINGING &&
                            call.id !in dismissedIncomingCallIds &&
                            !call.offerSdp.isNullOrBlank() &&
                            ((call.createdAt?.seconds ?: nowSec) >= nowSec - 120L)
                    }
                    _callState.update { state ->
                        if (state.activeCall != null) {
                            state.copy(incomingCall = null)
                        } else {
                            state.copy(incomingCall = latestRinging)
                        }
                    }
                }
        }
    }

    fun startOutgoingCall(
        room: CoupleRoom,
        myDisplayName: String,
        partnerName: String,
        callType: CallType
    ) {
        if (_callState.value.isInCall) return
        if (room.memberUids.size < 2) {
            onNotifyError("Tunggu pasanganmu bergabung ke ruang dulu sebelum menelepon.")
            return
        }

        scope.launch {
            try {
                teardownEngineOnly()
                val newEngine = WebRtcCallEngine(appContext)
                engine = newEngine

                val isVideo = callType == CallType.VIDEO
                newEngine.startLocalMedia(enableVideo = isVideo)

                val bufferedLocalIce = mutableListOf<IceCandidate>()
                var createdCallId: String? = null
                val lock = Any()

                val pcCreated = newEngine.createPeerConnection(
                    onLocalIceCandidate = { cand ->
                        val cid = synchronized(lock) {
                            if (createdCallId == null) {
                                bufferedLocalIce.add(cand)
                                null
                            } else createdCallId
                        }
                        if (cid != null) {
                            scope.launch {
                                repository.addIceCandidate(
                                    coupleId = room.id,
                                    callId = cid,
                                    memberUids = room.memberUids,
                                    sdpMid = cand.sdpMid ?: "0",
                                    sdpMLineIndex = cand.sdpMLineIndex,
                                    candidate = cand.sdp
                                )
                            }
                        }
                    },
                    onConnectionStateChange = { ice -> handleIceStateChange(ice) }
                )

                if (!pcCreated) {
                    teardownEngineOnly()
                    onNotifyError("Gagal menyiapkan koneksi panggilan WebRTC.")
                    return@launch
                }

                startMirroringEngineTracks(newEngine)

                _callState.value = CallUiState(
                    activeCall = VideoCallSession(
                        id = "pending",
                        coupleId = room.id,
                        memberUids = room.memberUids,
                        callerId = currentUserId,
                        callerName = myDisplayName,
                        callType = callType.name,
                        status = CallStatus.RINGING.name
                    ),
                    isOutgoing = true,
                    callType = callType,
                    statusText = "Memanggil $partnerName…",
                    isConnected = false,
                    isMicMuted = false,
                    isCameraEnabled = isVideo,
                    isSpeakerOn = isVideo,
                    eglContext = newEngine.eglBase.eglBaseContext,
                    localVideoTrack = newEngine.localVideoTrack.value,
                    remoteVideoTrack = newEngine.remoteVideoTrack.value,
                    partnerName = partnerName
                )

                val offerSdp = newEngine.createOffer(receiveVideo = isVideo)
                if (offerSdp.isNullOrBlank()) {
                    cleanupFullCall()
                    onNotifyError("Gagal membuat sesi panggilan.")
                    return@launch
                }

                val createRes = repository.createCallSession(
                    coupleId = room.id,
                    memberUids = room.memberUids,
                    callerName = myDisplayName,
                    callType = callType,
                    offerSdp = offerSdp
                )

                val session = createRes.getOrElse { err ->
                    cleanupFullCall()
                    onNotifyError(err.localizedMessage ?: "Gagal memulai panggilan.")
                    return@launch
                }

                val toFlush: List<IceCandidate>
                synchronized(lock) {
                    createdCallId = session.id
                    toFlush = bufferedLocalIce.toList()
                    bufferedLocalIce.clear()
                }

                _callState.update { it.copy(activeCall = session) }

                toFlush.forEach { cand ->
                    repository.addIceCandidate(
                        coupleId = room.id,
                        callId = session.id,
                        memberUids = room.memberUids,
                        sdpMid = cand.sdpMid ?: "0",
                        sdpMLineIndex = cand.sdpMLineIndex,
                        candidate = cand.sdp
                    )
                }

                attachSignalingListeners(room.id, session.id, isCaller = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "startOutgoingCall failed", e)
                cleanupFullCall()
                onNotifyError("Tidak dapat memulai panggilan: ${e.localizedMessage ?: "kesalahan kamera/mikrofon"}")
            }
        }
    }

    fun acceptIncomingCall(session: VideoCallSession, fallbackPartnerName: String) {
        if (_callState.value.isInCall) return
        val offerSdp = session.offerSdp
        if (offerSdp.isNullOrBlank()) {
            onNotifyError("Data panggilan tidak lengkap.")
            return
        }

        scope.launch {
            try {
                teardownEngineOnly()
                val newEngine = WebRtcCallEngine(appContext)
                engine = newEngine

                val callType = session.resolvedType()
                val isVideo = callType == CallType.VIDEO
                newEngine.startLocalMedia(enableVideo = isVideo)

                val pcCreated = newEngine.createPeerConnection(
                    onLocalIceCandidate = { cand ->
                        scope.launch {
                            repository.addIceCandidate(
                                coupleId = session.coupleId,
                                callId = session.id,
                                memberUids = session.memberUids,
                                sdpMid = cand.sdpMid ?: "0",
                                sdpMLineIndex = cand.sdpMLineIndex,
                                candidate = cand.sdp
                            )
                        }
                    },
                    onConnectionStateChange = { ice -> handleIceStateChange(ice) }
                )

                if (!pcCreated) {
                    teardownEngineOnly()
                    onNotifyError("Gagal menyiapkan koneksi video call.")
                    return@launch
                }

                startMirroringEngineTracks(newEngine)

                val callerLabel = session.callerName.ifBlank { fallbackPartnerName }
                _callState.value = CallUiState(
                    incomingCall = null,
                    activeCall = session,
                    isOutgoing = false,
                    callType = callType,
                    statusText = "Menghubungkan…",
                    isConnected = false,
                    isMicMuted = false,
                    isCameraEnabled = isVideo,
                    isSpeakerOn = isVideo,
                    eglContext = newEngine.eglBase.eglBaseContext,
                    localVideoTrack = newEngine.localVideoTrack.value,
                    remoteVideoTrack = newEngine.remoteVideoTrack.value,
                    partnerName = callerLabel
                )

                val answerSdp = newEngine.createAnswer(offerSdp, receiveVideo = isVideo)
                if (answerSdp.isNullOrBlank()) {
                    cleanupFullCall()
                    onNotifyError("Gagal menjawab panggilan.")
                    return@launch
                }

                repository.answerCallSession(session.coupleId, session.id, answerSdp)
                    .onFailure { err ->
                        cleanupFullCall()
                        onNotifyError(err.localizedMessage ?: "Gagal terhubung ke panggilan.")
                        return@launch
                    }

                attachSignalingListeners(session.coupleId, session.id, isCaller = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "acceptIncomingCall failed", e)
                cleanupFullCall()
                onNotifyError("Gagal menjawab panggilan: ${e.localizedMessage ?: "kesalahan perangkat"}")
            }
        }
    }

    fun declineIncomingCall(session: VideoCallSession) {
        dismissedIncomingCallIds.add(session.id)
        _callState.update { it.copy(incomingCall = null) }
        scope.launch {
            repository.updateCallStatus(session.coupleId, session.id, CallStatus.DECLINED)
        }
    }

    fun endCurrentCall() {
        val current = _callState.value.activeCall
        val wasOutgoingRinging = _callState.value.isOutgoing && !_callState.value.isConnected
        cleanupFullCall()
        if (current != null && current.id.isNotBlank() && current.id != "pending") {
            val endStatus = if (wasOutgoingRinging) CallStatus.MISSED else CallStatus.ENDED
            scope.launch {
                repository.updateCallStatus(current.coupleId, current.id, endStatus)
            }
        }
    }

    fun toggleMic() {
        val nextMuted = !_callState.value.isMicMuted
        engine?.setMicMuted(nextMuted)
        _callState.update { it.copy(isMicMuted = nextMuted) }
    }

    fun toggleCamera() {
        if (_callState.value.callType != CallType.VIDEO) return
        val nextEnabled = !_callState.value.isCameraEnabled
        engine?.setVideoEnabled(nextEnabled)
        _callState.update { it.copy(isCameraEnabled = nextEnabled) }
    }

    fun switchCamera() {
        if (_callState.value.callType != CallType.VIDEO) return
        engine?.switchCamera()
    }

    fun toggleSpeaker() {
        val nextSpeaker = !_callState.value.isSpeakerOn
        engine?.setSpeakerphone(nextSpeaker)
        _callState.update { it.copy(isSpeakerOn = nextSpeaker) }
    }

    fun shutdown() {
        incomingWatchJob?.cancel()
        incomingWatchJob = null
        endCurrentCall()
    }

    private fun attachSignalingListeners(coupleId: String, callId: String, isCaller: Boolean) {
        appliedRemoteCandidateIds.clear()

        activeSessionJob?.cancel()
        activeSessionJob = scope.launch {
            repository.observeCallSession(coupleId, callId, currentUserId)
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "observeCallSession error", err)
                }
                .collect { session ->
                    if (session == null) return@collect
                    _callState.update { it.copy(activeCall = session) }

                    if (isCaller && !session.answerSdp.isNullOrBlank()) {
                        engine?.applyRemoteAnswer(session.answerSdp)
                        _callState.update { st ->
                            if (!st.isConnected) st.copy(statusText = "Menghubungkan…") else st
                        }
                    }

                    when (session.resolvedStatus()) {
                        CallStatus.DECLINED -> {
                            cleanupFullCall()
                            onNotifyMessage("Pasangan menolak panggilan.")
                        }
                        CallStatus.ENDED, CallStatus.MISSED -> {
                            cleanupFullCall()
                            onNotifyMessage("Panggilan berakhir.")
                        }
                        else -> Unit
                    }
                }
        }

        iceCandidatesJob?.cancel()
        iceCandidatesJob = scope.launch {
            repository.observeIceCandidates(coupleId, callId, currentUserId)
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "observeIceCandidates error", err)
                }
                .collect { candidates ->
                    candidates.forEach { cand ->
                        if (cand.senderId != currentUserId && cand.id.isNotBlank() && appliedRemoteCandidateIds.add(cand.id)) {
                            engine?.addRemoteIceCandidate(
                                sdpMid = cand.sdpMid,
                                sdpMLineIndex = cand.sdpMLineIndex.toInt(),
                                candidateSdp = cand.candidate
                            )
                        }
                    }
                }
        }
    }

    private fun startMirroringEngineTracks(activeEngine: WebRtcCallEngine) {
        trackMirrorJob?.cancel()
        trackMirrorJob = scope.launch {
            launch {
                activeEngine.localVideoTrack.collect { track ->
                    _callState.update { it.copy(localVideoTrack = track) }
                }
            }
            launch {
                activeEngine.remoteVideoTrack.collect { track ->
                    _callState.update { it.copy(remoteVideoTrack = track) }
                }
            }
        }
    }

    private fun handleIceStateChange(iceState: PeerConnection.IceConnectionState) {
        when (iceState) {
            PeerConnection.IceConnectionState.CONNECTED,
            PeerConnection.IceConnectionState.COMPLETED -> {
                _callState.update { st ->
                    st.copy(
                        isConnected = true,
                        connectedAtMs = if (st.connectedAtMs == 0L) System.currentTimeMillis() else st.connectedAtMs,
                        statusText = "Terhubung"
                    )
                }
            }
            PeerConnection.IceConnectionState.DISCONNECTED -> {
                _callState.update { it.copy(statusText = "Menyambung ulang…") }
            }
            PeerConnection.IceConnectionState.FAILED -> {
                _callState.update { it.copy(statusText = "Koneksi terputus (NAT/jaringan)") }
            }
            PeerConnection.IceConnectionState.CLOSED -> {
                cleanupFullCall()
            }
            else -> Unit
        }
    }

    private fun teardownEngineOnly() {
        trackMirrorJob?.cancel()
        trackMirrorJob = null
        engine?.release()
        engine = null
    }

    private fun cleanupFullCall() {
        activeSessionJob?.cancel()
        activeSessionJob = null
        iceCandidatesJob?.cancel()
        iceCandidatesJob = null
        appliedRemoteCandidateIds.clear()
        teardownEngineOnly()
        _callState.update {
            CallUiState(incomingCall = null)
        }
    }

    companion object {
        private const val TAG = "CoupleCallController"
    }
}
