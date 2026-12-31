package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.local.AdminSettings
import com.example.data.local.AttendanceDao
import com.example.data.local.AttendanceEntity
import com.example.data.local.EmbeddingCodec
import com.example.data.local.PeriodDao
import com.example.data.local.PeriodEntity
import com.example.data.local.StudentDao
import com.example.data.local.StudentEntity
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class AttendanceAction {
    CHECK_IN,
    CHECK_OUT
}

sealed interface InsertStudentResult {
    data class Success(val studentId: Long) : InsertStudentResult
    data object DuplicateRegistration : InsertStudentResult
}

sealed interface PeriodActionResult {
    data class Success(
        val record: AttendanceEntity,
        val action: AttendanceAction,
        val isRepeat: Boolean = false
    ) : PeriodActionResult
    data class NotCheckedInYet(val studentName: String) : PeriodActionResult
}

/**
 * ملخص ترتيب الطالب بالدرجة والنسبة المئوية وفارق الحضور بالثانية.
 */
data class StudentRanking(
    val rank: Int,
    val student: StudentEntity,
    val totalSessionsAttended: Int,
    val totalPossibleSessions: Int,
    val onTimeCount: Int,
    val lateCount: Int,
    val completedCheckOuts: Int,
    val totalWorkedMinutes: Int,
    val attendancePercent: Double,
    val avgDelaySeconds: Double,
    val score: Double,
    val earliestCheckInMs: Long
)

