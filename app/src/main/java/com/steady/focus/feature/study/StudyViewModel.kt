package com.steady.focus.feature.study

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.steady.focus.core.data.DopamineWallet
import com.steady.focus.core.data.NoteSourceType
import com.steady.focus.core.data.PyqAttachment
import com.steady.focus.core.data.PyqPredictionResult
import com.steady.focus.core.data.SavedStudyNote
import com.steady.focus.core.data.SteadyPreferences
import com.steady.focus.core.data.StudyVideoItem
import com.steady.focus.core.data.WhitelistedChannel
import com.steady.focus.core.data.WhitelistedPlaylist
import com.steady.focus.feature.study.pyq.PyqAttachmentProcessor
import com.steady.focus.feature.tutor.data.AiProvider
import com.steady.focus.feature.tutor.data.ByokLlmClient
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class StudyUiState(
    val channels: List<WhitelistedChannel> = emptyList(),
    val playlists: List<WhitelistedPlaylist> = emptyList(),
    val videos: List<StudyVideoItem> = emptyList(),
    val selectedFilter: String = "ALL",
    val isLoadingFeed: Boolean = false,
    val isResolvingSource: Boolean = false,
    val statusMessage: String? = null,
    val isSessionActive: Boolean = false,
    val remainingSeconds: Long = 0L,
    val dopamineWalletEnabled: Boolean = true,
    val dopamineWallet: DopamineWallet = DopamineWallet(),
    val savedNotes: List<SavedStudyNote> = emptyList(),
    val aiConfigured: Boolean = false,
    val aiProvider: AiProvider = AiProvider.GEMINI,
    val isGeneratingNote: Boolean = false,
    val noteErrorMessage: String? = null,
    val pyqAttachments: List<PyqAttachment> = emptyList(),
    val pyqPastedText: String = "",
    val pyqSubject: String = "Physics",
    val pyqExamLevel: String = "Plus Two / HSE",
    val isProcessingPyqFiles: Boolean = false,
    val isPredictingPyq: Boolean = false,
    val isSavingPyqPdf: Boolean = false,
    val pyqErrorMessage: String? = null,
    val pyqPrediction: PyqPredictionResult? = null,
    val savedPyqNote: SavedStudyNote? = null
)

class StudyViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = SteadyPreferences(application.applicationContext)

    private val _uiState = MutableStateFlow(StudyUiState())
    val uiState: StateFlow<StudyUiState> = _uiState.asStateFlow()

    private var sessionEndMillis: Long = 0L
    private var lastSourceSignature: String = ""

    init {
        viewModelScope.launch {
            preferences.stateFlow.collect { state ->
                sessionEndMillis = state.sessionEndTimeMillis
                val now = System.currentTimeMillis()
                val active = sessionEndMillis > now
                val remaining = if (active) ((sessionEndMillis - now) / 1000L).coerceAtLeast(0L) else 0L

                val signature = (state.whitelistedChannels.map { it.id } +
                    state.whitelistedPlaylists.map { it.id }).joinToString(",")

                _uiState.update {
                    it.copy(
                        channels = state.whitelistedChannels,
                        playlists = state.whitelistedPlaylists,
                        isSessionActive = active,
                        remainingSeconds = remaining,
                        dopamineWalletEnabled = state.dopamineWalletEnabled,
                        dopamineWallet = state.dopamineWallet,
                        savedNotes = state.savedNotes,
                        aiConfigured = state.isAiConfigured,
                        aiProvider = state.aiProvider
                    )
                }

                if (signature != lastSourceSignature) {
                    lastSourceSignature = signature
                    refreshFeed()
                }
            }
        }

        viewModelScope.launch {
            while (isActive) {
                val end = sessionEndMillis
                if (end > 0L) {
                    val now = System.currentTimeMillis()
                    if (now < end) {
                        _uiState.update {
                            it.copy(
                                isSessionActive = true,
                                remainingSeconds = ((end - now) / 1000L).coerceAtLeast(0L)
                            )
                        }
                    } else if (_uiState.value.isSessionActive) {
                        _uiState.update { it.copy(isSessionActive = false, remainingSeconds = 0L) }
                    }
                }
                delay(1000L)
            }
        }
    }

    fun selectFilter(filter: String) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun refreshFeed() {
        val channels = _uiState.value.channels
        val playlists = _uiState.value.playlists
        if (channels.isEmpty() && playlists.isEmpty()) {
            _uiState.update { it.copy(videos = emptyList(), isLoadingFeed = false) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFeed = true, statusMessage = null) }
            val channelJobs = channels.map { channel ->
                async { StudyTubeRepository.fetchChannelFeed(channel) }
            }
            val playlistJobs = playlists.map { playlist ->
                async { StudyTubeRepository.fetchPlaylistVideos(playlist) }
            }

            val allVideos = (channelJobs.awaitAll().flatten() + playlistJobs.awaitAll().flatten())
                .distinctBy { it.videoId }
                .sortedByDescending { it.publishedAtMillis }

            _uiState.update {
                it.copy(
                    videos = allVideos,
                    isLoadingFeed = false
                )
            }
        }
    }

    fun addChannel(input: String, onSuccess: () -> Unit = {}) {
        if (input.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingSource = true, statusMessage = null) }
            StudyTubeRepository.resolveChannel(input)
                .onSuccess { channel ->
                    preferences.addWhitelistedChannel(channel)
                    _uiState.update {
                        it.copy(
                            isResolvingSource = false,
                            statusMessage = "Added channel: ${channel.name}"
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isResolvingSource = false,
                            statusMessage = err.message ?: "Failed to resolve YouTube channel."
                        )
                    }
                }
        }
    }

    fun addPlaylist(input: String, subject: String, onSuccess: () -> Unit = {}) {
        if (input.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingSource = true, statusMessage = null) }
            StudyTubeRepository.resolvePlaylist(input, subject)
                .onSuccess { playlist ->
                    preferences.addWhitelistedPlaylist(playlist)
                    _uiState.update {
                        it.copy(
                            isResolvingSource = false,
                            statusMessage = "Added playlist: ${playlist.title}"
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isResolvingSource = false,
                            statusMessage = err.message ?: "Failed to resolve YouTube playlist."
                        )
                    }
                }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun clearNoteError() {
        _uiState.update { it.copy(noteErrorMessage = null) }
    }

    fun createManualNote(
        title: String,
        subject: String,
        body: String,
        aiPolish: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingNote = true, noteErrorMessage = null) }
            val latestState = preferences.stateFlow.first()
            StudyNoteCreator.createAndSaveNote(
                context = getApplication<Application>().applicationContext,
                preferences = preferences,
                state = latestState,
                title = title,
                subject = subject,
                sourceType = NoteSourceType.MANUAL,
                sourceLabel = "Personal Note",
                rawText = body,
                useAiPolish = aiPolish
            ).onSuccess {
                _uiState.update { it.copy(isGeneratingNote = false) }
                onSuccess()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isGeneratingNote = false,
                        noteErrorMessage = err.message ?: "Failed to save note."
                    )
                }
            }
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            val target = _uiState.value.savedNotes.firstOrNull { it.id == noteId }
            if (target != null) {
                StudyPdfGenerator.deletePdfFile(target.pdfFilePath)
            }
            preferences.deleteStudyNote(noteId)
        }
    }

    fun addPyqFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingPyqFiles = true, pyqErrorMessage = null) }
            val current = _uiState.value.pyqAttachments
            PyqAttachmentProcessor.processUris(
                context = getApplication<Application>().applicationContext,
                uris = uris,
                existingAttachments = current
            ).onSuccess { added ->
                _uiState.update {
                    it.copy(
                        pyqAttachments = (it.pyqAttachments + added).take(PyqAttachmentProcessor.MAX_FILES),
                        isProcessingPyqFiles = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isProcessingPyqFiles = false,
                        pyqErrorMessage = err.message ?: "Failed to read selected PYQ file."
                    )
                }
            }
        }
    }

    fun removePyqAttachment(id: String) {
        _uiState.update {
            it.copy(
                pyqAttachments = it.pyqAttachments.filterNot { att -> att.id == id },
                pyqErrorMessage = null
            )
        }
    }

    fun updatePyqSubject(subject: String) {
        _uiState.update { it.copy(pyqSubject = subject) }
    }

    fun updatePyqExamLevel(level: String) {
        _uiState.update { it.copy(pyqExamLevel = level) }
    }

    fun updatePyqPastedText(text: String) {
        _uiState.update { it.copy(pyqPastedText = text) }
    }

    fun clearPyqError() {
        _uiState.update { it.copy(pyqErrorMessage = null) }
    }

    fun predictPyq() {
        val current = _uiState.value
        if (current.isPredictingPyq || current.isProcessingPyqFiles) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isPredictingPyq = true,
                    pyqErrorMessage = null,
                    savedPyqNote = null
                )
            }
            val latestState = preferences.stateFlow.first()
            ByokLlmClient.predictPyqPaper(
                provider = latestState.aiProvider,
                apiKey = latestState.aiApiKey,
                model = latestState.aiModel,
                subjectHint = current.pyqSubject,
                examLevel = current.pyqExamLevel,
                pastedText = current.pyqPastedText,
                attachments = current.pyqAttachments
            ).onSuccess { result ->
                _uiState.update {
                    it.copy(
                        isPredictingPyq = false,
                        pyqPrediction = result
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isPredictingPyq = false,
                        pyqErrorMessage = err.message ?: "Failed to predict PYQ questions."
                    )
                }
            }
        }
    }

    fun saveCurrentPyqAsPdf() {
        val prediction = _uiState.value.pyqPrediction ?: return
        if (_uiState.value.isSavingPyqPdf) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingPyqPdf = true, pyqErrorMessage = null) }
            runCatching {
                StudyNoteCreator.savePyqPredictionAsNote(
                    context = getApplication<Application>().applicationContext,
                    prediction = prediction,
                    preferences = preferences
                )
            }.onSuccess { savedNote ->
                _uiState.update {
                    it.copy(
                        isSavingPyqPdf = false,
                        savedPyqNote = savedNote
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSavingPyqPdf = false,
                        pyqErrorMessage = err.message ?: "Failed to export PYQ A4 PDF."
                    )
                }
            }
        }
    }
}
