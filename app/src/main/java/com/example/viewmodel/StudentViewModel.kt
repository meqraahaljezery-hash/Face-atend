package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.AdminSettings
import com.example.data.local.AdminSettingsStore
import com.example.data.local.AttendanceDatabase
import com.example.data.local.AttendanceEntity
import com.example.data.local.PeriodEntity
import com.example.data.local.StudentEntity
import com.example.data.repository.AttendanceAction
import com.example.data.repository.AttendanceRepository
import com.example.data.repository.InsertStudentResult
import com.example.data.repository.PeriodActionResult
import com.example.data.repository.StudentRanking
import com.example.core.audio.ScannerCue
import com.example.ml.EmbeddingResult
import com.example.ml.FaceEmbeddingExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LogFilter {
    TODAY, LATE, ABSENT, ALL
}

sealed interface PeriodScanOutcome {
    data class Success(
        val studentName: String,
        val action: AttendanceAction,
        val similarity: Float,
        val timestamp: Long,
        val lateMinutes: Int,
        val isRepeat: Boolean
    ) : PeriodScanOutcome

    data class NotCheckedInYet(val studentName: String) : PeriodScanOutcome
    data object SpoofSuspect : PeriodScanOutcome
    data object NoMatch : PeriodScanOutcome
}

data class AddStudentDraft(
    val name: String = "",
    val registrationNumber: String = "",
    val capturedEmbedding: FloatArray? = null,
    val capturedFacePreview: Bitmap? = null,
    val nameErrorRes: Int? = null,
    val regErrorRes: Int? = null,
    val faceErrorRes: Int? = null,
    val isSaving: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as AddStudentDraft
        if (name != other.name) return false
        if (registrationNumber != other.registrationNumber) return false
        if (capturedEmbedding != null) {
            if (other.capturedEmbedding == null) return false
            if (!capturedEmbedding.contentEquals(other.capturedEmbedding)) return false
        } else if (other.capturedEmbedding != null) return false
        if (capturedFacePreview != other.capturedFacePreview) return false
        if (nameErrorRes != other.nameErrorRes) return false
        if (regErrorRes != other.regErrorRes) return false
        if (faceErrorRes != other.faceErrorRes) return false
        if (isSaving != other.isSaving) return false
        return true
    }

    override fun hashCode(): Int {
        var result = name.hashCode()
        result = 31 * result + registrationNumber.hashCode()
        result = 31 * result + (capturedEmbedding?.contentHashCode() ?: 0)
        result = 31 * result + (capturedFacePreview?.hashCode() ?: 0)
        result = 31 * result + (nameErrorRes ?: 0)
        result = 31 * result + (regErrorRes ?: 0)
        result = 31 * result + (faceErrorRes ?: 0)
        result = 31 * result + isSaving.hashCode()
        return result
    }
}

sealed interface UiMessage {
    data class Text(val text: String) : UiMessage
}

data class MainUiState(
    val students: List<StudentEntity> = emptyList(),
    val filteredStudents: List<StudentEntity> = emptyList(),
    val periods: List<PeriodEntity> = emptyList(),
    val todayAttendance: List<AttendanceEntity> = emptyList(),
    val allAttendance: List<AttendanceEntity> = emptyList(),
    val visibleAttendanceLogs: List<AttendanceEntity> = emptyList(),
    val absentStudentsToday: List<StudentEntity> = emptyList(),
    val filteredAbsentStudents: List<StudentEntity> = emptyList(),
    val presentStudentIdsToday: Set<Long> = emptySet(),
    val studentRankings: List<StudentRanking> = emptyList(),
    val lateCountToday: Int = 0,
    val onTimeCountToday: Int = 0,
    val averageMatchPercentToday: Int = 0,
    val studentSearchQuery: String = "",
    val logSearchQuery: String = "",
    val logFilter: LogFilter = LogFilter.TODAY,
    val isModelAvailable: Boolean = false,
    val attendanceRatePercent: Int = 0,
    val adminSettings: AdminSettings = AdminSettings(),
    val isAdminUnlocked: Boolean = true
)

class StudentViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AttendanceDatabase.getInstance(application)
    private val repository = AttendanceRepository(
        studentDao = database.studentDao(),
        attendanceDao = database.attendanceDao(),
        periodDao = database.periodDao()
    )
    private val settingsStore = AdminSettingsStore(application)
    val faceExtractor = FaceEmbeddingExtractor(application)

    private val _studentSearchQuery = MutableStateFlow("")
    private val _logSearchQuery = MutableStateFlow("")
    private val _logFilter = MutableStateFlow(LogFilter.TODAY)
    private val _isModelAvailable = MutableStateFlow(faceExtractor.isModelAvailable)
    private val _isAdminUnlocked = MutableStateFlow(!settingsStore.settings.value.hasPinSet)

    private val _selectedPeriod = MutableStateFlow<PeriodEntity?>(null)
    val selectedPeriod: StateFlow<PeriodEntity?> = _selectedPeriod.asStateFlow()

    private val _selectedAction = MutableStateFlow(AttendanceAction.CHECK_IN)
    val selectedAction: StateFlow<AttendanceAction> = _selectedAction.asStateFlow()

    private val _draft = MutableStateFlow(AddStudentDraft())
    val draft: StateFlow<AddStudentDraft> = _draft.asStateFlow()

    private val _scanOutcome = MutableStateFlow<PeriodScanOutcome?>(null)
    val scanOutcome: StateFlow<PeriodScanOutcome?> = _scanOutcome.asStateFlow()

    private val _uiMessages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 8)
    val uiMessages: SharedFlow<UiMessage> = _uiMessages.asSharedFlow()

    private val _studentSavedEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val studentSavedEvent: SharedFlow<Unit> = _studentSavedEvent.asSharedFlow()

    private val _feedbackEvent = MutableSharedFlow<ScannerCue>(extraBufferCapacity = 8)
    val feedbackEvent: SharedFlow<ScannerCue> = _feedbackEvent.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.ensureDefaultPeriods()
        }
    }

    val uiState: StateFlow<MainUiState> = combine(
        combine(
            repository.studentsFlow,
            repository.periodsFlow,
            repository.observeAttendanceForToday(),
            repository.allAttendanceFlow
        ) { students, periods, todayLogs, allLogs ->
            Quad(students, periods, todayLogs, allLogs)
        },
        combine(
            _studentSearchQuery,
            _logSearchQuery,
            _logFilter,
            _isModelAvailable,
            settingsStore.settings,
            _isAdminUnlocked
        ) { arr ->
            @Suppress("UNCHECKED_CAST")
            FilterBundle(
                studentQuery = arr[0] as String,
                logQuery = arr[1] as String,
                filter = arr[2] as LogFilter,
                modelAvailable = arr[3] as Boolean,
                settings = arr[4] as AdminSettings,
                isAdminUnlocked = arr[5] as Boolean
            )
        }
    ) { quad, bundle ->
        val students = quad.first
        val periods = quad.second
        val todayLogs = quad.third
        val allLogs = quad.fourth

        val cleanStudentQuery = bundle.studentQuery.trim()
        val filteredStudents = if (cleanStudentQuery.isEmpty()) {
            students
        } else {
            students.filter {
                it.name.contains(cleanStudentQuery, ignoreCase = true) ||
                    it.registrationNumber.contains(cleanStudentQuery, ignoreCase = true)
            }
        }

        val presentIds = todayLogs.map { it.studentId }.toSet()
        val absentToday = students.filterNot { presentIds.contains(it.id) }
        val lateCount = todayLogs.count { it.isLate }
        val onTimeCount = todayLogs.count { !it.isLate }
        val avgMatch = if (todayLogs.isEmpty()) 0 else {
            (todayLogs.map { it.similarityScore }.average() * 100.0).toInt().coerceIn(0, 100)
        }

        val baseLogs = when (bundle.filter) {
            LogFilter.TODAY -> todayLogs
            LogFilter.LATE -> todayLogs.filter { it.isLate }
            LogFilter.ABSENT -> emptyList()
            LogFilter.ALL -> allLogs
        }

        val cleanLogQuery = bundle.logQuery.trim()
        val visibleLogs = if (cleanLogQuery.isEmpty()) {
            baseLogs
        } else {
            baseLogs.filter {
                it.studentName.contains(cleanLogQuery, ignoreCase = true) ||
                    it.registrationNumber.contains(cleanLogQuery, ignoreCase = true) ||
                    it.periodName.contains(cleanLogQuery, ignoreCase = true)
            }
        }

        val filteredAbsent = if (cleanLogQuery.isEmpty()) {
            absentToday
        } else {
            absentToday.filter {
                it.name.contains(cleanLogQuery, ignoreCase = true) ||
                    it.registrationNumber.contains(cleanLogQuery, ignoreCase = true)
            }
        }

        val rankings = repository.computeStudentRankings(students, allLogs)
        val rate = if (students.isEmpty()) 0 else {
            ((presentIds.size.toFloat() / students.size.toFloat()) * 100f).toInt().coerceIn(0, 100)
        }

        MainUiState(
            students = students,
            filteredStudents = filteredStudents,
            periods = periods,
            todayAttendance = todayLogs,
            allAttendance = allLogs,
            visibleAttendanceLogs = visibleLogs,
            absentStudentsToday = absentToday,
            filteredAbsentStudents = filteredAbsent,
            presentStudentIdsToday = presentIds,
            studentRankings = rankings,
            lateCountToday = lateCount,
            onTimeCountToday = onTimeCount,
            averageMatchPercentToday = avgMatch,
            studentSearchQuery = bundle.studentQuery,
            logSearchQuery = bundle.logQuery,
            logFilter = bundle.filter,
            isModelAvailable = bundle.modelAvailable,
            attendanceRatePercent = rate,
            adminSettings = bundle.settings,
            isAdminUnlocked = if (!bundle.settings.hasPinSet) true else bundle.isAdminUnlocked
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState(
            isModelAvailable = faceExtractor.isModelAvailable,
            adminSettings = settingsStore.settings.value,
            isAdminUnlocked = !settingsStore.settings.value.hasPinSet
        )
    )

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
    private data class FilterBundle(
        val studentQuery: String,
        val logQuery: String,
        val filter: LogFilter,
        val modelAvailable: Boolean,
        val settings: AdminSettings,
        val isAdminUnlocked: Boolean
    )

    // --- Admin PIN Management ---
    fun verifyAndUnlockAdmin(pin: String): Boolean {
        val ok = settingsStore.verifyAdminPin(pin)
        if (ok) {
            _isAdminUnlocked.value = true
        }
        return ok
    }

    fun setAdminPin(pin: String) {
        settingsStore.setAdminPin(pin)
        _isAdminUnlocked.value = true
        viewModelScope.launch {
            _uiMessages.emit(
                UiMessage.Text(getApplication<Application>().getString(R.string.pin_saved_msg))
            )
        }
    }

    fun clearAdminPin() {
        settingsStore.clearAdminPin()
        _isAdminUnlocked.value = true
        viewModelScope.launch {
            _uiMessages.emit(
                UiMessage.Text(getApplication<Application>().getString(R.string.pin_removed_msg))
            )
        }
    }

    fun lockAdmin() {
        if (settingsStore.settings.value.hasPinSet) {
            _isAdminUnlocked.value = false
        }
    }

    // --- Period Management ---
    fun preparePeriodScan(period: PeriodEntity, action: AttendanceAction) {
        _selectedPeriod.value = period
        _selectedAction.value = action
        _scanOutcome.value = null
    }

    fun clearScanOutcome() {
        _scanOutcome.value = null
    }

    fun addPeriod(period: PeriodEntity) {
        viewModelScope.launch {
            repository.addPeriod(period)
            _uiMessages.emit(
                UiMessage.Text(getApplication<Application>().getString(R.string.period_saved_msg, period.name))
            )
        }
    }

    fun updatePeriod(period: PeriodEntity) {
        viewModelScope.launch {
            repository.updatePeriod(period)
            _uiMessages.emit(
                UiMessage.Text(getApplication<Application>().getString(R.string.period_saved_msg, period.name))
            )
        }
    }

    fun deletePeriod(period: PeriodEntity) {
        viewModelScope.launch {
            repository.deletePeriod(period.id)
            _uiMessages.emit(
                UiMessage.Text(getApplication<Application>().getString(R.string.period_deleted_msg))
            )
        }
    }

    // --- Search & Filters ---
    fun updateStudentSearchQuery(query: String) {
        _studentSearchQuery.value = query
    }

    fun updateLogSearchQuery(query: String) {
        _logSearchQuery.value = query
    }

    fun updateLogFilter(filter: LogFilter) {
        _logFilter.value = filter
    }

    fun updateAdminSettings(
        showSavedMessage: Boolean = false,
        transform: (AdminSettings) -> AdminSettings
    ) {
        settingsStore.update(transform)
        if (showSavedMessage) {
            viewModelScope.launch {
                _uiMessages.emit(
                    UiMessage.Text(getApplication<Application>().getString(R.string.admin_settings_saved))
                )
            }
        }
    }

    // --- Student CRUD & Account ---
    fun observeAttendanceForStudent(studentId: Long): Flow<List<AttendanceEntity>> {
        return repository.observeAttendanceForStudent(studentId)
    }

    fun updateDraftName(value: String) {
        _draft.update { it.copy(name = value, nameErrorRes = null) }
    }

    fun updateDraftRegNumber(value: String) {
        _draft.update { it.copy(registrationNumber = value, regErrorRes = null) }
    }

    fun setCapturedFace(embedding: FloatArray, previewBitmap: Bitmap) {
        _draft.update {
            it.copy(
                capturedEmbedding = embedding,
                capturedFacePreview = previewBitmap,
                faceErrorRes = null
            )
        }
    }

    fun clearDraft() {
        _draft.value = AddStudentDraft()
    }

    fun saveStudent() {
        val current = _draft.value
        val nameErr = if (current.name.trim().isEmpty()) R.string.error_name_required else null
        val regErr = if (current.registrationNumber.trim().isEmpty()) R.string.error_reg_required else null
        val faceErr = if (current.capturedEmbedding == null) R.string.error_face_required else null

        if (nameErr != null || regErr != null || faceErr != null) {
            _draft.update { it.copy(nameErrorRes = nameErr, regErrorRes = regErr, faceErrorRes = faceErr) }
            return
        }

        val embedding = current.capturedEmbedding ?: return
        val name = current.name.trim()
        val reg = current.registrationNumber.trim()

        viewModelScope.launch {
            _draft.update { it.copy(isSaving = true) }
            when (repository.registerStudent(name, reg, embedding)) {
                is InsertStudentResult.Success -> {
                    _draft.value = AddStudentDraft()
                    _uiMessages.emit(
                        UiMessage.Text(getApplication<Application>().getString(R.string.msg_student_saved, name))
                    )
                    _studentSavedEvent.emit(Unit)
                }
                InsertStudentResult.DuplicateRegistration -> {
                    _draft.update { it.copy(isSaving = false, regErrorRes = R.string.error_reg_duplicate) }
                }
            }
        }
    }

    fun deleteStudent(student: StudentEntity) {
        viewModelScope.launch {
            repository.deleteStudent(student.id)
            _uiMessages.emit(
                UiMessage.Text(getApplication<Application>().getString(R.string.msg_student_deleted))
            )
        }
    }

    // --- Face Recognition & Period Check-In/Out ---
    fun extractEmbeddingFromFace(faceBitmap: Bitmap): EmbeddingResult {
        val result = faceExtractor.extractEmbedding(faceBitmap)
        if (result is EmbeddingResult.ModelMissing) {
            _isModelAvailable.value = false
        }
        return result
    }

    fun findBestStudentMatch(
        queryEmbedding: FloatArray,
        students: List<StudentEntity>,
        threshold: Float
    ): Pair<StudentEntity, Float>? {
        var bestStudent: StudentEntity? = null
        var bestScore = -1f
        for (student in students) {
            val score = FaceEmbeddingExtractor.cosineSimilarity(queryEmbedding, student.embeddingAsFloatArray())
            if (score > bestScore) {
                bestScore = score
                bestStudent = student
            }
        }
        return if (bestStudent != null && bestScore >= threshold) {
            bestStudent to bestScore
        } else {
            null
        }
    }

    fun onSingleShotFaceMatched(student: StudentEntity, similarity: Float) {
        if (_scanOutcome.value != null) return
        val period = _selectedPeriod.value ?: uiState.value.periods.firstOrNull() ?: return
        val action = _selectedAction.value

        viewModelScope.launch {
            val result = if (action == AttendanceAction.CHECK_IN) {
                repository.recordPeriodCheckIn(student, period, similarity)
            } else {
                repository.recordPeriodCheckOut(student, period, similarity)
            }

            when (result) {
                is PeriodActionResult.Success -> {
                    val ts = if (result.action == AttendanceAction.CHECK_IN) {
                        result.record.checkInTimestamp
                    } else {
                        result.record.checkOutTimestamp ?: System.currentTimeMillis()
                    }
                    _scanOutcome.value = PeriodScanOutcome.Success(
                        studentName = student.name,
                        action = result.action,
                        similarity = similarity,
                        timestamp = ts,
                        lateMinutes = result.record.lateMinutes,
                        isRepeat = result.isRepeat
                    )
                    if (settingsStore.settings.value.feedbackSoundEnabled) {
                        if (result.isRepeat) {
                            _feedbackEvent.emit(ScannerCue.DUPLICATE)
                        } else {
                            // Emit 3-beep confirmation strictly AFTER Room write succeeded
                            _feedbackEvent.emit(ScannerCue.SUCCESS_CONFIRMED)
                        }
                    }
                }
                is PeriodActionResult.NotCheckedInYet -> {
                    _scanOutcome.value = PeriodScanOutcome.NotCheckedInYet(student.name)
                    if (settingsStore.settings.value.feedbackSoundEnabled) {
                        _feedbackEvent.emit(ScannerCue.FAILURE)
                    }
                }
            }
        }
    }

    fun onSpoofSuspectDetected() {
        if (_scanOutcome.value == null) {
            _scanOutcome.value = PeriodScanOutcome.SpoofSuspect
            viewModelScope.launch {
                if (settingsStore.settings.value.feedbackSoundEnabled) {
                    _feedbackEvent.emit(ScannerCue.FAILURE)
                }
            }
        }
    }

    fun onNoFaceMatchDetected() {
        if (_scanOutcome.value == null) {
            _scanOutcome.value = PeriodScanOutcome.NoMatch
            viewModelScope.launch {
                if (settingsStore.settings.value.feedbackSoundEnabled) {
                    _feedbackEvent.emit(ScannerCue.FAILURE)
                }
            }
        }
    }

    fun clearTodayAttendance() {
        viewModelScope.launch {
            repository.clearTodayAttendance()
        }
    }

    // --- Reporting & Multi-Format Exports (CSV Excel + Markdown) ---
    fun buildManagerReportText(): String {
        val state = uiState.value
        return repository.buildExecutiveManagerReport(
            settings = state.adminSettings,
            rankings = state.studentRankings,
            allStudents = state.students,
            todayRecords = state.todayAttendance
        )
    }

    fun buildReportSubject(): String {
        val state = uiState.value
        return getApplication<Application>().getString(
            R.string.report_email_subject,
            state.adminSettings.academyName,
            AttendanceRepository.todayDateKey()
        )
    }

    fun buildMarkdownContent(): String {
        val state = uiState.value
        val records = if (state.logFilter == LogFilter.ALL) state.allAttendance else state.todayAttendance
        return repository.buildMarkdownReport(
            settings = state.adminSettings,
            rankings = state.studentRankings,
            records = records,
            absentStudents = state.absentStudentsToday
        )
    }

    fun createShareableCsvUri(): Uri? {
        val state = uiState.value
        val app = getApplication<Application>()
        val records = if (state.logFilter == LogFilter.ALL) state.allAttendance else state.todayAttendance
        val absent = if (state.logFilter == LogFilter.ALL) emptyList() else state.absentStudentsToday
        if (records.isEmpty() && absent.isEmpty()) return null
        val csv = repository.buildCsvContent(
            headerLine = app.getString(R.string.log_csv_header),
            records = records,
            rankings = state.studentRankings,
            absentStudents = absent,
            settings = state.adminSettings
        )
        return repository.writeTempShareableFile(app, AttendanceRepository.defaultCsvFileName(), csv)
    }

    fun createShareableMarkdownUri(): Uri? {
        val app = getApplication<Application>()
        val md = buildMarkdownContent()
        return repository.writeTempShareableFile(app, AttendanceRepository.defaultMarkdownFileName(), md)
    }

    fun exportAttendanceCsvToUri(uri: Uri) {
        val state = uiState.value
        val records = if (state.logFilter == LogFilter.ALL) state.allAttendance else state.todayAttendance
        val absent = if (state.logFilter == LogFilter.ALL) emptyList() else state.absentStudentsToday
        val app = getApplication<Application>()
        val header = app.getString(R.string.log_csv_header)
        writeTextToUri(uri) {
            repository.buildCsvContent(
                headerLine = header,
                records = records,
                rankings = state.studentRankings,
                absentStudents = absent,
                settings = state.adminSettings
            )
        }
    }

    fun exportStudentCsvToUri(uri: Uri, student: StudentEntity, records: List<AttendanceEntity>) {
        val app = getApplication<Application>()
        val header = app.getString(R.string.log_csv_header)
        writeTextToUri(uri) {
            repository.buildCsvContent(
                headerLine = header,
                records = records,
                rankings = uiState.value.studentRankings.filter { it.student.id == student.id },
                settings = uiState.value.adminSettings
            )
        }
    }

    fun exportMarkdownToUri(uri: Uri) {
        writeTextToUri(uri) { buildMarkdownContent() }
    }

    private fun writeTextToUri(uri: Uri, contentProvider: () -> String) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val success = try {
                val content = contentProvider()
                app.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                    out.flush()
                } != null
            } catch (_: Exception) {
                false
            }
            withContext(Dispatchers.Main) {
                val msgRes = if (success) R.string.log_export_success else R.string.log_export_failed
                _uiMessages.emit(UiMessage.Text(app.getString(msgRes)))
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        faceExtractor.close()
    }
}
