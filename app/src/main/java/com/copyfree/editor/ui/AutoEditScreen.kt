package com.copyfree.editor.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.copyfree.editor.export.ExportService
import com.copyfree.editor.model.AutoEditSettings
import com.copyfree.editor.model.EditorViewModel
import com.copyfree.editor.model.TimelineClip
import com.copyfree.editor.ui.components.ChipRow
import com.copyfree.editor.ui.components.LabeledSlider
import androidx.compose.ui.platform.LocalContext

/**
 * অটো এডিট — ৩ ট্যাপ: ভিডিও বাছুন → অটো এডিট ও এক্সপোর্ট চাপুন → হয়ে গেল।
 * যা যা হয় (সত্যি করে): কর্নার ক্রপ+জুম (লোগো বাইরে ঠেলা),
 * হালকা কালার শিফট, 1.03x স্পিড, ডিফল্ট লোগো (সেট থাকলে)।
 */
@Composable
fun AutoEditScreen(vm: EditorViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val state by vm.state.collectAsState()
    val progress by ExportService.progress.collectAsState()
    val status by ExportService.status.collectAsState()
    val error by ExportService.error.collectAsState()
    val output by ExportService.outputUri.collectAsState()
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var videoName by remember { mutableStateOf("") }
    var auto by remember { mutableStateOf(state.auto) }

    val pickVideo = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            videoUri = uri
            videoName = uri.lastPathSegment ?: "ভিডিও"
        }
    }
    val pickLogo = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> if (uri != null) vm.setDefaultLogo(uri) }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())
    ) {
        Text("⚡ অটো এডিট", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("ভিডিও দিলেই কপিরাইট-ফ্রি করার এডিট নিজে থেকে হবে।",
            fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(16.dp))

        OutlinedButton(onClick = { pickVideo.launch("video/*") },
            modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text(if (videoUri == null) "১. ভিডিও বাছুন" else "ভিডিও: $videoName ✓", fontSize = 17.sp)
        }
        Spacer(Modifier.height(12.dp))

        ChipRow("লোগো কোন কর্নারে? (সেই কর্নার ক্রপ হবে)",
            listOf("উপরে-ডানে", "নিচে-ডানে", "উপরে-বামে", "নিচে-বামে"),
            when (auto.corner) {
                "bottom-right" -> "নিচে-ডানে"
                "top-left" -> "উপরে-বামে"
                "bottom-left" -> "নিচে-বামে"
                else -> "উপরে-ডানে"
            }) { label ->
            auto = auto.copy(corner = when (label) {
                "নিচে-ডানে" -> "bottom-right"
                "উপরে-বামে" -> "top-left"
                "নিচে-বামে" -> "bottom-left"
                else -> "top-right"
            })
        }
        LabeledSlider("জুম (লোগো বাইরে ঠেলতে)", auto.zoomPercent.toFloat(), 0f..15f,
            { auto = auto.copy(zoomPercent = it.toInt()) }, { "${it.toInt()}%" })
        Text("কী হয়: ${auto.zoomPercent}% জুম + কর্নার ক্রপ — কোনো ভুয়া ‘লোগো শনাক্ত’ নয়, আসল ক্রপ।",
            fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))

        OutlinedButton(onClick = { pickLogo.launch("image/*") },
            modifier = Modifier.fillMaxWidth()) {
            Text(if (state.defaultLogoUri == null) "ডিফল্ট লোগো সেট করুন (ঐচ্ছিক)"
            else "ডিফল্ট লোগো সেট আছে ✓ — বদলাতে চাপুন", fontSize = 15.sp)
        }
        Spacer(Modifier.height(8.dp))
        ChipRow("অডিও নরমালাইজ", listOf("চালু", "বন্ধ"),
            if (auto.normalizeAudio) "চালু" else "বন্ধ") {
            auto = auto.copy(normalizeAudio = it == "চালু")
        }
        Text("নোট: v1-এ নরমালাইজ টগলটি সংরক্ষিত হয়; এক্সপোর্টে অডিও লেভেল অপরিবর্তিত থাকে (Media3 1.4-এ অডিও-ভলিউম এফেক্ট নেই) — v1.1-এ আসবে।",
            fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                val uri = videoUri ?: return@Button
                vm.setAuto(auto)
                // অটো প্রজেক্ট: একটাই ক্লিপ, পুরো ভিডিও
                val clip = TimelineClip(uri = uri, name = videoName,
                    startMs = 0, endMs = 0, speed = 1f)
                val project = state.copy(
                    clips = listOf(clip), texts = emptyList(), audios = emptyList(),
                    blurs = emptyList(), pips = emptyList(),
                    auto = auto, isAutoMode = true,
                )
                ExportService.startExport(ctx, project)
            },
            enabled = videoUri != null,
            modifier = Modifier.fillMaxWidth().height(60.dp),
        ) { Text("২. অটো এডিট ও এক্সপোর্ট ▶", fontSize = 19.sp, fontWeight = FontWeight.Bold) }

        Spacer(Modifier.height(16.dp))
        if (progress > 0f || status != "প্রস্তুত") {
            Text(status, fontSize = 16.sp)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Text("${(progress * 100).toInt()}%", fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { ExportService.cancelExport(ctx) },
                modifier = Modifier.fillMaxWidth()) { Text("বাতিল করুন") }
        }
        error?.let { Text("⚠ $it", fontSize = 15.sp) }
        output?.let {
            Text("✓ তৈরি: ${it.path}", fontSize = 15.sp)
            Text("ফাইলটি ফোনের Movies/CopyFreeEditor ফোল্ডারে আছে।", fontSize = 13.sp)
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text("← হোমে ফিরুন")
        }
    }
}
