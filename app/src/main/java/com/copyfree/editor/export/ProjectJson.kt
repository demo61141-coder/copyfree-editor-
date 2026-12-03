package com.copyfree.editor.export

import android.net.Uri
import com.copyfree.editor.model.*
import org.json.JSONArray
import org.json.JSONObject

/**
 * প্রজেক্ট -> JSON -> ExportService (Intent extra)।
 * Uri স্ট্রিং হিসেবে যায়; ভারী অবজেক্ট Intent-এ পাঠানো হয় না।
 */
object ProjectJson {
    fun encode(p: ProjectState): String {
        val o = JSONObject()
        o.put("ratio", p.ratio)
        o.put("quality", p.quality.name)
        o.put("chromaEnabled", p.chromaEnabled)
        o.put("chromaColor", p.chromaColor)
        o.put("chromaThreshold", p.chromaThreshold.toDouble())
        o.put("chromaSmoothness", p.chromaSmoothness.toDouble())
        o.put("noiseReduction", p.noiseReduction)
        o.put("isAutoMode", p.isAutoMode)
        o.put("bgRemoveEnabled", p.bgRemoveEnabled)
        val clips = JSONArray()
        for (c in p.clips) {
            clips.put(JSONObject().apply {
                put("uri", c.uri.toString()); put("name", c.name)
                put("startMs", c.startMs); put("endMs", c.endMs)
                put("speed", c.speed.toDouble()); put("filter", c.filter)
                put("brightness", c.brightness.toDouble())
                put("contrast", c.contrast.toDouble())
                put("saturation", c.saturation.toDouble())
                put("keyStartScale", c.keyStartScale.toDouble())
                put("keyEndScale", c.keyEndScale.toDouble())
            })
        }
        o.put("clips", clips)
        val texts = JSONArray()
        for (t in p.texts) {
            texts.put(JSONObject().apply {
                put("text", t.text); put("isLogo", t.isLogo)
                put("imageUri", t.imageUri?.toString() ?: "")
                put("fontSizeSp", t.fontSizeSp.toDouble())
                put("colorArgb", t.colorArgb)
                put("x", t.x.toDouble()); put("y", t.y.toDouble())
                put("scale", t.scale.toDouble())
                put("startMs", t.startMs); put("endMs", t.endMs)
                put("keyStartScale", t.keyStartScale.toDouble())
                put("keyEndScale", t.keyEndScale.toDouble())
            })
        }
        o.put("texts", texts)
        val audios = JSONArray()
        for (a in p.audios) {
            audios.put(JSONObject().apply {
                put("uri", a.uri.toString()); put("name", a.name)
                put("kind", a.kind); put("volume", a.volume.toDouble())
                put("startMs", a.startMs); put("ducking", a.ducking)
            })
        }
        o.put("audios", audios)
        val blurs = JSONArray()
        for (b in p.blurs) {
            blurs.put(JSONObject().apply {
                put("x", b.x.toDouble()); put("y", b.y.toDouble())
                put("w", b.w.toDouble()); put("h", b.h.toDouble())
                put("strength", b.strength.toDouble()); put("mosaic", b.mosaic)
            })
        }
        o.put("blurs", blurs)
        val auto = JSONObject().apply {
            put("corner", p.auto.corner); put("zoomPercent", p.auto.zoomPercent)
            put("saturation", p.auto.saturation.toDouble())
            put("brightness", p.auto.brightness.toDouble())
            put("speed", p.auto.speed.toDouble())
            put("normalizeAudio", p.auto.normalizeAudio)
            put("addDefaultLogo", p.auto.addDefaultLogo)
        }
        o.put("auto", auto)
        return o.toString()
    }

