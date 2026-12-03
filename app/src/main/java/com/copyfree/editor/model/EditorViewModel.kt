package com.copyfree.editor.model

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * এডিটর স্টেট + Undo/Redo।
 * প্রতিটি বদলের আগে আগের অবস্থা undo স্ট্যাকে যায় — তাই যেকোনো এডিট ফেরানো যায়।
 */
class EditorViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(ProjectState())
    val state: StateFlow<ProjectState> = _state.asStateFlow()

    private val undoStack = ArrayDeque<ProjectState>()
    private val redoStack = ArrayDeque<ProjectState>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()
    fun showToast(msg: String) { _toast.value = msg }
    fun toastShown() { _toast.value = null }

    private fun commit(newState: ProjectState, undoable: Boolean = true) {
        if (undoable) {
            undoStack.addLast(_state.value)
            if (undoStack.size > 50) undoStack.removeFirst()
            redoStack.clear()
        }
        _state.value = newState
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(_state.value)
        _state.value = undoStack.removeLast()
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = true
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(_state.value)
        _state.value = redoStack.removeLast()
        _canUndo.value = true
        _canRedo.value = redoStack.isNotEmpty()
    }

    // ---- ক্লিপ ----
    fun addClip(uri: Uri, name: String, durationMs: Long) {
        val clip = TimelineClip(uri = uri, name = name, startMs = 0, endMs = durationMs)
        commit(_state.value.copy(clips = _state.value.clips + clip))
    }

    fun removeClip(id: String) =
        commit(_state.value.copy(clips = _state.value.clips.filterNot { it.id == id }))

    fun updateClip(id: String, change: (TimelineClip) -> TimelineClip) =
        commit(_state.value.copy(clips = _state.value.clips.map { if (it.id == id) change(it) else it }))

    /** ক্লিপ ভাগ করা (split): এক ক্লিপ থেকে দুই ক্লিপ, কাটার জায়গায়। */
    fun splitClip(id: String, atMs: Long) {
        val clips = _state.value.clips.toMutableList()
        val i = clips.indexOfFirst { it.id == id }
        if (i < 0) return
        val c = clips[i]
        val cut = c.startMs + atMs
        if (cut <= c.startMs + 300 || cut >= c.endMs - 300) {
            showToast("কাটার জায়গাটা ক্লিপের মাঝখানে রাখুন"); return
        }
        val second = c.copy(id = java.util.UUID.randomUUID().toString(), startMs = cut)
        clips[i] = c.copy(endMs = cut)
        clips.add(i + 1, second)
        commit(_state.value.copy(clips = clips))
    }

    /** ড্র্যাগ-ড্রপে ক্লিপের ক্রম বদল। */
    fun moveClip(from: Int, to: Int) {
        val clips = _state.value.clips.toMutableList()
        if (from !in clips.indices || to !in clips.indices) return
        val item = clips.removeAt(from); clips.add(to, item)
        commit(_state.value.copy(clips = clips))
    }

    // ---- টেক্সট / লোগো / PiP / ব্লার / অডিও ----
    fun addText(item: TextOverlayItem) =
        commit(_state.value.copy(texts = _state.value.texts + item))
    fun removeText(id: String) =
        commit(_state.value.copy(texts = _state.value.texts.filterNot { it.id == id }))
    fun updateText(id: String, change: (TextOverlayItem) -> TextOverlayItem) =
        commit(_state.value.copy(texts = _state.value.texts.map { if (it.id == id) change(it) else it }))

    fun addAudio(item: AudioTrackItem) =
        commit(_state.value.copy(audios = _state.value.audios + item))
    fun removeAudio(id: String) =
        commit(_state.value.copy(audios = _state.value.audios.filterNot { it.id == id }))
    fun updateAudio(id: String, change: (AudioTrackItem) -> AudioTrackItem) =
        commit(_state.value.copy(audios = _state.value.audios.map { if (it.id == id) change(it) else it }))

    fun addPip(item: PipItem) = commit(_state.value.copy(pips = _state.value.pips + item))
    fun removePip(id: String) =
        commit(_state.value.copy(pips = _state.value.pips.filterNot { it.id == id }))

    fun addBlur(box: BlurBox) = commit(_state.value.copy(blurs = _state.value.blurs + box))
    fun removeBlur(id: String) =
        commit(_state.value.copy(blurs = _state.value.blurs.filterNot { it.id == id }))

    fun setRatio(r: String) = commit(_state.value.copy(ratio = r), undoable = false)
    fun setQuality(q: ExportQuality) = commit(_state.value.copy(quality = q), undoable = false)
    fun setAuto(s: AutoEditSettings) = commit(_state.value.copy(auto = s), undoable = false)
    fun setDefaultLogo(uri: Uri?) = commit(_state.value.copy(defaultLogoUri = uri), undoable = false)
    fun setChroma(enabled: Boolean, color: String, threshold: Float, smoothness: Float) =
        commit(_state.value.copy(
            chromaEnabled = enabled, chromaColor = color,
            chromaThreshold = threshold, chromaSmoothness = smoothness
        ), undoable = false)
    fun setBgRemove(enabled: Boolean) =
        commit(_state.value.copy(bgRemoveEnabled = enabled), undoable = false)
    fun setNoiseReduction(enabled: Boolean) =
        commit(_state.value.copy(noiseReduction = enabled), undoable = false)

    fun resetAll() {
        undoStack.clear(); redoStack.clear()
        _state.value = ProjectState()
        _canUndo.value = false; _canRedo.value = false
    }
}
