package com.copyfree.editor.model

import android.net.Uri
import java.util.UUID

/** একটি টাইমলাইন ক্লিপ — মূল ভিডিওর একটি অংশ। */
data class TimelineClip(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val name: String = "ভিডিও",
    val startMs: Long = 0L,          // মূল ভিডিওতে শুরু
    val endMs: Long = 0L,            // মূল ভিডিওতে শেষ (0 = পুরোটা)
    val speed: Float = 1f,           // 0.5 = স্লো-মো, 2 = ফাস্ট
    val filter: String = "normal",   // normal/warm/cool/bw/vintage/vivid/soft/sharp
    val brightness: Float = 0f,      // -0.5 .. +0.5
    val contrast: Float = 1f,        // 0.5 .. 1.5
    val saturation: Float = 1f,      // 0 .. 2
    val transitionIn: String = "none", // none/fade/slide/zoom/dissolve/wipe
    val keyStartScale: Float = 1f,   // কী-ফ্রেম: শুরুতে জুম
    val keyEndScale: Float = 1f,     // কী-ফ্রেম: শেষে জুম
    val keyStartX: Float = 0f,       // কী-ফ্রেম: শুরুতে X সরণ (-1..1)
    val keyEndX: Float = 0f,
    val keyStartY: Float = 0f,
    val keyEndY: Float = 0f,
)

/** টেক্সট / লোগো ওভারলে — কী-ফ্রেম অ্যানিমেশন সহ। */
data class TextOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isLogo: Boolean = false,
    val imageUri: Uri? = null,       // লোগো/PNG হলে
    val fontSizeSp: Float = 28f,
    val colorArgb: Int = 0xFFFFFFFF.toInt(),
    val x: Float = 0.5f,             // 0..1 (কেন্দ্র)
    val y: Float = 0.85f,
    val scale: Float = 1f,
    val startMs: Long = 0L,
    val endMs: Long = 5000L,
    val anim: String = "fade",       // none/fade/slide/zoom
    val keyStartScale: Float = 1f,
    val keyEndScale: Float = 1f,
    val keyStartOpacity: Float = 1f,
    val keyEndOpacity: Float = 1f,
)

/** অডিও ট্র্যাক — ভিডিওর নিজের সাউন্ড + আলাদা মিউজিক/ভয়েস। */
data class AudioTrackItem(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val name: String,
    val kind: String = "music",      // music / voice / sfx
    val volume: Float = 1f,          // 0..1
    val startMs: Long = 0L,
    val ducking: Boolean = true,     // ভয়েস চললে মিউজিক নিজে থেকে কমবে
)

/** ব্লার/মোজাইক বক্স — লোগো বা ওয়াটারমার্ক ঢাকতে। */
data class BlurBox(
    val id: String = UUID.randomUUID().toString(),
    val x: Float = 0.85f, val y: Float = 0.08f,
    val w: Float = 0.18f, val h: Float = 0.08f,
    val strength: Float = 0.7f,      // 0..1
    val mosaic: Boolean = true,
)

/** পিকচার-ইন-পিকচার ওভারলে ভিডিও/ছবি। */
data class PipItem(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val isVideo: Boolean = true,
    val x: Float = 0.7f, val y: Float = 0.7f,
    val w: Float = 0.3f, val h: Float = 0.3f,
    val startMs: Long = 0L, val endMs: Long = 10000L,
)

/** অটো এডিট চেইন — কী কী হবে, সেটা UI-তে সত্যি করে দেখানো হয়। */
data class AutoEditSettings(
    val corner: String = "top-right", // top-right/bottom-right/top-left/bottom-left
    val zoomPercent: Int = 5,         // লোগো বাইরে ঠেলতে জুম
    val saturation: Float = 1.08f,
    val brightness: Float = 1.02f,
    val speed: Float = 1.03f,
    val normalizeAudio: Boolean = true,
    val addDefaultLogo: Boolean = false,
)

enum class ExportQuality(val label: String, val width: Int, val height: Int) {
    P480("৪৮০পি", 854, 480),
    P720("৭২০পি", 1280, 720),
    P1080("১০৮০পি", 1920, 1080),
}

/** পুরো প্রজেক্টের অবস্থা — Undo স্ট্যাকে এর স্ন্যাপশট রাখা হয়। */
data class ProjectState(
    val clips: List<TimelineClip> = emptyList(),
    val texts: List<TextOverlayItem> = emptyList(),
    val audios: List<AudioTrackItem> = emptyList(),
    val pips: List<PipItem> = emptyList(),
    val blurs: List<BlurBox> = emptyList(),
    val ratio: String = "9:16",
    val quality: ExportQuality = ExportQuality.P720,
    val chromaEnabled: Boolean = false,
    val chromaColor: String = "green", // green/blue
    val chromaThreshold: Float = 0.4f,
    val chromaSmoothness: Float = 0.3f,
    val chromaReplaceWith: String = "color", // color/image
    val bgRemoveEnabled: Boolean = false,    // ML Kit সেলফি সেগমেন্টেশন (ডাউনলোড লাগে)
    val noiseReduction: Boolean = false,
    val defaultLogoUri: Uri? = null,
    val auto: AutoEditSettings = AutoEditSettings(),
    val isAutoMode: Boolean = false,
)
