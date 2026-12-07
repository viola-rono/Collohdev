package com.developersforrum.company.app.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.data.remote.dto.FormattingRunDto
import com.developersforrum.company.app.data.repository.PostPublishOutcome
import com.developersforrum.company.app.data.repository.PostRepository
import com.developersforrum.company.app.media.PostMediaHelper
import com.developersforrum.company.app.media.PostPhotoPrepareOutcome
import com.developersforrum.company.app.media.PostVideoPrepareOutcome
import com.developersforrum.company.app.media.PreparedPostPhoto
import com.developersforrum.company.app.media.PreparedPostVideo
import com.developersforrum.company.app.media.ProfileMediaProcessor
import com.developersforrum.company.app.media.MediaCropKind
import com.developersforrum.company.app.media.MediaValidationResult
import com.developersforrum.company.app.media.CropViewportParams
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CreatePostUiState(
    val textValue: TextFieldValue = TextFieldValue(""),
    val formattingRuns: List<FormattingRunDto> = emptyList(),
    val activeBold: Boolean = false,
    val activeItalic: Boolean = false,
    val activeUnderline: Boolean = false,
    val activeTextColorHex: String? = null,
    val selectedBackgroundId: String = "",
    val fontId: String = "jakarta",
    val fontSizeSp: Int = 18,
    val audience: String = "public",
    val attachedPhotos: List<PreparedPostPhoto> = emptyList(),
    val attachedVideo: PreparedPostVideo? = null,
    val animatedPlaceholder: String = "",
    val isAutoTypingPaused: Boolean = false,
    val backgroundLimitNotice: Boolean = false,
    val isPreparingMedia: Boolean = false,
    val isPublishing: Boolean = false,
    val feedbackMessage: String? = null,
    val publishedSuccessOffline: Boolean? = null
)

class CreatePostViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val deviceProvider = com.developersforrum.company.app.security.DeviceIdentityProvider(application)
    private val postRepository = PostRepository(
        context = application,
        sessionVault = com.developersforrum.company.app.security.EncryptedSessionVault(application, deviceProvider),
        postVault = com.developersforrum.company.app.security.EncryptedPostVault(application),
        connectivity = com.developersforrum.company.app.network.ConnectivityObserver(application),
        api = com.developersforrum.company.app.data.remote.NetworkClientFactory.createAuthApi(deviceProvider)
    )

    private val _uiState = MutableStateFlow(CreatePostUiState())
    val uiState: StateFlow<CreatePostUiState> = _uiState.asStateFlow()

    private val autoTypePhrases = listOf(
        "Share your ideas,\ncode, or inspiration...",
        "Shipping something cool\nin Kotlin or Rust?",
        "Ask a debugging tip\nor post a code snippet..."
    )

    init {
        startAutoTypingPlaceholderLoop()
    }

    private fun startAutoTypingPlaceholderLoop() {
        viewModelScope.launch {
            var phraseIndex = 0
            while (true) {
                val state = _uiState.value
                if (state.isAutoTypingPaused || state.textValue.text.isNotEmpty()) {
                    delay(350L)
                    continue
                }
                val target = autoTypePhrases[phraseIndex % autoTypePhrases.size]
                // Type forward character by character
                for (i in 1..target.length) {
                    if (_uiState.value.isAutoTypingPaused || _uiState.value.textValue.text.isNotEmpty()) break
                    _uiState.update { it.copy(animatedPlaceholder = target.substring(0, i)) }
                    delay(48L)
                }
                // Pause cleanly at full phrase
                for (tick in 0 until 18) {
                    if (_uiState.value.isAutoTypingPaused || _uiState.value.textValue.text.isNotEmpty()) break
                    delay(100L)
                }
                // Delete character by character
                val currentLen = _uiState.value.animatedPlaceholder.length
                for (i in currentLen - 1 downTo 0) {
                    if (_uiState.value.isAutoTypingPaused || _uiState.value.textValue.text.isNotEmpty()) break
                    _uiState.update { it.copy(animatedPlaceholder = target.substring(0, i)) }
                    delay(26L)
                }
                delay(280L)
                phraseIndex++
            }
        }
    }

    fun onEditorFocused(focused: Boolean) {
        if (focused) {
            _uiState.update { it.copy(isAutoTypingPaused = true) }
        } else if (_uiState.value.textValue.text.isEmpty()) {
            _uiState.update { it.copy(isAutoTypingPaused = false) }
        }
    }

    fun onTextValueChange(newValue: TextFieldValue) {
        val prev = _uiState.value
        val clampedText = if (newValue.text.length > NativeCoreBridge.MAX_POST_CHARS) {
            newValue.text.take(NativeCoreBridge.MAX_POST_CHARS)
        } else {
            newValue.text
        }
        val safeSel = TextRange(
            newValue.selection.start.coerceIn(0, clampedText.length),
            newValue.selection.end.coerceIn(0, clampedText.length)
        )
        val safeValue = newValue.copy(text = clampedText, selection = safeSel)

        val autoRemovedBg = NativeCoreBridge.shouldAutoRemoveBackground(
            clampedText.length,
            prev.selectedBackgroundId
        )

        val updatedRuns = adjustFormattingRunsForTextEdit(
            oldText = prev.textValue.text,
            newText = clampedText,
            oldRuns = prev.formattingRuns,
            activeBold = prev.activeBold,
            activeItalic = prev.activeItalic,
            activeUnderline = prev.activeUnderline,
            activeColorHex = prev.activeTextColorHex
        )

        val paused = clampedText.isNotEmpty() || prev.isAutoTypingPaused
        _uiState.update {
            it.copy(
                textValue = safeValue,
                formattingRuns = updatedRuns,
                isAutoTypingPaused = paused,
                selectedBackgroundId = if (autoRemovedBg) "" else it.selectedBackgroundId,
                backgroundLimitNotice = if (autoRemovedBg) true else if (clampedText.length <= NativeCoreBridge.MAX_BG_POST_CHARS) false else it.backgroundLimitNotice,
                feedbackMessage = null
            )
        }
    }

    fun toggleBold() = toggleFormattingFlag(flag = "bold")
    fun toggleItalic() = toggleFormattingFlag(flag = "italic")
    fun toggleUnderline() = toggleFormattingFlag(flag = "underline")

    fun setTextColor(hexOrNull: String?) {
        val state = _uiState.value
        val sel = state.textValue.selection
        if (!sel.collapsed) {
            val start = minOf(sel.start, sel.end)
            val end = maxOf(sel.start, sel.end)
            val run = FormattingRunDto(
                start = start,
                end = end,
                bold = state.activeBold,
                italic = state.activeItalic,
                underline = state.activeUnderline,
                colorHex = hexOrNull
            )
            _uiState.update {
                it.copy(
                    activeTextColorHex = hexOrNull,
                    formattingRuns = mergeRun(it.formattingRuns, run)
                )
            }
        } else {
            _uiState.update { it.copy(activeTextColorHex = hexOrNull) }
        }
    }

    private fun toggleFormattingFlag(flag: String) {
        val state = _uiState.value
        val newBold = if (flag == "bold") !state.activeBold else state.activeBold
        val newItalic = if (flag == "italic") !state.activeItalic else state.activeItalic
        val newUnderline = if (flag == "underline") !state.activeUnderline else state.activeUnderline
        val sel = state.textValue.selection

        if (!sel.collapsed) {
            val start = minOf(sel.start, sel.end)
            val end = maxOf(sel.start, sel.end)
            val run = FormattingRunDto(
                start = start,
                end = end,
                bold = newBold,
                italic = newItalic,
                underline = newUnderline,
                colorHex = state.activeTextColorHex
            )
            _uiState.update {
                it.copy(
                    activeBold = newBold,
                    activeItalic = newItalic,
                    activeUnderline = newUnderline,
                    formattingRuns = mergeRun(it.formattingRuns, run)
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    activeBold = newBold,
                    activeItalic = newItalic,
                    activeUnderline = newUnderline
                )
            }
        }
    }

    fun selectBackground(bgId: String) {
        val currentText = _uiState.value.textValue.text
        if (bgId.isNotEmpty() && currentText.length > NativeCoreBridge.MAX_BG_POST_CHARS) {
            _uiState.update {
                it.copy(
                    selectedBackgroundId = "",
                    backgroundLimitNotice = true
                )
            }
            return
        }
        val clean = NativeCoreBridge.sanitizeBackgroundId(bgId)
        _uiState.update {
            it.copy(
                selectedBackgroundId = if (it.selectedBackgroundId == clean) "" else clean,
                backgroundLimitNotice = false,
                attachedPhotos = if (clean.isNotEmpty()) emptyList() else it.attachedPhotos,
                attachedVideo = if (clean.isNotEmpty()) null else it.attachedVideo
            )
        }
    }

    fun clearBackgroundNotice() {
        _uiState.update { it.copy(backgroundLimitNotice = false) }
    }

    fun cycleFontSize() {
        val sizes = listOf(15, 18, 22, 26)
        val curr = _uiState.value.fontSizeSp
        val next = sizes[(sizes.indexOf(curr).takeIf { it >= 0 } ?: 1).plus(1) % sizes.size]
        _uiState.update { it.copy(fontSizeSp = next) }
    }

    fun setFontStyle(fontId: String) {
        _uiState.update { it.copy(fontId = NativeCoreBridge.sanitizeFontId(fontId)) }
    }

    fun setFontSize(sizeSp: Int) {
        _uiState.update { it.copy(fontSizeSp = NativeCoreBridge.sanitizeFontSizeSp(sizeSp)) }
    }

    fun setAudience(audience: String) {
        _uiState.update { it.copy(audience = NativeCoreBridge.sanitizePostAudience(audience)) }
    }

    fun addPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isPreparingMedia = true, feedbackMessage = null) }
            val existing = _uiState.value.attachedPhotos.toMutableList()
            val remainingSlots = (PostMediaHelper.MAX_PHOTOS_PER_POST - existing.size).coerceAtLeast(0)
            var rejectedMsg: String? = null

            for (uri in uris.take(remainingSlots)) {
                when (val outcome = PostMediaHelper.preparePostPhoto(getApplication(), uri)) {
                    is PostPhotoPrepareOutcome.Ready -> existing.add(outcome.photo)
                    is PostPhotoPrepareOutcome.Rejected -> rejectedMsg = outcome.reason
                }
            }
            if (uris.size > remainingSlots && remainingSlots == 0) {
                rejectedMsg = "Maximum 20 photos allowed per post"
            }

            _uiState.update {
                it.copy(
                    isPreparingMedia = false,
                    attachedPhotos = existing,
                    attachedVideo = if (existing.isNotEmpty()) null else it.attachedVideo,
                    selectedBackgroundId = if (existing.isNotEmpty()) "" else it.selectedBackgroundId,
                    feedbackMessage = rejectedMsg
                )
            }
        }
    }

    fun updatePhotoCaption(photoId: String, caption: String) {
        val clean = NativeCoreBridge.sanitizePhotoCaption(caption)
        _uiState.update { state ->
            state.copy(
                attachedPhotos = state.attachedPhotos.map {
                    if (it.id == photoId) it.copy(caption = clean) else it
                }
            )
        }
    }

    fun removePhoto(photoId: String) {
        _uiState.update { state ->
            state.copy(attachedPhotos = state.attachedPhotos.filterNot { it.id == photoId })
        }
    }

    fun attachVideo(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isPreparingMedia = true, feedbackMessage = null) }
            when (val outcome = PostMediaHelper.preparePostVideo(getApplication(), uri)) {
                is PostVideoPrepareOutcome.Ready -> {
                    _uiState.update {
                        it.copy(
                            isPreparingMedia = false,
                            attachedVideo = outcome.video,
                            attachedPhotos = emptyList(),
                            selectedBackgroundId = ""
                        )
                    }
                }
                is PostVideoPrepareOutcome.Rejected -> {
                    _uiState.update {
                        it.copy(isPreparingMedia = false, feedbackMessage = outcome.reason)
                    }
                }
            }
        }
    }

    fun updateVideoTrim(startMs: Long, endMs: Long) {
        _uiState.update { state ->
            val v = state.attachedVideo ?: return@update state
            val safeStart = startMs.coerceIn(0L, (v.durationMs - 500L).coerceAtLeast(0L))
            val safeEnd = endMs.coerceIn(safeStart + 500L, v.durationMs.coerceAtLeast(safeStart + 500L))
            state.copy(attachedVideo = v.copy(trimStartMs = safeStart, trimEndMs = safeEnd))
        }
    }

    fun selectSuggestedThumbnail(index: Int) {
        _uiState.update { state ->
            val v = state.attachedVideo ?: return@update state
            state.copy(
                attachedVideo = v.copy(
                    selectedThumbnailIndex = index.coerceIn(0, (v.suggestedThumbnailPaths.size - 1).coerceAtLeast(0)),
                    customThumbnailPath = null
                )
            )
        }
    }

    fun setCustomVideoThumbnail(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isPreparingMedia = true) }
            when (val res = ProfileMediaProcessor.loadAndValidateForCrop(getApplication(), uri)) {
                is MediaValidationResult.ValidPreview -> {
                    val stored = ProfileMediaProcessor.cropStripCompressAndStore(
                        context = getApplication(),
                        sourceBitmap = res.bitmap,
                        crop = CropViewportParams(),
                        kind = MediaCropKind.BACKGROUND
                    )
                    res.bitmap.recycle()
                    _uiState.update { state ->
                        val v = state.attachedVideo ?: return@update state.copy(isPreparingMedia = false)
                        state.copy(
                            isPreparingMedia = false,
                            attachedVideo = v.copy(customThumbnailPath = stored.localPath)
                        )
                    }
                }
                is MediaValidationResult.Rejected -> {
                    _uiState.update {
                        it.copy(isPreparingMedia = false, feedbackMessage = res.reason)
                    }
                }
            }
        }
    }

    fun updateVideoCaption(caption: String) {
        val clean = NativeCoreBridge.sanitizePhotoCaption(caption)
        _uiState.update { state ->
            val v = state.attachedVideo ?: return@update state
            state.copy(attachedVideo = v.copy(caption = clean))
        }
    }

    fun removeVideo() {
        _uiState.update { it.copy(attachedVideo = null) }
    }

    fun publishPost() {
        val state = _uiState.value
        if (state.isPublishing || state.isPreparingMedia) return

        viewModelScope.launch {
            _uiState.update { it.copy(isPublishing = true, feedbackMessage = null) }
            when (val outcome = postRepository.createAndPublishPost(
                rawText = state.textValue.text,
                formattingRuns = state.formattingRuns,
                backgroundId = state.selectedBackgroundId,
                fontId = state.fontId,
                fontSizeSp = state.fontSizeSp,
                audience = state.audience,
                photos = state.attachedPhotos,
                video = state.attachedVideo
            )) {
                is PostPublishOutcome.PublishedOnline -> {
                    _uiState.value = CreatePostUiState(publishedSuccessOffline = false)
                }
                is PostPublishOutcome.QueuedOffline -> {
                    _uiState.value = CreatePostUiState(publishedSuccessOffline = true)
                }
                is PostPublishOutcome.ValidationError -> {
                    _uiState.update {
                        it.copy(isPublishing = false, feedbackMessage = outcome.message)
                    }
                }
            }
        }
    }

    fun consumePublishedBanner() {
        _uiState.update { it.copy(publishedSuccessOffline = null) }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    fun resetDraft() {
        _uiState.value = CreatePostUiState()
    }

    private fun adjustFormattingRunsForTextEdit(
        oldText: String,
        newText: String,
        oldRuns: List<FormattingRunDto>,
        activeBold: Boolean,
        activeItalic: Boolean,
        activeUnderline: Boolean,
        activeColorHex: String?
    ): List<FormattingRunDto> {
        val clipped = oldRuns.mapNotNull { r ->
            val s = r.start.coerceIn(0, newText.length)
            val e = r.end.coerceIn(0, newText.length)
            if (e > s) r.copy(start = s, end = e) else null
        }.toMutableList()

        if (newText.length > oldText.length &&
            (activeBold || activeItalic || activeUnderline || activeColorHex != null)
        ) {
            val delta = newText.length - oldText.length
            val selEnd = _uiState.value.textValue.selection.start
            val start = (selEnd).coerceIn(0, newText.length - delta)
            val end = (start + delta).coerceIn(start, newText.length)
            if (end > start) {
                return mergeRun(
                    clipped,
                    FormattingRunDto(
                        start = start,
                        end = end,
                        bold = activeBold,
                        italic = activeItalic,
                        underline = activeUnderline,
                        colorHex = activeColorHex
                    )
                )
            }
        }
        return clipped
    }

    private fun mergeRun(existing: List<FormattingRunDto>, next: FormattingRunDto): List<FormattingRunDto> {
        if (next.end <= next.start) return existing
        val filtered = existing.filterNot { it.start == next.start && it.end == next.end }
        return (filtered + next).takeLast(64)
    }
}
