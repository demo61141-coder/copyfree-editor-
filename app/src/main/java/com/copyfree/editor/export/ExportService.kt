package com.copyfree.editor.export

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects as TransformerEffects
import androidx.media3.common.C
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.copyfree.editor.MainActivity
import com.copyfree.editor.model.ProjectState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * ব্যাকগ্রাউন্ড রেন্ডার সার্ভিস।
 * ForegroundService + নোটিফিকেশনে % — তাই রেন্ডার চলাকালীন অন্য অ্যাপ চালানো যায়।
 * এক্সপোর্ট: Media3 Transformer (হার্ডওয়্যার এনকোডার, সফটওয়্যার রি-এনকোড নয়)।
 */
@UnstableApi
class ExportService : Service() {

    companion object {
        const val ACTION_EXPORT = "com.copyfree.editor.EXPORT"
        const val ACTION_CANCEL = "com.copyfree.editor.CANCEL_EXPORT"
        const val EXTRA_PROJECT_JSON = "project_json"
        const val CHANNEL_ID = "copyfree_export"
        const val NOTIF_ID = 1001

        // UI-তে লাইভ অগ্রগতি দেখানোর জন্য (in-app progress bar)
        private val _progress = MutableStateFlow(0f)
        val progress: StateFlow<Float> = _progress.asStateFlow()
        private val _status = MutableStateFlow("প্রস্তুত")
        val status: StateFlow<String> = _status.asStateFlow()
        private val _outputUri = MutableStateFlow<Uri?>(null)
        val outputUri: StateFlow<Uri?> = _outputUri.asStateFlow()
        private val _error = MutableStateFlow<String?>(null)
        val error: StateFlow<String?> = _error.asStateFlow()

        fun startExport(context: Context, project: ProjectState) {
            val intent = Intent(context, ExportService::class.java).apply {
                action = ACTION_EXPORT
                putExtra(EXTRA_PROJECT_JSON, ProjectJson.encode(project))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun cancelExport(context: Context) {
            context.startService(Intent(context, ExportService::class.java).apply {
                action = ACTION_CANCEL
            })
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var transformer: Transformer? = null
    private var outputFile: File? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID, "ভিডিও রেন্ডার", NotificationManager.IMPORTANCE_LOW
            ).apply { description = "এক্সপোর্ট চলাকালীন অগ্রগতি দেখায়" }
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(ch)
        }
    }

    private fun notification(progressPct: Int, text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("কপিফ্রি এডিটর — রেন্ডার হচ্ছে")
            .setContentText("$text  •  $progressPct%")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(openIntent)
            .setProgress(100, progressPct, progressPct == 0)
            .setOngoing(true)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                transformer?.cancel()
                _status.value = "বাতিল করা হয়েছে"
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_EXPORT -> {
                val json = intent.getStringExtra(EXTRA_PROJECT_JSON) ?: return START_NOT_STICKY
                val project = ProjectJson.decode(json)
                startForeground(NOTIF_ID, notification(0, "শুরু হচ্ছে…"))
                _progress.value = 0f
                _status.value = "রেন্ডার হচ্ছে…"
                _error.value = null
                _outputUri.value = null
                scope.launch { runExport(project) }
            }
        }
        return START_NOT_STICKY
    }

