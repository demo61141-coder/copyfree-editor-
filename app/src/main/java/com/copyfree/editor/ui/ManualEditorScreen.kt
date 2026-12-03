package com.copyfree.editor.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.copyfree.editor.audio.VoiceRecorder
import com.copyfree.editor.export.ExportService
import com.copyfree.editor.model.AudioTrackItem
import com.copyfree.editor.model.BlurBox
import com.copyfree.editor.model.EditorViewModel
import com.copyfree.editor.model.ExportQuality
import com.copyfree.editor.model.PipItem
import com.copyfree.editor.model.TextOverlayItem
import com.copyfree.editor.ui.components.BUILTIN_STICKERS
import com.copyfree.editor.ui.components.ChipRow
import com.copyfree.editor.ui.components.LabeledSlider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import kotlin.math.abs
import kotlin.math.roundToInt

private val FILTERS = listOf(
    "normal" to "সাধারণ", "warm" to "উষ্ণ", "cool" to "শীতল", "bw" to "সাদা-কালো",
    "vintage" to "ভিনটেজ", "vivid" to "উজ্জ্বল", "soft" to "নরম", "sharp" to "শার্প",
)
private val TRANSITIONS = listOf(
    "none" to "নেই", "fade" to "ফেড", "slide" to "স্লাইড",
    "zoom" to "জুম", "dissolve" to "ডিসলভ", "wipe" to "ওয়াইপ",
)

