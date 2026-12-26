package com.arya.jarvic

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingManager
import com.k2fsa.sherpa.onnx.OnlineStream
import org.json.JSONArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Local speaker embedding enrollment and verification.
 * Voiceprints stay in the app's private SharedPreferences.
 * This is a convenience access gate, not anti-spoofing or a high-security authenticator.
 */
object SpeakerGuardian {
    private const val PREFS = "hurry_voice_guardian"
    private const val KEY_EMBEDDINGS = "owner_embeddings"
    private const val SPEAKER = "owner"
    private const val SAMPLE_RATE = 16000
    const val REQUIRED_SAMPLES = 10
    private const val MODEL = "3dspeaker_speech_eres2net_base_sv_zh-cn_3dspeaker_16k.onnx"

    @Volatile private var extractor: SpeakerEmbeddingExtractor? = null
    @Volatile private var manager: SpeakerEmbeddingManager? = null
    private val embeddings = mutableListOf<FloatArray>()

    @Synchronized
    private fun ensureModel(context: Context) {
        if (extractor != null) return
        val model = SpeakerEmbeddingExtractor(
            assetManager = context.applicationContext.assets,
            config = SpeakerEmbeddingExtractorConfig(
                model = MODEL,
                numThreads = 2,
                debug = false,
                provider = "cpu"
            )
        )
        extractor = model
        manager = SpeakerEmbeddingManager(model.dim())
        loadEmbeddings(context)
    }

    @Synchronized
    private fun loadEmbeddings(context: Context) {
        if (embeddings.isNotEmpty()) return
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EMBEDDINGS, null) ?: return
        val array = JSONArray(raw)
        for (i in 0 until array.length()) {
            val row = array.optJSONArray(i) ?: continue
            val vector = FloatArray(row.length()) { j -> row.optDouble(j).toFloat() }
            if (vector.isNotEmpty()) embeddings.add(vector)
        }
        if (embeddings.size >= REQUIRED_SAMPLES) {
            manager?.add(SPEAKER, embeddings.toTypedArray())
        }
    }

    fun enrolledCount(context: Context): Int {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EMBEDDINGS, null) ?: return 0
        return try { JSONArray(raw).length() } catch (_: Exception) { 0 }
    }

    fun isEnrolled(context: Context): Boolean = enrolledCount(context) >= REQUIRED_SAMPLES

    suspend fun recordEnrollmentSample(context: Context): Int = withContext(Dispatchers.IO) {
        ensureModel(context)
        val vector = captureEmbedding(context, 4000)
        synchronized(this@SpeakerGuardian) {
            embeddings.add(vector)
            while (embeddings.size > REQUIRED_SAMPLES) embeddings.removeAt(0)
            val json = JSONArray()
            embeddings.forEach { v ->
                val row = JSONArray()
                v.forEach { row.put(it.toDouble()) }
                json.put(row)
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_EMBEDDINGS, json.toString()).apply()
            if (embeddings.size >= REQUIRED_SAMPLES) {
                manager?.remove(SPEAKER)
                manager?.add(SPEAKER, embeddings.toTypedArray())
            }
            embeddings.size
        }
    }

    suspend fun verify(context: Context): Boolean = withContext(Dispatchers.IO) {
        ensureModel(context)
        if (!isEnrolled(context)) return@withContext true
        val vector = captureEmbedding(context, 4000)
        synchronized(this@SpeakerGuardian) {
            manager?.verify(SPEAKER, vector, 0.55f) == true
        }
    }

    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        synchronized(this@SpeakerGuardian) {
            embeddings.clear()
            manager?.remove(SPEAKER)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_EMBEDDINGS).apply()
        }
    }

    private fun captureEmbedding(context: Context, durationMs: Int): FloatArray {
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        check(minBuffer > 0) { "Microphone is unavailable." }
        val targetSamples = SAMPLE_RATE * durationMs / 1000
        val shorts = ShortArray(targetSamples)
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuffer * 2, targetSamples * 2)
        )
        check(recorder.state == AudioRecord.STATE_INITIALIZED) { "Could not start microphone recording." }
        try {
            recorder.startRecording()
            var offset = 0
            while (offset < targetSamples) {
                val count = recorder.read(shorts, offset, minOf(2048, targetSamples - offset))
                if (count <= 0) throw IllegalStateException("Microphone recording failed.")
                offset += count
            }
        } finally {
            try { recorder.stop() } catch (_: Exception) {}
            recorder.release()
        }
        val samples = FloatArray(targetSamples) { shorts[it] / 32768.0f }
        val model = extractor ?: error("Speaker model is not initialized.")
        val stream: OnlineStream = model.createStream()
        return try {
            stream.acceptWaveform(samples, SAMPLE_RATE)
            stream.inputFinished()
            check(model.isReady(stream)) { "Not enough clear speech. Please speak for the full recording." }
            model.compute(stream)
        } finally {
            stream.release()
        }
    }
}
