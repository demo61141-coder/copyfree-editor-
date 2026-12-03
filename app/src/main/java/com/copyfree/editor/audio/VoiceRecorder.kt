package com.copyfree.editor.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * ভয়েস রেকর্ড — টাইমলাইনে সরাসরি বসে এমন অডিও ফাইল বানায়।
 * MediaRecorder (AAC) — হালকা, সব ফোনে চলে।
 */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outFile: File? = null
    var isRecording = false
        private set

    fun start(): File? {
        return try {
            val dir = File(context.cacheDir, "voice").apply { mkdirs() }
            outFile = File(dir, "voice_${System.currentTimeMillis()}.m4a")
            recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION") MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128_000)
                setAudioSamplingRate(44_100)
                setOutputFile(outFile!!.absolutePath)
                prepare()
                start()
            }
            isRecording = true
            outFile
        } catch (e: Exception) {
            isRecording = false
            null
        }
    }

    /** থামিয়ে ফাইল ফেরত দেয়; ব্যর্থ হলে null। */
    fun stop(): File? {
        return try {
            recorder?.stop()
            recorder?.release()
            recorder = null
            isRecording = false
            outFile?.takeIf { it.exists() && it.length() > 1000 }
        } catch (e: Exception) {
            recorder?.release()
            recorder = null
            isRecording = false
            null
        }
    }
}
