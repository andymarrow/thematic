package app.thematic.system

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Log
import app.thematic.net.Talk
import app.thematic.net.VoiceAudio
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * The phone's microphone and speaker, for talking with a floof: set up the way a speakerphone call is (the phone
 * takes the floof's voice out of what the microphone hears), so you can talk over it. Through headphones when
 * they're in. Where the phone can't take its own speaker out, the microphone is left out while the floof talks.
 */
class PhoneVoice(context: Context) : VoiceAudio {
    private val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val oldMode = am.mode
    private var rec: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    @Volatile private var track: AudioTrack? = null
    private val queue = LinkedBlockingQueue<ByteArray>()
    private val lock = Any()
    @Volatile private var toTrack = 0L
    @Volatile private var dropped = 0L
    @Volatile private var base = 0L          // the track's own count restarts after a flush; what it had counted before
    @Volatile private var closed = false

    override val oneWay: Boolean = !AcousticEchoCanceler.isAvailable()

    init {
        // a call on the speaker (or the headphones): the echo cancelling works on this path
        runCatching {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= 31) {
                val headset = am.availableCommunicationDevices.firstOrNull {
                    it.type in setOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                        AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET)
                }
                val speaker = am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                (headset ?: speaker)?.let { am.setCommunicationDevice(it) }
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = !am.isWiredHeadsetOn && !am.isBluetoothScoOn
            }
        }.onFailure { Log.w("Floofs", "talk: audio route: $it") }
    }

    @SuppressLint("MissingPermission")   // asked for on the talk screen before this is made
    override fun startMic(onChunk: (ByteArray) -> Unit): Boolean {
        val min = AudioRecord.getMinBufferSize(Talk.IN_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return false
        val r = runCatching {
            AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, Talk.IN_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 1280 * 8))
        }.getOrNull() ?: return false
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return false }
        if (AcousticEchoCanceler.isAvailable()) aec = runCatching { AcousticEchoCanceler.create(r.audioSessionId)?.apply { enabled = true } }.getOrNull()
        if (NoiseSuppressor.isAvailable()) ns = runCatching { NoiseSuppressor.create(r.audioSessionId)?.apply { enabled = true } }.getOrNull()
        runCatching { r.startRecording() }.onFailure { r.release(); return false }
        if (r.recordingState != AudioRecord.RECORDSTATE_RECORDING) { r.release(); return false }
        rec = r
        Thread({
            val buf = ByteArray(1280)                   // 40 ms
            while (!closed && rec === r) {
                var got = 0
                while (got < buf.size && !closed) { val n = r.read(buf, got, buf.size - got); if (n <= 0) break; got += n }
                if (got == buf.size) onChunk(buf.copyOf()) else if (!closed) Thread.sleep(10)
            }
        }, "floofs-mic").apply { isDaemon = true }.start()
        return true
    }

    override fun stopMic() {
        val r = rec ?: return
        rec = null
        runCatching { r.stop() }; runCatching { r.release() }
        runCatching { aec?.release() }; runCatching { ns?.release() }
        aec = null; ns = null
    }

    override fun play(pcm: ByteArray) {
        if (closed) return
        if (track == null) synchronized(lock) {
            if (track == null) {
                val min = AudioTrack.getMinBufferSize(Talk.OUT_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                val t = runCatching {
                    AudioTrack.Builder()
                        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        .setAudioFormat(AudioFormat.Builder().setSampleRate(Talk.OUT_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .setBufferSizeInBytes(maxOf(min, Talk.OUT_RATE / 5 * 2))
                        .build().also { it.play() }
                }.onFailure { Log.w("Floofs", "talk: no speaker: $it") }.getOrNull() ?: return
                track = t
                Thread({ playLoop(t) }, "floofs-speaker").apply { isDaemon = true }.start()
            }
        }
        queue.put(pcm)
    }

    private fun playLoop(t: AudioTrack) {
        while (!closed) {
            val b = runCatching { queue.poll(200, TimeUnit.MILLISECONDS) }.getOrNull() ?: continue
            synchronized(lock) { toTrack += b.size / 2 }
            t.write(b, 0, b.size)
        }
    }

    private fun position(t: AudioTrack): Long = base + (t.playbackHeadPosition.toLong() and 0xFFFFFFFFL)

    override fun flush() {
        synchronized(lock) {
            val t = track
            var q = 0L
            while (true) { val b = queue.poll() ?: break; q += b.size / 2 }
            if (t != null) {
                val pos = position(t)
                runCatching { t.pause(); t.flush(); t.play() }
                dropped += q + (toTrack - pos).coerceAtLeast(0)
                // (the track counts from 0 again after a flush)
                base = pos
                toTrack = pos
            } else dropped += q
        }
    }

    override fun heard(): Long = (track?.let { position(it) } ?: 0L).coerceAtMost(toTrack) + dropped

    override fun close() {
        closed = true
        stopMic()
        track?.let { runCatching { it.stop() }; runCatching { it.release() } }
        track = null
        queue.clear()
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice()
            else { @Suppress("DEPRECATION") am.isSpeakerphoneOn = false }
            am.mode = oldMode
        }
    }
}