class AttendanceRepository(
    private val studentDao: StudentDao,
    private val attendanceDao: AttendanceDao,
    private val periodDao: PeriodDao
) {
    val studentsFlow: Flow<List<StudentEntity>> = studentDao.observeAllStudents()
    val allAttendanceFlow: Flow<List<AttendanceEntity>> = attendanceDao.observeAllAttendance()
    val periodsFlow: Flow<List<PeriodEntity>> = periodDao.observeAllPeriods()

    fun observeAttendanceForToday(): Flow<List<AttendanceEntity>> {
        return attendanceDao.observeAttendanceForDate(todayDateKey())
    }

    fun observeAttendanceForStudent(studentId: Long): Flow<List<AttendanceEntity>> {
        return attendanceDao.observeAttendanceForStudent(studentId)
    }

    suspend fun ensureDefaultPeriods() {
        if (periodDao.countPeriods() == 0) {
            periodDao.insertPeriod(
                PeriodEntity(
                    name = "الفترة الصباحية",
                    checkInHour = 8,
                    checkInMinute = 0,
                    checkOutHour = 12,
                    checkOutMinute = 0,
                    graceMinutes = 15,
                    sortOrder = 0
                )
            )
            periodDao.insertPeriod(
                PeriodEntity(
                    name = "الفترة المسائية",
                    checkInHour = 16,
                    checkInMinute = 0,
                    checkOutHour = 20,
                    checkOutMinute = 0,
                    graceMinutes = 15,
                    sortOrder = 1
                )
            )
        }
    }

    suspend fun addPeriod(period: PeriodEntity): Long = periodDao.insertPeriod(period)
    suspend fun updatePeriod(period: PeriodEntity) = periodDao.updatePeriod(period)
    suspend fun deletePeriod(periodId: Long) = periodDao.deletePeriodById(periodId)

    suspend fun registerStudent(
        name: String,
        registrationNumber: String,
        embedding: FloatArray
    ): InsertStudentResult {
        val cleanName = name.trim()
        val cleanReg = registrationNumber.trim()
        if (studentDao.findByRegistrationNumber(cleanReg) != null) {
            return InsertStudentResult.DuplicateRegistration
        }
        val entity = StudentEntity(
            name = cleanName,
            registrationNumber = cleanReg,
            embedding = EmbeddingCodec.toByteArray(embedding),
            createdAt = System.currentTimeMillis()
        )
        return InsertStudentResult.Success(studentDao.insertStudent(entity))
    }

    suspend fun deleteStudent(studentId: Long) {
        studentDao.deleteStudentById(studentId)
    }

    /**
     * تسجيل دخول الطالب لفترة محددة بدقة الثانية وحساب فارق الوقت (بالثواني) ودرجة الانضباط.
     */
    suspend fun recordPeriodCheckIn(
        student: StudentEntity,
        period: PeriodEntity,
        similarityScore: Float
    ): PeriodActionResult {
        val dateKey = todayDateKey()
        val existing = attendanceDao.findRecord(student.id, dateKey, period.id)
        if (existing != null) {
            return PeriodActionResult.Success(existing, AttendanceAction.CHECK_IN, isRepeat = true)
        }

        val now = System.currentTimeMillis()
        val delaySeconds = calculateDelaySecondsFromScheduled(
            timestamp = now,
            scheduledHour = period.checkInHour,
            scheduledMinute = period.checkInMinute
        )
        val lateMinutes = calculateLateMinutes(
            arrivalTimestamp = now,
            startHour = period.checkInHour,
            startMinute = period.checkInMinute,
            graceMinutes = period.graceMinutes
        )
        val status = if (lateMinutes > 0) AttendanceEntity.STATUS_LATE else AttendanceEntity.STATUS_PRESENT
        val sessionScore = calculateSessionScore(lateMinutes, hasCheckedOut = false)

        val record = AttendanceEntity(
            studentId = student.id,
            studentName = student.name,
            registrationNumber = student.registrationNumber,
            timestamp = now,
            dateKey = dateKey,
            similarityScore = similarityScore,
            status = status,
            lateMinutes = lateMinutes,
            sessionName = period.name,
            periodId = period.id,
            periodName = period.name,
            checkInTimestamp = now,
            checkOutTimestamp = null,
            workedMinutes = 0,
            checkInDelaySeconds = delaySeconds,
            score = sessionScore
        )
        val id = attendanceDao.insertAttendance(record)
        return PeriodActionResult.Success(record.copy(id = id), AttendanceAction.CHECK_IN)
    }

    /**
     * تسجيل خروج الطالب من فترة محددة وحساب إجمالي مدة الحضور (بالدقائق) وتحديث الدرجة.
     */
    suspend fun recordPeriodCheckOut(
        student: StudentEntity,
        period: PeriodEntity,
        similarityScore: Float
    ): PeriodActionResult {
        val dateKey = todayDateKey()
        val existing = attendanceDao.findRecord(student.id, dateKey, period.id)
            ?: return PeriodActionResult.NotCheckedInYet(student.name)

        if (existing.checkOutTimestamp != null) {
            return PeriodActionResult.Success(existing, AttendanceAction.CHECK_OUT, isRepeat = true)
        }

        val now = System.currentTimeMillis()
        val workedMinutes = ((now - existing.checkInTimestamp).coerceAtLeast(0L) / 60_000L).toInt()
        val updatedScore = calculateSessionScore(existing.lateMinutes, hasCheckedOut = true)
        val updated = existing.copy(
            checkOutTimestamp = now,
            workedMinutes = workedMinutes,
            similarityScore = maxOf(existing.similarityScore, similarityScore),
            score = updatedScore
        )
        attendanceDao.updateAttendance(updated)
        return PeriodActionResult.Success(updated, AttendanceAction.CHECK_OUT)
    }

    suspend fun deleteAttendanceRecord(recordId: Long) {
        attendanceDao.deleteById(recordId)
    }

    suspend fun clearTodayAttendance() {
        attendanceDao.deleteByDate(todayDateKey())
    }

    /**
     * حساب ترتيب الطلاب التراكمي بدقة عالية:
     * 1. الدرجة الإجمالية (60% حضور + 25% انضباط ومبكر + 15% إتمام خروج)
     * 2. نسبة الحضور المئوية
     * 3. متوسط فارق وقت الدخول **بالثانية** (الأسرع والأبكر ولو بثانية واحدة يتقدم!)
     */
    fun computeStudentRankings(
        students: List<StudentEntity>,
        allRecords: List<AttendanceEntity>
    ): List<StudentRanking> {
        if (students.isEmpty()) return emptyList()

        val distinctSessions = allRecords.map { "${it.dateKey}_${it.periodId}" }.toSet()
        val totalPossible = distinctSessions.size.coerceAtLeast(1)

        val rawRankings = students.map { student ->
            val records = allRecords.filter { it.studentId == student.id }
            val attended = records.size
            val onTime = records.count { !it.isLate }
            val late = records.count { it.isLate }
            val completed = records.count { it.checkOutTimestamp != null }
            val worked = records.sumOf { it.workedMinutes }
            val attendancePct = if (distinctSessions.isEmpty()) 0.0 else {
                (attended.toDouble() / totalPossible.toDouble() * 100.0).coerceIn(0.0, 100.0)
            }
            val avgDelaySec = if (records.isEmpty()) Double.MAX_VALUE else {
                records.map { it.checkInDelaySeconds }.average()
            }
            val punctualityPct = if (records.isEmpty()) 0.0 else {
                records.map { r ->
                    (100.0 - (r.lateMinutes * 3.0)).coerceIn(0.0, 100.0)
                }.average()
            }
            val checkoutPct = if (records.isEmpty()) 0.0 else {
                (completed.toDouble() / records.size.toDouble()) * 100.0
            }
            val finalScore = if (distinctSessions.isEmpty()) 0.0 else {
                (attendancePct * 0.60) + (punctualityPct * 0.25) + (checkoutPct * 0.15)
            }
            val earliest = records.minOfOrNull { it.checkInTimestamp } ?: Long.MAX_VALUE

            StudentRanking(
                rank = 0,
                student = student,
                totalSessionsAttended = attended,
                totalPossibleSessions = distinctSessions.size,
                onTimeCount = onTime,
                lateCount = late,
                completedCheckOuts = completed,
                totalWorkedMinutes = worked,
                attendancePercent = attendancePct,
                avgDelaySeconds = avgDelaySec,
                score = finalScore,
                earliestCheckInMs = earliest
            )
        }

        val sorted = rawRankings.sortedWith(
            compareByDescending<StudentRanking> { it.score }
                .thenByDescending { it.attendancePercent }
                .thenBy { it.avgDelaySeconds }
                .thenBy { it.lateCount }
                .thenBy { it.earliestCheckInMs }
                .thenBy { it.student.name }
        )

        return sorted.mapIndexed { index, item -> item.copy(rank = index + 1) }
    }

    /**
     * تصدير CSV (UTF-8 BOM) متوافق مع Microsoft Excel متضمناً الترتيب، الفترات،
     * الدخول والخروج بدقة الثانية، وفارق الثواني، والدرجات.
     */
    fun buildCsvContent(
        headerLine: String,
        records: List<AttendanceEntity>,
        rankings: List<StudentRanking> = emptyList(),
        absentStudents: List<StudentEntity> = emptyList(),
        settings: AdminSettings? = null
    ): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
        val rankByStudentId = rankings.associateBy { it.student.id }
        val sb = StringBuilder()
        sb.append('\uFEFF')

        if (settings != null) {
            sb.append("المقرأة,").append(escapeCsv(settings.academyName)).append('\n')
            if (settings.adminName.isNotBlank()) {
                sb.append("المشرف الإداري,").append(escapeCsv(settings.adminName)).append('\n')
            }
            if (settings.managerName.isNotBlank()) {
                sb.append("المدير,").append(escapeCsv(settings.managerName)).append('\n')
            }
            sb.append("عتبة المطابقة,").append("${(settings.matchThreshold * 100f).toInt()}%").append('\n')
            sb.append('\n')
        }

        sb.append(headerLine).append('\n')
        records.forEach { record ->
            val rank = rankByStudentId[record.studentId]
            val checkInDate = Date(record.checkInTimestamp)
            val checkOutStr = record.checkOutTimestamp?.let { timeFormat.format(Date(it)) } ?: "--:--:--"
            val matchPercent = "${(record.similarityScore * 100f).toInt().coerceIn(0, 100)}%"
            val periodLabel = record.periodName.ifBlank { record.sessionName }
            val delayStr = formatDelaySecondsShort(record.checkInDelaySeconds)
            val scoreStr = String.format(Locale.US, "%.1f", rank?.score ?: record.score)

            sb.append(rank?.rank?.toString() ?: "-").append(',')
                .append(escapeCsv(record.studentName)).append(',')
                .append(escapeCsv(record.registrationNumber)).append(',')
                .append(escapeCsv(periodLabel)).append(',')
                .append(escapeCsv(dateFormat.format(checkInDate))).append(',')
                .append(escapeCsv(timeFormat.format(checkInDate))).append(',')
                .append(escapeCsv(checkOutStr)).append(',')
                .append(record.workedMinutes).append(',')
                .append(escapeCsv(delayStr)).append(',')
                .append(escapeCsv(matchPercent)).append(',')
                .append(escapeCsv(scoreStr)).append(',')
                .append(escapeCsv(record.status)).append(',')
                .append(record.lateMinutes)
                .append('\n')
        }

        if (absentStudents.isNotEmpty()) {
            val today = dateFormat.format(Date())
            absentStudents.forEach { student ->
                val rank = rankByStudentId[student.id]
                val scoreStr = String.format(Locale.US, "%.1f", rank?.score ?: 0.0)
                sb.append(rank?.rank?.toString() ?: "-").append(',')
                    .append(escapeCsv(student.name)).append(',')
                    .append(escapeCsv(student.registrationNumber)).append(',')
                    .append("-").append(',')
                    .append(escapeCsv(today)).append(',')
                    .append("--:--:--").append(',')
                    .append("--:--:--").append(',')
                    .append("0").append(',')
                    .append("-").append(',')
                    .append("0%").append(',')
                    .append(escapeCsv(scoreStr)).append(',')
                    .append(AttendanceEntity.STATUS_ABSENT).append(',')
                    .append("0")
                    .append('\n')
            }
        }
        return sb.toString()
    }

    /**
     * تصدير تقرير Markdown منظم (.md) يضم ترتيب الطلاب بدقة الثانية + سجلات الدخول والخروج.
     */
    fun buildMarkdownReport(
        settings: AdminSettings,
        rankings: List<StudentRanking>,
        records: List<AttendanceEntity>,
        absentStudents: List<StudentEntity>
    ): String {
        val dateDisplay = SimpleDateFormat("EEEE yyyy/MM/dd", Locale.forLanguageTag("ar")).format(Date())
        val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

        return buildString {
            appendLine("# تقرير الحضور والترتيب — ${settings.academyName}")
            appendLine()
            appendLine("- **التاريخ:** $dateDisplay")
            if (settings.managerName.isNotBlank()) appendLine("- **المدير:** ${settings.managerName}")
            if (settings.adminName.isNotBlank()) appendLine("- **المشرف:** ${settings.adminName}")
            appendLine("- **عتبة المطابقة:** ${(settings.matchThreshold * 100f).toInt()}%")
            appendLine()

            appendLine("## 🏆 ترتيب الطلاب (مع التفريق بالثانية)")
            appendLine()
            appendLine("| الترتيب | الاسم | رقم التسجيل | الحضور % | متوسط فرق الوصول | الدرجة |")
            appendLine("| :---: | :--- | :---: | :---: | :---: | :---: |")
            rankings.forEach { r ->
                val delayLabel = if (r.avgDelaySeconds == Double.MAX_VALUE) {
                    "—"
                } else {
                    formatDelaySecondsShort(r.avgDelaySeconds.toLong())
                }
                appendLine(
                    "| ${r.rank} | ${r.student.name} | ${r.student.registrationNumber} | " +
                        "${String.format(Locale.US, "%.1f", r.attendancePercent)}% | $delayLabel | " +
                        "${String.format(Locale.US, "%.1f", r.score)} |"
                )
            }
            appendLine()

            appendLine("## 🕒 سجلات الدخول والخروج التفصيلية")
            appendLine()
            appendLine("| الاسم | الفترة | التاريخ | الدخول | الخروج | المدة (د) | الحالة | التطابق |")
            appendLine("| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |")
            records.forEach { r ->
                val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(r.checkInTimestamp))
                val inT = timeFmt.format(Date(r.checkInTimestamp))
                val outT = r.checkOutTimestamp?.let { timeFmt.format(Date(it)) } ?: "—"
                val pct = "${(r.similarityScore * 100f).toInt()}%"
                appendLine("| ${r.studentName} | ${r.periodName.ifBlank { r.sessionName }} | $d | $inT | $outT | ${r.workedMinutes} | ${r.status} | $pct |")
            }

            if (absentStudents.isNotEmpty()) {
                appendLine()
                appendLine("## ❌ الغائبون اليوم (${absentStudents.size})")
                appendLine()
                absentStudents.forEachIndexed { idx, s ->
                    appendLine("${idx + 1}. ${s.name} (`${s.registrationNumber}`)")
                }
            }
        }
    }

    fun buildExecutiveManagerReport(
        settings: AdminSettings,
        rankings: List<StudentRanking>,
        allStudents: List<StudentEntity>,
        todayRecords: List<AttendanceEntity>
    ): String {
        val dateDisplay = SimpleDateFormat("EEEE yyyy/MM/dd", Locale.forLanguageTag("ar")).format(Date())
        val generatedTime = formatDisplayTimeWithSeconds(System.currentTimeMillis())
        val presentIds = todayRecords.map { it.studentId }.toSet()
        val onTimeRecords = todayRecords.filter { !it.isLate }.sortedBy { it.checkInTimestamp }
        val lateRecords = todayRecords.filter { it.isLate }.sortedBy { it.checkInTimestamp }
        val absentStudents = allStudents.filterNot { presentIds.contains(it.id) }
        val rate = if (allStudents.isEmpty()) 0 else {
            ((presentIds.size.toFloat() / allStudents.size.toFloat()) * 100f).toInt().coerceIn(0, 100)
        }

        return buildString {
            appendLine("📊 التقرير اليومي للحضور — ${settings.academyName}")
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            appendLine("📅 التاريخ: $dateDisplay")
            appendLine("⏰ وقت الإصدار: $generatedTime")
            if (settings.managerName.isNotBlank()) appendLine("👤 المدير: ${settings.managerName}")
            if (settings.adminName.isNotBlank()) appendLine("📝 المشرف: ${settings.adminName}")
            appendLine("🎯 عتبة التطابق التلقائي: ${(settings.matchThreshold * 100f).toInt()}%")
            appendLine()
            appendLine("📈 الملخص:")
            appendLine("• إجمالي الطلاب: ${allStudents.size}")
            appendLine("• الحاضرون في الوقت: ${onTimeRecords.size}")
            appendLine("• المتأخرون: ${lateRecords.size}")
            appendLine("• الغائبون: ${absentStudents.size}")
            appendLine("• نسبة الحضور: $rate%")
            appendLine()

            if (rankings.isNotEmpty() && rankings.any { it.totalSessionsAttended > 0 }) {
                appendLine("🏆 أوائل الطلاب (بالدرجة والثانية):")
                rankings.take(5).forEach { r ->
                    val delay = if (r.avgDelaySeconds == Double.MAX_VALUE) "—" else formatDelaySecondsShort(r.avgDelaySeconds.toLong())
                    appendLine("${r.rank}. ${r.student.name} — ${String.format(Locale.US, "%.1f", r.score)}% ($delay)")
                }
                appendLine()
            }

            if (todayRecords.isNotEmpty()) {
                appendLine("🕒 سجل الدخول والخروج اليوم:")
                todayRecords.forEachIndexed { idx, r ->
                    val inT = formatDisplayTimeWithSeconds(r.checkInTimestamp)
                    val outT = r.checkOutTimestamp?.let { formatDisplayTimeWithSeconds(it) } ?: "لم يُسجل خروج"
                    val periodLabel = r.periodName.ifBlank { r.sessionName }
                    val lateLabel = if (r.lateMinutes > 0) " • متأخر ${r.lateMinutes} د" else ""
                    appendLine("${idx + 1}. ${r.studentName} [$periodLabel] — دخول: $inT | خروج: $outT$lateLabel")
                }
                appendLine()
            }

            if (absentStudents.isNotEmpty()) {
                appendLine("❌ الغائبون (${absentStudents.size}):")
                absentStudents.forEachIndexed { idx, s ->
                    appendLine("${idx + 1}. ${s.name} (${s.registrationNumber})")
                }
                appendLine()
            }
            append("— نظام ${settings.academyName} (يعمل محلياً دون إنترنت)")
        }
    }

    fun writeTempShareableFile(context: Context, fileName: String, content: String): Uri? {
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val file = File(reportsDir, fileName)
            file.writeText(content, Charsets.UTF_8)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (_: Exception) {
            null
        }
    }

    private fun calculateSessionScore(lateMinutes: Int, hasCheckedOut: Boolean): Double {
        val attendancePart = 60.0
        val punctualityPart = (25.0 - lateMinutes * 0.75).coerceIn(0.0, 25.0)
        val checkoutPart = if (hasCheckedOut) 15.0 else 5.0
        return (attendancePart + punctualityPart + checkoutPart).coerceIn(0.0, 100.0)
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n')
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    companion object {
        fun calculateDelaySecondsFromScheduled(
            timestamp: Long,
            scheduledHour: Int,
            scheduledMinute: Int
        ): Long {
            val scheduledCal = Calendar.getInstance().apply {
                timeInMillis = timestamp
                set(Calendar.HOUR_OF_DAY, scheduledHour.coerceIn(0, 23))
                set(Calendar.MINUTE, scheduledMinute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return (timestamp - scheduledCal.timeInMillis) / 1_000L
        }

        fun calculateLateMinutes(
            arrivalTimestamp: Long,
            startHour: Int,
            startMinute: Int,
            graceMinutes: Int
        ): Int {
            val deadlineCal = Calendar.getInstance().apply {
                timeInMillis = arrivalTimestamp
                set(Calendar.HOUR_OF_DAY, startHour.coerceIn(0, 23))
                set(Calendar.MINUTE, startMinute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.MINUTE, graceMinutes.coerceAtLeast(0))
            }
            val diffMs = arrivalTimestamp - deadlineCal.timeInMillis
            if (diffMs <= 0L) return 0
            return ((diffMs / 60_000L) + 1L).toInt()
        }

        fun formatDelaySecondsShort(delaySeconds: Long): String {
            val absSec = abs(delaySeconds)
            val mins = absSec / 60
            val secs = absSec % 60
            return when {
                delaySeconds < 0 -> "مبكر ${mins}د ${secs}ث"
                delaySeconds == 0L -> "على الوقت"
                else -> "بعد ${mins}د ${secs}ث"
            }
        }

        fun formatHourMinute(hour: Int, minute: Int): String {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                set(Calendar.MINUTE, minute.coerceIn(0, 59))
            }
            return SimpleDateFormat("hh:mm a", Locale.forLanguageTag("ar")).format(cal.time)
        }

        fun todayDateKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        fun formatDisplayTimeWithSeconds(timestamp: Long): String =
            SimpleDateFormat("hh:mm:ss a", Locale.forLanguageTag("ar")).format(Date(timestamp))

        fun formatDisplayDateTime(timestamp: Long): String =
            SimpleDateFormat("yyyy/MM/dd  hh:mm:ss a", Locale.forLanguageTag("ar")).format(Date(timestamp))

        fun defaultCsvFileName(): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US)
            return "attendance_aljazaari_${fmt.format(Date())}.csv"
        }

        fun defaultMarkdownFileName(): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US)
            return "report_aljazaari_${fmt.format(Date())}.md"
        }
    }
}