    fun decode(s: String): ProjectState {
        val o = JSONObject(s)
        val clips = mutableListOf<TimelineClip>()
        val ca = o.optJSONArray("clips") ?: JSONArray()
        for (i in 0 until ca.length()) {
            val c = ca.getJSONObject(i)
            clips += TimelineClip(
                uri = Uri.parse(c.getString("uri")), name = c.optString("name", "ভিডিও"),
                startMs = c.optLong("startMs"), endMs = c.optLong("endMs"),
                speed = c.optDouble("speed", 1.0).toFloat(),
                filter = c.optString("filter", "normal"),
                brightness = c.optDouble("brightness", 0.0).toFloat(),
                contrast = c.optDouble("contrast", 1.0).toFloat(),
                saturation = c.optDouble("saturation", 1.0).toFloat(),
                keyStartScale = c.optDouble("keyStartScale", 1.0).toFloat(),
                keyEndScale = c.optDouble("keyEndScale", 1.0).toFloat(),
            )
        }
        val texts = mutableListOf<TextOverlayItem>()
        val ta = o.optJSONArray("texts") ?: JSONArray()
        for (i in 0 until ta.length()) {
            val t = ta.getJSONObject(i)
            val img = t.optString("imageUri", "")
            texts += TextOverlayItem(
                text = t.optString("text", ""), isLogo = t.optBoolean("isLogo"),
                imageUri = if (img.isEmpty()) null else Uri.parse(img),
                fontSizeSp = t.optDouble("fontSizeSp", 28.0).toFloat(),
                colorArgb = t.optInt("colorArgb", -1),
                x = t.optDouble("x", 0.5).toFloat(), y = t.optDouble("y", 0.85).toFloat(),
                scale = t.optDouble("scale", 1.0).toFloat(),
                startMs = t.optLong("startMs"), endMs = t.optLong("endMs"),
                keyStartScale = t.optDouble("keyStartScale", 1.0).toFloat(),
                keyEndScale = t.optDouble("keyEndScale", 1.0).toFloat(),
            )
        }
        val audios = mutableListOf<AudioTrackItem>()
        val aa = o.optJSONArray("audios") ?: JSONArray()
        for (i in 0 until aa.length()) {
            val a = aa.getJSONObject(i)
            audios += AudioTrackItem(
                uri = Uri.parse(a.getString("uri")), name = a.optString("name", "অডিও"),
                kind = a.optString("kind", "music"),
                volume = a.optDouble("volume", 1.0).toFloat(),
                startMs = a.optLong("startMs"), ducking = a.optBoolean("ducking", true),
            )
        }
        val blurs = mutableListOf<BlurBox>()
        val ba = o.optJSONArray("blurs") ?: JSONArray()
        for (i in 0 until ba.length()) {
            val b = ba.getJSONObject(i)
            blurs += BlurBox(
                x = b.optDouble("x", 0.85).toFloat(), y = b.optDouble("y", 0.08).toFloat(),
                w = b.optDouble("w", 0.18).toFloat(), h = b.optDouble("h", 0.08).toFloat(),
                strength = b.optDouble("strength", 0.7).toFloat(),
                mosaic = b.optBoolean("mosaic", true),
            )
        }
        val au = o.optJSONObject("auto") ?: JSONObject()
        return ProjectState(
            clips = clips, texts = texts, audios = audios, blurs = blurs,
            ratio = o.optString("ratio", "9:16"),
            quality = runCatching { ExportQuality.valueOf(o.optString("quality", "P720")) }
                .getOrDefault(ExportQuality.P720),
            chromaEnabled = o.optBoolean("chromaEnabled"),
            chromaColor = o.optString("chromaColor", "green"),
            chromaThreshold = o.optDouble("chromaThreshold", 0.4).toFloat(),
            chromaSmoothness = o.optDouble("chromaSmoothness", 0.3).toFloat(),
            noiseReduction = o.optBoolean("noiseReduction"),
            isAutoMode = o.optBoolean("isAutoMode"),
            bgRemoveEnabled = o.optBoolean("bgRemoveEnabled"),
            auto = AutoEditSettings(
                corner = au.optString("corner", "top-right"),
                zoomPercent = au.optInt("zoomPercent", 5),
                saturation = au.optDouble("saturation", 1.08).toFloat(),
                brightness = au.optDouble("brightness", 1.02).toFloat(),
                speed = au.optDouble("speed", 1.03).toFloat(),
                normalizeAudio = au.optBoolean("normalizeAudio", true),
                addDefaultLogo = au.optBoolean("addDefaultLogo", false),
            ),
        )
    }
}