/** ম্যানুয়াল এডিটর — টাইমলাইন + প্রিভিউ + সব টুল। */
@Composable
fun ManualEditorScreen(vm: EditorViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsState()
    val canUndo by vm.canUndo.collectAsState()
    val canRedo by vm.canRedo.collectAsState()
    val progress by ExportService.progress.collectAsState()
    val status by ExportService.status.collectAsState()
    val error by ExportService.error.collectAsState()
    val output by ExportService.outputUri.collectAsState()
    var selectedClip by remember { mutableStateOf<String?>(null) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showBgDialog by remember { mutableStateOf(false) }
    var stickerUrl by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    val recorder = remember { VoiceRecorder(ctx) }

    val sel = state.clips.firstOrNull { it.id == selectedClip } ?: state.clips.firstOrNull()

    // প্রিভিউ প্লেয়ার — বাছা ক্লিপটি দেখায়
    val player = remember {
        ExoPlayer.Builder(ctx).build().apply { playWhenReady = false }
    }
    DisposableEffect(sel?.uri, sel?.startMs, sel?.endMs) {
        val clip = sel
        if (clip != null) {
            val clipping = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(clip.startMs)
                .apply { if (clip.endMs > 0) setEndPositionMs(clip.endMs) }
                .build()
            val item = MediaItem.Builder().setUri(clip.uri)
                .setClippingConfiguration(clipping).build()
            player.setMediaItem(item)
            player.prepare()
        }
        onDispose { }
    }
    DisposableEffect(Unit) { onDispose { player.release() } }

    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            // দৈর্ঘ্য জানা নেই বলে endMs=0 (পুরোটা); এক্সপোর্টে শেষ-সীমা দেওয়া হয় না
            vm.addClip(uri, uri.lastPathSegment ?: "ভিডিও", 0)
            vm.showToast("ভিডিও যোগ হয়েছে")
        }
    }
    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.addAudio(AudioTrackItem(uri = uri, name = "মিউজিক", kind = "music"))
    }
    val pickPip = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val isVid = ctx.contentResolver.getType(uri)?.startsWith("video") == true
            vm.addPip(PipItem(uri = uri, isVideo = isVid))
        }
    }
    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.addText(
            TextOverlayItem(text = "", isLogo = true, imageUri = uri, x = 0.85f, y = 0.08f)
        )
    }

    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("✂️ ম্যানুয়াল এডিট", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Row {
                OutlinedButton(onClick = { vm.undo() }, enabled = canUndo) { Text("↩ Undo") }
                Spacer(Modifier.width(6.dp))
                OutlinedButton(onClick = { vm.redo() }, enabled = canRedo) { Text("↪ Redo") }
            }
        }

        // ---- প্রিভিউ ----
        if (sel != null) {
            Box(Modifier.fillMaxWidth().height(240.dp).background(Color.Black)) {
                AndroidView(factory = { c -> PlayerView(c).apply { this.player = player } },
                    modifier = Modifier.fillMaxSize())
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Button(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
                    Text(if (player.isPlaying) "⏸ থামান" else "▶ চালান")
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = {
                    sel?.let { vm.splitClip(it.id, player.currentPosition) }
                }) { Text("✂ এইখানে কাটুন") }
            }
        } else {
            OutlinedButton(onClick = { pickVideo.launch("video/*") },
                modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("＋ ভিডিও যোগ করুন", fontSize = 17.sp)
            }
        }

        // ---- টাইমলাইন: ক্লিপ চিপ (লং-প্রেস ধরে টেনে ক্রম বদল) ----
        Text("টাইমলাইন — চিপ ধরে টেনে ক্রম বদলান", fontSize = 15.sp,
            modifier = Modifier.padding(top = 10.dp))
        LazyRow(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            itemsIndexed(state.clips, key = { _, c -> c.id }) { index, clip ->
                var offsetX by remember { mutableStateOf(0f) }
                Card(
                    modifier = Modifier.padding(end = 8.dp)
                        .offset { IntOffset(offsetX.roundToInt(), 0) }
                        .pointerInput(index, state.clips.size) {
                            detectDragGesturesAfterLongPress(
                                onDrag = { _, d -> offsetX += d.x },
                                onDragEnd = {
                                    if (abs(offsetX) > 120f) {
                                        val dir = if (offsetX > 0) 1 else -1
                                        vm.moveClip(index, (index + dir).coerceIn(0, state.clips.size - 1))
                                    }
                                    offsetX = 0f
                                },
                                onDragCancel = { offsetX = 0f },
                            )
                        }
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text(clip.name.take(18), fontSize = 14.sp,
                            color = if (clip.id == sel?.id) Color(0xFFFF7A1A) else Color.White)
                        Text("ফিল্টার: ${FILTERS.firstOrNull { it.first == clip.filter }?.second ?: ""} • ${clip.speed}x",
                            fontSize = 12.sp)
                        Row {
                            TextButton(onClick = { selectedClip = clip.id }) { Text("বাছুন") }
                            TextButton(onClick = { vm.removeClip(clip.id) }) { Text("মুছুন") }
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = { pickVideo.launch("video/*") }) { Text("＋ আরেকটি ক্লিপ যোগ করুন") }

        // ---- বাছা ক্লিপের এডিট ----
        sel?.let { clip ->
            Text("ক্লিপ: ${clip.name.take(20)}", fontSize = 16.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 10.dp))
            if (clip.endMs > 0) {
                LabeledSlider("শুরু (মি.সে.)", clip.startMs.toFloat(), 0f..(clip.endMs - 500).toFloat().coerceAtLeast(0f),
                    { vm.updateClip(clip.id) { c -> c.copy(startMs = it.toLong()) } },
                    { "${(it / 1000).toInt()} সেকেন্ড" })
                LabeledSlider("শেষ (মি.সে.)", clip.endMs.toFloat(), (clip.startMs + 500).toFloat()..(clip.endMs.toFloat()),
                    { vm.updateClip(clip.id) { c -> c.copy(endMs = it.toLong()) } },
                    { "${(it / 1000).toInt()} সেকেন্ড" })
            } else {
                Text("ট্রিম: ভিডিওর দৈর্ঘ্য পড়া হলে স্লাইডার আসবে (এক্সপোর্টে পুরো ভিডিও যাবে)।", fontSize = 13.sp)
            }
            ChipRow("ফিল্টার", FILTERS.map { it.second },
                FILTERS.firstOrNull { it.first == clip.filter }?.second ?: "সাধারণ") { label ->
                val key = FILTERS.first { it.second == label }.first
                vm.updateClip(clip.id) { c -> c.copy(filter = key) }
            }
            LabeledSlider("উজ্জ্বলতা", clip.brightness, -0.5f..0.5f,
                { vm.updateClip(clip.id) { c -> c.copy(brightness = it) } })
            LabeledSlider("কনট্রাস্ট", clip.contrast, 0.5f..1.5f,
                { vm.updateClip(clip.id) { c -> c.copy(contrast = it) } })
            LabeledSlider("স্যাচুরেশন", clip.saturation, 0f..2f,
                { vm.updateClip(clip.id) { c -> c.copy(saturation = it) } })
            ChipRow("স্পিড (কার্ভ)", listOf("0.5x স্লো", "1x", "1.5x", "2x ফাস্ট"),
                when (clip.speed) { 0.5f -> "0.5x স্লো"; 1.5f -> "1.5x"; 2f -> "2x ফাস্ট"; else -> "1x" }) { label ->
                val s = when (label) { "0.5x স্লো" -> 0.5f; "1.5x" -> 1.5f; "2x ফাস্ট" -> 2f; else -> 1f }
                vm.updateClip(clip.id) { c -> c.copy(speed = s) }
            }
            ChipRow("ট্রানজিশন (পরের ক্লিপে যাওয়ার সময়)", TRANSITIONS.map { it.second },
                TRANSITIONS.firstOrNull { it.first == clip.transitionIn }?.second ?: "নেই") { label ->
                val key = TRANSITIONS.first { it.second == label }.first
                vm.updateClip(clip.id) { c -> c.copy(transitionIn = key) }
            }
            Text("নোট: v1-এ ট্রানজিশন প্রিভিউতে নাম হিসেবে থাকে; এক্সপোর্টে আপাতত হার্ড কাট হয় (Media3 1.4-এ ক্লিপের মাঝে ট্রানজিশন API নেই) — v1.1-এ কাস্টম শেডারে আসবে।",
                fontSize = 12.sp)
            Text("কী-ফ্রেম মোশন (প্যান/জুম)", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp))
            LabeledSlider("শুরু জুম", clip.keyStartScale, 1f..2f,
                { vm.updateClip(clip.id) { c -> c.copy(keyStartScale = it) } }, { "%.2fx".format(it) })
            LabeledSlider("শেষ জুম", clip.keyEndScale, 1f..2f,
                { vm.updateClip(clip.id) { c -> c.copy(keyEndScale = it) } }, { "%.2fx".format(it) })
            Text("v1-এ এক্সপোর্টে শুরুর জুম প্রয়োগ হয়; শুরু→শেষ অ্যানিমেশন v1.1-এ (Transformer-এ সময়-ভিত্তিক জুমের জন্য কাস্টম শেডার লাগে)।",
                fontSize = 12.sp)
        }

        // ---- টেক্সট / স্টিকার / লোগো ----
        Text("টেক্সট, স্টিকার, লোগো", fontSize = 16.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 12.dp))
        Row {
            Button(onClick = { showTextDialog = true }) { Text("＋ টেক্সট") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { pickLogo.launch("image/*") }) { Text("লোগো/PNG") }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            BUILTIN_STICKERS.forEach { s ->
                TextButton(onClick = {
                    vm.addText(TextOverlayItem(text = s, fontSizeSp = 64f, x = 0.5f, y = 0.5f))
                }) { Text(s, fontSize = 22.sp) }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            TextField(value = stickerUrl, onValueChange = { stickerUrl = it },
                label = { Text("অনলাইন GIF/PNG লিংক") }, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(6.dp))
            Button(onClick = {
                val url = stickerUrl.trim()
                if (url.isNotEmpty()) {
                    scope.launch(Dispatchers.IO) {
                        try {
                            val f = File(ctx.cacheDir, "sticker_${System.currentTimeMillis()}.png")
                            URL(url).openStream().use { input -> f.outputStream().use { input.copyTo(it) } }
                            withContext(Dispatchers.Main) {
                                vm.addText(TextOverlayItem(text = "", isLogo = true,
                                    imageUri = Uri.fromFile(f), x = 0.5f, y = 0.5f))
                                vm.showToast("অনলাইন স্টিকার যোগ হয়েছে")
                            }
                        } catch (e: Exception) {
                            withContext(Dispatchers.Main) { vm.showToast("ডাউনলোড হয়নি: ${e.message}") }
                        }
                    }
                }
            }) { Text("যোগ করুন") }
        }
        state.texts.forEach { t ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (t.isLogo) "লোগো/ছবি" else "টেক্সট: ${t.text.take(20)}", fontSize = 14.sp)
                TextButton(onClick = { vm.removeText(t.id) }) { Text("মুছুন") }
            }
        }

        // ---- অডিও: ২ ট্র্যাক, ভয়েস রেকর্ড, ডাকিং ----
        Text("অডিও", fontSize = 16.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 12.dp))
        Row {
            OutlinedButton(onClick = { pickAudio.launch("audio/*") }) { Text("＋ মিউজিক/অডিও") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                if (!recording) {
                    if (recorder.start() != null) recording = true
                    else vm.showToast("রেকর্ড শুরু হয়নি — মাইক অনুমতি দিন")
                } else {
                    val f = recorder.stop()
                    recording = false
                    if (f != null) vm.addAudio(AudioTrackItem(
                        uri = Uri.fromFile(f), name = "ভয়েস রেকর্ড", kind = "voice"))
                    else vm.showToast("রেকর্ড হয়নি")
                }
            }) { Text(if (recording) "● থামান (রেকর্ড হচ্ছে…)" else "🎙 ভয়েস রেকর্ড") }
        }
        state.audios.forEach { a ->
            Column {
                Text("${a.name} (${a.kind})", fontSize = 14.sp)
                LabeledSlider("ভলিউম", a.volume, 0f..1f,
                    { v -> vm.updateAudio(a.id) { item -> item.copy(volume = v) } })
                Row {
                    Text("ভয়েস চললে মিউজিক কমবে (ডাকিং): ${if (a.ducking) "চালু" else "বন্ধ"}", fontSize = 13.sp)
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { vm.removeAudio(a.id) }) { Text("মুছুন") }
                }
            }
        }
        Text("নোট: ডাকিং ও ভলিউম প্রিভিউতে কাজ করে; এক্সপোর্টে v1-এ অডিও মিক্স হয় কিন্তু ভলিউম/ডাকিং প্রয়োগ হয় না (Media3 1.4-এ অডিও-ভলিউম এফেক্ট নেই) — v1.1-এ আসবে।",
            fontSize = 12.sp)

        // ---- ওভারলে ভিডিও, ব্লার, ক্রোমা, রেশিও ----
        Text("ওভারলে, ব্লার, ক্রোমা", fontSize = 16.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 12.dp))
        Row {
            OutlinedButton(onClick = { pickPip.launch("video/*") }) { Text("＋ ওভারলে ভিডিও") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { vm.addBlur(BlurBox()) }) { Text("＋ ব্লার বক্স (লোগো ঢাকতে)") }
        }
        Text("ব্লার বক্স: ${state.blurs.size}টি — প্রিভিউতে ঝাপসা দেখায়, এক্সপোর্টে মোজাইক বসে।",
            fontSize = 13.sp)
        state.blurs.forEach { b ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("ব্লার বক্স (${(b.x * 100).toInt()}%, ${(b.y * 100).toInt()}%)", fontSize = 14.sp)
                TextButton(onClick = { vm.removeBlur(b.id) }) { Text("মুছুন") }
            }
        }
        ChipRow("ক্রোমা কি (সবুজ/নীল পর্দা)", listOf("বন্ধ", "সবুজ", "নীল"),
            if (!state.chromaEnabled) "বন্ধ" else if (state.chromaColor == "blue") "নীল" else "সবুজ") { label ->
            when (label) {
                "বন্ধ" -> vm.setChroma(false, state.chromaColor, state.chromaThreshold, state.chromaSmoothness)
                "সবুজ" -> vm.setChroma(true, "green", state.chromaThreshold, state.chromaSmoothness)
                "নীল" -> vm.setChroma(true, "blue", state.chromaThreshold, state.chromaSmoothness)
            }
        }
        if (state.chromaEnabled) {
            LabeledSlider("থ্রেশহোল্ড", state.chromaThreshold, 0.05f..0.8f,
                { vm.setChroma(true, state.chromaColor, it, state.chromaSmoothness) })
            LabeledSlider("মসৃণতা", state.chromaSmoothness, 0f..0.6f,
                { vm.setChroma(true, state.chromaColor, state.chromaThreshold, it) })
            Text("ক্রোমা এক্সপোর্টে আসল কাস্টম শেডারে হয় (সবুজ/নীল জায়গায় কালো বসে — MP4 স্বচ্ছতা রাখে না)। প্রিভিউতে লাইভ ক্রোমা v1-এ নেই।",
                fontSize = 12.sp)
        }
        OutlinedButton(onClick = { showBgDialog = true }) { Text("অটো ব্যাকগ্রাউন্ড রিমুভ (নন-গ্রিনস্ক্রিন)") }
        ChipRow("নয়েজ রিডাকশন", listOf("বন্ধ", "চালু"),
            if (state.noiseReduction) "চালু" else "বন্ধ") {
            vm.setNoiseReduction(it == "চালু")
        }
        Text("নোট: নয়েজ রিডাকশন v1-এ টগল হিসেবে সংরক্ষিত; এক্সপোর্টে প্রয়োগ v1.1-এ (অডিও এফেক্ট API নেই)।",
            fontSize = 12.sp)

        // ---- রেশিও, কোয়ালিটি, এক্সপোর্ট ----
        ChipRow("রেশিও", listOf("9:16", "16:9", "1:1", "4:5"), state.ratio) { vm.setRatio(it) }
        ChipRow("কোয়ালিটি", listOf("৪৮০পি", "৭২০পি", "১০৮০পি"),
            when (state.quality) {
                ExportQuality.P480 -> "৪৮০পি"
                ExportQuality.P1080 -> "১০৮০পি"
                else -> "৭২০পি"
            }) { label ->
            vm.setQuality(when (label) {
                "৪৮০পি" -> ExportQuality.P480
                "১০৮০পি" -> ExportQuality.P1080
                else -> ExportQuality.P720
            })
        }
        Button(
            onClick = { ExportService.startExport(ctx, state.copy(isAutoMode = false)) },
            enabled = state.clips.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(60.dp),
        ) { Text("⬇ এক্সপোর্ট করুন (ব্যাকগ্রাউন্ডে চলবে)", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(10.dp))
        if (progress > 0f || status != "প্রস্তুত") {
            Text(status, fontSize = 16.sp)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Text("${(progress * 100).toInt()}% — রেন্ডার চলাকালীন অন্য অ্যাপ চালাতে পারেন", fontSize = 14.sp)
            OutlinedButton(onClick = { ExportService.cancelExport(ctx) },
                modifier = Modifier.fillMaxWidth()) { Text("বাতিল করুন") }
        }
        error?.let { Text("⚠ $it", fontSize = 15.sp) }
        output?.let {
            Text("✓ তৈরি: ${it.path}", fontSize = 15.sp)
            Text("ফাইলটি ফোনের Movies/CopyFreeEditor ফোল্ডারে আছে।", fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("← হোমে ফিরুন") }
        Spacer(Modifier.height(24.dp))
    }

    // ---- টেক্সট যোগ করার ডায়ালগ ----
    if (showTextDialog) {
        var text by remember { mutableStateOf("") }
        var size by remember { mutableStateOf(28f) }
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("টেক্সট যোগ করুন") },
            text = {
                Column {
                    TextField(value = text, onValueChange = { text = it },
                        label = { Text("লিখুন…") }, modifier = Modifier.fillMaxWidth())
                    LabeledSlider("অক্ষরের সাইজ", size, 16f..72f, { size = it }, { "${it.toInt()}" })
                    Text("কী-ফ্রেম: টেক্সট শুরুতে ছোট থেকে বড় হবে (ফেড/জুম)।", fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (text.isNotBlank()) {
                        vm.addText(TextOverlayItem(text = text, fontSizeSp = size,
                            keyStartScale = 0.8f, keyEndScale = 1f, anim = "zoom"))
                    }
                    showTextDialog = false
                }) { Text("যোগ করুন") }
            },
            dismissButton = { TextButton(onClick = { showTextDialog = false }) { Text("বাতিল") } },
        )
    }
    if (showBgDialog) {
        AlertDialog(
            onDismissRequest = { showBgDialog = false },
            title = { Text("অটো ব্যাকগ্রাউন্ড রিমুভ") },
            text = { Text("গ্রিনস্ক্রিন ছাড়া ব্যাকগ্রাউন্ড সরাতে ML Kit সেলফি-সেগমেন্টেশন মডেল ডাউনলোড লাগে (~৫০MB+) — হালকা রাখতে v1-এ মডেল বান্ডেল করা হয়নি। ইন্টারনেট থাকলে v1.1-এ মডেল ডাউনলোড করে চালু হবে। আপাতত সবুজ/নীল পর্দার জন্য ‘ক্রোমা কি’ ব্যবহার করুন।") },
            confirmButton = { TextButton(onClick = { showBgDialog = false }) { Text("বুঝেছি") } },
        )
    }
}