    private fun runExport(project: ProjectState) {
        try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val dir = File(
                getExternalFilesDir(Environment.DIRECTORY_MOVIES), "CopyFreeEditor"
            ).apply { mkdirs() }
            outputFile = File(dir, "copyfree_$stamp.mp4")

            val videoItems = project.clips.map { clip ->
                val clipping = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clip.startMs)
                    .apply { if (clip.endMs > 0) setEndPositionMs(clip.endMs) }
                    .build()
                val mediaItem = MediaItem.Builder()
                    .setUri(clip.uri)
                    .setClippingConfiguration(clipping)
                    .build()
                val videoEffects = mutableListOf<androidx.media3.common.Effect>()
                videoEffects += Effects.filterEffects(clip)
                // অটো মোড চেইন: কর্নার ক্রপ + হালকা কালার শিফট (UI-তে যেমন দেখানো হয়)
                if (project.isAutoMode) {
                    videoEffects += Effects.cornerCrop(project.auto.corner, project.auto.zoomPercent)
                    videoEffects += Effects.autoColorEffects(project.auto.saturation, project.auto.brightness)
                }
                // কী-ফ্রেম প্যান/জুম: শুরু স্কেল -> শেষ স্কেল (সরল রূপ: শুরুর স্কেল প্রয়োগ)
                if (clip.keyStartScale != 1f || clip.keyEndScale != 1f) {
                    videoEffects += androidx.media3.effect.ScaleAndRotateTransformation.Builder()
                        .setScale(clip.keyStartScale, clip.keyStartScale).build()
                }
                // ক্রোমা কি (চালু থাকলে)
                if (project.chromaEnabled) {
                    val (r, g, b) = if (project.chromaColor == "blue") Triple(0f, 0f, 1f)
                    else Triple(0f, 1f, 0f)
                    videoEffects += ChromaKeyEffect(
                        r, g, b, project.chromaThreshold, project.chromaSmoothness
                    )
                }
                // অটো মোডের কালার শিফট (অটো চেইনের অংশ — ম্যানুয়ালেও প্রয়োগযোগ্য নয়)
                // টেক্সট/লোগো/PiP/মোজাইক ওভারলে
                val overlays = mutableListOf<BitmapOverlay>()
                for (t in project.texts) {
                    val bmp = if (t.isLogo && t.imageUri != null) {
                        contentResolver.openInputStream(t.imageUri)?.use {
                            BitmapFactory.decodeStream(it)
                        }
                    } else {
                        Effects.textBitmap(t.text, t.fontSizeSp, t.colorArgb, t.scale)
                    }
                    if (bmp != null) overlays += BitmapOverlay.createStaticBitmapOverlay(bmp)
                }
                if (project.isAutoMode && project.auto.addDefaultLogo && project.defaultLogoUri != null) {
                    contentResolver.openInputStream(project.defaultLogoUri)?.use {
                        BitmapFactory.decodeStream(it)
                    }?.let { overlays += BitmapOverlay.createStaticBitmapOverlay(it) }
                }
                for (box in project.blurs) {
                    val strength = (box.strength * 24).toInt().coerceIn(6, 32)
                    overlays += BitmapOverlay.createStaticBitmapOverlay(
                        Effects.mosaicBitmap(strength)
                    )
                }
                val allEffects = mutableListOf<androidx.media3.common.Effect>()
                allEffects += videoEffects
                if (overlays.isNotEmpty()) {
                    Effects.overlayEffect(overlays)?.let { allEffects += it }
                }
                allEffects += Effects.presentation(project)
                // স্পিড: ম্যানুয়ালে ক্লিপের স্পিড, অটোতে 1.03x — পিচ ঠিক রেখে।
                // Media3 1.4-এ setSpeed নেই; স্পিড Effects.createExperimentalSpeedChangingEffect
                // দিয়ে হয় — অডিও প্রসেসর + ভিডিও এফেক্ট জোড়া হিসেবে আসে।
                val effSpeed = if (project.isAutoMode) project.auto.speed else clip.speed
                val audioProcessors = mutableListOf<androidx.media3.common.audio.AudioProcessor>()
                if (effSpeed != 1f) {
                    val pair = TransformerEffects.createExperimentalSpeedChangingEffect(
                        object : SpeedProvider {
                            override fun getSpeed(timeUs: Long) = effSpeed
                            override fun getNextSpeedChangeTimeUs(timeUs: Long) =
                                C.TIME_END_OF_SOURCE
                        }
                    )
                    audioProcessors += pair.first
                    allEffects += pair.second
                }
                EditedMediaItem.Builder(mediaItem)
                    .setEffects(TransformerEffects(audioProcessors, allEffects))
                    .build()
            }
            if (videoItems.isEmpty()) {
                _error.value = "কোনো ক্লিপ নেই — প্রথমে ভিডিও যোগ করুন"
                stopSelf(); return
            }
            val videoSeq = EditedMediaItemSequence(videoItems)
            val sequences = mutableListOf(videoSeq)
            // দ্বিতীয় অডিও ট্র্যাক (মিউজিক/ভয়েস) — ভিডিও ছাড়া শুধু অডিও, মিক্স হয়
            if (project.audios.isNotEmpty()) {
                val audioItems = project.audios.map { a ->
                    val mi = MediaItem.Builder().setUri(a.uri).build()
                    EditedMediaItem.Builder(mi).setRemoveVideo(true).build()
                }
                sequences += EditedMediaItemSequence(audioItems)
            }
            val composition = Composition.Builder(sequences).build()

            // Media3 1.4.1-এ Listener-এ onProgress নেই — ProgressHolder দিয়ে পোল করা হয়।
            val holder = ProgressHolder()
            val t = Transformer.Builder(this)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, result: ExportResult) {
                        _progress.value = 1f
                        _status.value = "সম্পন্ন ✓"
                        _outputUri.value = Uri.fromFile(outputFile)
                        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                        nm.notify(NOTIF_ID, notification(100, "সম্পন্ন ✓"))
                        stopSelf()
                    }
                    override fun onError(
                        composition: Composition, result: ExportResult,
                        exception: ExportException
                    ) {
                        _error.value = "রেন্ডার ব্যর্থ: ${exception.message}"
                        _status.value = "ব্যর্থ"
                        stopSelf()
                    }
                })
                .build()
            transformer = t
            t.start(composition, outputFile!!.absolutePath)
            // অগ্রগতি পোল: ৩০০ মি.সে. পরপর — নোটিফিকেশন + অ্যাপের বার আপডেট হয়
            scope.launch(Dispatchers.Default) {
                while (_progress.value < 1f && _error.value == null) {
                    try {
                        t.getProgress(holder)
                        val p = (holder.progress / 100f).coerceIn(0f, 1f)
                        _progress.value = p
                        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                        nm.notify(NOTIF_ID, notification((p * 100).toInt(), "রেন্ডার হচ্ছে…"))
                    } catch (_: Exception) { }
                    if (_status.value == "সম্পন্ন ✓" || _status.value == "ব্যর্থ") break
                    delay(300)
                }
            }
        } catch (e: Exception) {
            _error.value = "রেন্ডার শুরু হয়নি: ${e.message}"
            _status.value = "ব্যর্থ"
            stopSelf()
        }
    }

    override fun onDestroy() {
        transformer?.cancel()
        scope.cancel()
        super.onDestroy()
    }
}
