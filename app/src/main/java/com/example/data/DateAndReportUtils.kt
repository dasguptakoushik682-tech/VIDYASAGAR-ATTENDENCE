package com.example.data

import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.AttendanceSummary
import com.example.model.ClassReportRow
import com.example.model.DefaulterInfo
import com.example.model.SchoolClass
import com.example.model.StudentProfile
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateKeyUtils {
  private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
  private val monthFormat = SimpleDateFormat("yyyy-MM", Locale.US)
  private val yearFormat = SimpleDateFormat("yyyy", Locale.US)
  private val displayDateFormat = SimpleDateFormat("dd MMM yyyy", Locale.US)
  private val monthNameFormat = SimpleDateFormat("MMMM yyyy", Locale.US)

  fun todayKey(): String = synchronized(dateFormat) { dateFormat.format(Date()) }

  fun currentMonthKey(): String = synchronized(monthFormat) { monthFormat.format(Date()) }

  fun currentYearKey(): String = synchronized(yearFormat) { yearFormat.format(Date()) }

  fun formatDisplayDate(dateKey: String): String =
    try {
      val parsed = synchronized(dateFormat) { dateFormat.parse(dateKey) }
      if (parsed != null) synchronized(displayDateFormat) { displayDateFormat.format(parsed) }
      else dateKey
    } catch (_: Exception) {
      dateKey
    }

  fun formatMonthTitle(monthKey: String): String =
    try {
      val parsed = synchronized(monthFormat) { monthFormat.parse(monthKey) }
      if (parsed != null) synchronized(monthNameFormat) { monthNameFormat.format(parsed) }
      else monthKey
    } catch (_: Exception) {
      monthKey
    }

  fun endOfTodayEpochMs(): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 23)
    cal.set(Calendar.MINUTE, 59)
    cal.set(Calendar.SECOND, 59)
    cal.set(Calendar.MILLISECOND, 999)
    return cal.timeInMillis
  }

  fun lastNDaysKeys(days: Int): Set<String> {
    val cal = Calendar.getInstance()
    val keys = mutableSetOf<String>()
    repeat(days) {
      keys.add(synchronized(dateFormat) { dateFormat.format(cal.time) })
      cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    return keys
  }

  fun isValidDateKey(dateKey: String): Boolean =
    Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dateKey)

  fun daysInMonth(monthKey: String): List<String> {
    return try {
      val parts = monthKey.split("-")
      val year = parts[0].toInt()
      val month = parts[1].toInt() - 1
      val cal = Calendar.getInstance()
      cal.clear()
      cal.set(year, month, 1)
      val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
      (1..maxDay).map { day ->
        cal.set(Calendar.DAY_OF_MONTH, day)
        synchronized(dateFormat) { dateFormat.format(cal.time) }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun shiftMonthKey(monthKey: String, deltaMonths: Int): String =
    try {
      val parsed = synchronized(monthFormat) { monthFormat.parse(monthKey) }
      if (parsed != null) {
        val cal = Calendar.getInstance()
        cal.time = parsed
        cal.add(Calendar.MONTH, deltaMonths)
        synchronized(monthFormat) { monthFormat.format(cal.time) }
      } else monthKey
    } catch (_: Exception) {
      monthKey
    }

  fun firstDayOfWeekOffset(monthKey: String): Int {
    return try {
      val parts = monthKey.split("-")
      val year = parts[0].toInt()
      val month = parts[1].toInt() - 1
      val cal = Calendar.getInstance()
      cal.clear()
      cal.set(year, month, 1)
      (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
    } catch (_: Exception) {
      0
    }
  }
}

object AttendanceAnalytics {
  const val LOW_ATTENDANCE_THRESHOLD = 75f

  fun summarize(records: List<AttendanceRecord>): AttendanceSummary {
    if (records.isEmpty()) return AttendanceSummary()
    val present = records.count { it.statusEnum() == AttendanceStatus.PRESENT }
    val absent = records.count { it.statusEnum() == AttendanceStatus.ABSENT }
    val total = present + absent
    val pct = if (total > 0) (present * 100f / total) else 0f
    return AttendanceSummary(
      totalDays = total,
      presentDays = present,
      absentDays = absent,
      percentage = pct,
    )
  }

  fun buildClassRows(
    classes: List<SchoolClass>,
    students: List<StudentProfile>,
    records: List<AttendanceRecord>,
  ): List<ClassReportRow> {
    return classes.map { sc ->
      val classStudents = students.count { it.classId == sc.id }
      val classRecords = records.filter { it.classId == sc.id }
      val summary = summarize(classRecords)
      ClassReportRow(
        classId = sc.id,
        className = sc.displayTitle(),
        totalStudents = classStudents,
        presentCount = summary.presentDays,
        absentCount = summary.absentDays,
        percentage = summary.percentage,
      )
    }
  }

  fun findDefaulters(
    students: List<StudentProfile>,
    records: List<AttendanceRecord>,
    thresholdPercent: Float = LOW_ATTENDANCE_THRESHOLD,
  ): List<DefaulterInfo> {
    val grouped = records.groupBy { it.studentId }
    return students.mapNotNull { student ->
      val list = grouped[student.id].orEmpty()
      if (list.isEmpty()) return@mapNotNull null
      val summary = summarize(list)
      if (summary.percentage < thresholdPercent) {
        DefaulterInfo(
          student = student,
          presentDays = summary.presentDays,
          totalDays = summary.totalDays,
          percentage = summary.percentage,
        )
      } else null
    }.sortedBy { it.percentage }
  }

  fun buildClassLeaderboard(
    students: List<StudentProfile>,
    records: List<AttendanceRecord>,
    limit: Int = 10,
  ): List<com.example.model.LeaderboardEntry> {
    val grouped = records.groupBy { it.studentId }
    val rankedCandidates =
      students.mapNotNull { student ->
        val summary = summarize(grouped[student.id].orEmpty())
        if (summary.totalDays == 0) null
        else Triple(student, summary, student.rollNumber)
      }.sortedWith(
        compareByDescending<Triple<StudentProfile, AttendanceSummary, String>> { it.second.percentage }
          .thenByDescending { it.second.presentDays }
          .thenBy { it.third }
      )
    return rankedCandidates.take(limit.coerceAtLeast(1)).mapIndexed { idx, (student, summary, _) ->
      com.example.model.LeaderboardEntry(
        rank = idx + 1,
        student = student,
        presentDays = summary.presentDays,
        totalDays = summary.totalDays,
        percentage = summary.percentage,
      )
    }
  }
}
