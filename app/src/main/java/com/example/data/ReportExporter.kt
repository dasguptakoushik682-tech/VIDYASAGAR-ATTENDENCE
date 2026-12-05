package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.model.AttendanceRecord
import com.example.model.AttendanceSummary
import com.example.model.ClassReportRow
import com.example.model.StudentProfile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
  PDF("PDF", "pdf", "application/pdf"),
  EXCEL(
    "Excel (.xlsx)",
    "xlsx",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
  ),
}

data class ReportExportPayload(
  val title: String,
  val subtitle: String,
  val periodLabel: String,
  val generatedBy: String,
  val students: List<StudentProfile>,
  val records: List<AttendanceRecord>,
  val classRows: List<ClassReportRow> = emptyList(),
  val fileSlug: String = "attendance_report",
)

data class GeneratedReportFile(
  val file: File,
  val fileName: String,
  val format: ExportFormat,
  val sizeBytes: Long,
)

object ReportExporter {

  private fun safeFileName(slug: String, extension: String): String {
    val cleanSlug = slug.lowercase(Locale.US).replace(Regex("[^a-z0-9_\\-]"), "_").trim('_').ifEmpty { "report" }
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    return "vidyasagar_${cleanSlug}_$stamp.$extension"
  }

  private fun exportsDir(context: Context): File {
    val dir = File(context.cacheDir, "exports")
    if (!dir.exists()) dir.mkdirs()
    return dir
  }

  suspend fun exportPdf(context: Context, payload: ReportExportPayload): Result<GeneratedReportFile> =
    withContext(Dispatchers.IO) {
      try {
        val fileName = safeFileName(payload.fileSlug, ExportFormat.PDF.extension)
        val targetFile = File(exportsDir(context), fileName)

        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val contentWidth = pageWidth - margin * 2

        val titlePaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 42, 67)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          }
        val subtitlePaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(71, 85, 105)
            textSize = 10.5f
          }
        val sectionPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 42, 67)
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          }
        val headerRowPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 255, 255)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          }
        val headerBgPaint =
          Paint().apply {
            color = Color.rgb(16, 42, 67)
            style = Paint.Style.FILL
          }
        val rowBgAltPaint =
          Paint().apply {
            color = Color.rgb(245, 247, 250)
            style = Paint.Style.FILL
          }
        val cellPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 9.5f
          }
        val warnPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(185, 28, 28)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          }
        val okPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(4, 120, 87)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          }
        val dividerPaint =
          Paint().apply {
            color = Color.rgb(203, 213, 225)
            strokeWidth = 0.8f
          }

        val overall: AttendanceSummary = AttendanceAnalytics.summarize(payload.records)
        val grouped = payload.records.groupBy { it.studentId }
        val sortedStudents =
          payload.students.sortedWith(compareBy({ it.classLevel }, { it.section }, { it.rollNumber }))

        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = margin + 12f

        fun startNewPage() {
          document.finishPage(page)
          pageNumber += 1
          page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
          canvas = page.canvas
          y = margin + 12f
          canvas.drawText(
            "VIDYASAGAR INSTITUTE ATTENDANCE REPORT (Page $pageNumber)",
            margin,
            y,
            subtitlePaint,
          )
          y += 18f
          canvas.drawLine(margin, y, margin + contentWidth, y, dividerPaint)
          y += 14f
        }

        fun ensureSpace(neededHeight: Float) {
          if (y + neededHeight > pageHeight - margin) {
            startNewPage()
          }
        }

        // Page 1 Header
        canvas.drawText("VIDYASAGAR INSTITUTE ATTENDANCE APP", margin, y, titlePaint)
        y += 18f
        canvas.drawText(payload.title, margin, y, sectionPaint)
        y += 15f
        canvas.drawText(
          "${payload.subtitle} | Period: ${payload.periodLabel}",
          margin,
          y,
          subtitlePaint,
        )
        y += 13f
        val generatedAt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())
        canvas.drawText(
          "Generated by ${payload.generatedBy} on $generatedAt",
          margin,
          y,
          subtitlePaint,
        )
        y += 14f
        canvas.drawLine(margin, y, margin + contentWidth, y, dividerPaint)
        y += 18f

        // Overall summary box
        canvas.drawText(
          "Summary: Students ${payload.students.size}   |   Present Marks: ${overall.presentDays}   |   Absent Marks: ${overall.absentDays}   |   Rate: ${overall.percentage.toInt()}%",
          margin,
          y,
          sectionPaint,
        )
        y += 18f

        // Optional class breakdown
        if (payload.classRows.isNotEmpty()) {
          ensureSpace(44f)
          canvas.drawText("Class-wise Breakdown", margin, y, sectionPaint)
          y += 10f
          canvas.drawRect(margin, y, margin + contentWidth, y + 20f, headerBgPaint)
          canvas.drawText("Class", margin + 8f, y + 14f, headerRowPaint)
          canvas.drawText("Students", margin + 210f, y + 14f, headerRowPaint)
          canvas.drawText("Present", margin + 290f, y + 14f, headerRowPaint)
          canvas.drawText("Absent", margin + 370f, y + 14f, headerRowPaint)
          canvas.drawText("Rate", margin + 455f, y + 14f, headerRowPaint)
          y += 22f

          payload.classRows.forEachIndexed { idx, row ->
            ensureSpace(22f)
            if (idx % 2 == 1) {
              canvas.drawRect(margin, y, margin + contentWidth, y + 18f, rowBgAltPaint)
            }
            canvas.drawText(row.className.take(28), margin + 8f, y + 13f, cellPaint)
            canvas.drawText(row.totalStudents.toString(), margin + 210f, y + 13f, cellPaint)
            canvas.drawText(row.presentCount.toString(), margin + 290f, y + 13f, cellPaint)
            canvas.drawText(row.absentCount.toString(), margin + 370f, y + 13f, cellPaint)
            val ratePaint = if (row.percentage < AttendanceAnalytics.LOW_ATTENDANCE_THRESHOLD && (row.presentCount + row.absentCount) > 0) warnPaint else okPaint
            canvas.drawText("${row.percentage.toInt()}%", margin + 455f, y + 13f, ratePaint)
            y += 19f
          }
          y += 14f
        }

        // Student Attendance Table
        ensureSpace(48f)
        canvas.drawText("Student Attendance Breakdown (${sortedStudents.size})", margin, y, sectionPaint)
        y += 10f

        fun drawStudentTableHeader() {
          canvas.drawRect(margin, y, margin + contentWidth, y + 20f, headerBgPaint)
          canvas.drawText("Roll", margin + 6f, y + 14f, headerRowPaint)
          canvas.drawText("Student Name", margin + 68f, y + 14f, headerRowPaint)
          canvas.drawText("Class", margin + 230f, y + 14f, headerRowPaint)
          canvas.drawText("P / A", margin + 315f, y + 14f, headerRowPaint)
          canvas.drawText("Rate", margin + 385f, y + 14f, headerRowPaint)
          canvas.drawText("Standing", margin + 435f, y + 14f, headerRowPaint)
          y += 22f
        }

        drawStudentTableHeader()

        sortedStudents.forEachIndexed { idx, stu ->
          if (y + 20f > pageHeight - margin) {
            startNewPage()
            drawStudentTableHeader()
          }
          if (idx % 2 == 1) {
            canvas.drawRect(margin, y, margin + contentWidth, y + 18f, rowBgAltPaint)
          }
          val s = AttendanceAnalytics.summarize(grouped[stu.id].orEmpty())
          val standing =
            when {
              s.totalDays == 0 -> "No Records"
              s.isLowAttendance -> "Low (<75%)"
              else -> "Good"
            }
          val standingPaint =
            when {
              s.totalDays == 0 -> subtitlePaint
              s.isLowAttendance -> warnPaint
              else -> okPaint
            }

          canvas.drawText(stu.rollNumber.take(10), margin + 6f, y + 13f, cellPaint)
          canvas.drawText(stu.fullName.take(26), margin + 68f, y + 13f, cellPaint)
          canvas.drawText("${stu.className} ${stu.section}".take(14), margin + 230f, y + 13f, cellPaint)
          canvas.drawText("${s.presentDays}/${s.absentDays}", margin + 315f, y + 13f, cellPaint)
          canvas.drawText(if (s.totalDays == 0) "-" else "${s.percentage.toInt()}%", margin + 385f, y + 13f, cellPaint)
          canvas.drawText(standing, margin + 435f, y + 13f, standingPaint)
          y += 19f
        }

        document.finishPage(page)
        FileOutputStream(targetFile).use { fos -> document.writeTo(fos) }
        document.close()

        Result.success(
          GeneratedReportFile(
            file = targetFile,
            fileName = fileName,
            format = ExportFormat.PDF,
            sizeBytes = targetFile.length(),
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  suspend fun exportExcel(context: Context, payload: ReportExportPayload): Result<GeneratedReportFile> =
    withContext(Dispatchers.IO) {
      try {
        val fileName = safeFileName(payload.fileSlug, ExportFormat.EXCEL.extension)
        val targetFile = File(exportsDir(context), fileName)
        val bytes = buildExcelWorkbookBytes(payload)
        FileOutputStream(targetFile).use { it.write(bytes) }
        Result.success(
          GeneratedReportFile(
            file = targetFile,
            fileName = fileName,
            format = ExportFormat.EXCEL,
            sizeBytes = targetFile.length(),
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  /**
   * Builds a standards-compliant OOXML Excel Workbook (.xlsx) with two worksheets:
   * 1. "Student Summary" (Metadata, Summary, Optional Class Breakdown, Student Attendance & Warnings)
   * 2. "Daily Records" (Detailed per-record audit trail)
   */
  fun buildExcelWorkbookBytes(payload: ReportExportPayload): ByteArray {
    val overall = AttendanceAnalytics.summarize(payload.records)
    val grouped = payload.records.groupBy { it.studentId }
    val sortedStudents =
      payload.students.sortedWith(compareBy({ it.classLevel }, { it.section }, { it.rollNumber }))
    val generatedAt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

    val summaryRows = mutableListOf<List<String>>()
    summaryRows += listOf("VIDYASAGAR INSTITUTE ATTENDANCE APP", payload.title)
    summaryRows += listOf("Scope", payload.subtitle, "Period", payload.periodLabel)
    summaryRows += listOf("Generated By", payload.generatedBy, "Generated At", generatedAt)
    summaryRows +=
      listOf(
        "Total Students",
        payload.students.size.toString(),
        "Present Marks",
        overall.presentDays.toString(),
        "Absent Marks",
        overall.absentDays.toString(),
        "Overall %",
        "${overall.percentage.toInt()}%",
      )
    summaryRows.add(emptyList())

    if (payload.classRows.isNotEmpty()) {
      summaryRows += listOf("CLASS BREAKDOWN")
      summaryRows += listOf("Class", "Total Students", "Present", "Absent", "Attendance %")
      payload.classRows.forEach { row ->
        summaryRows +=
          listOf(
            row.className,
            row.totalStudents.toString(),
            row.presentCount.toString(),
            row.absentCount.toString(),
            "${row.percentage.toInt()}%",
          )
      }
      summaryRows.add(emptyList())
    }

    summaryRows += listOf("STUDENT ATTENDANCE REPORT")
    summaryRows +=
      listOf(
        "Roll Number",
        "Student Name",
        "Class",
        "Section",
        "Gender",
        "Present Days",
        "Absent Days",
        "Total Days",
        "Attendance %",
        "Warning Status",
      )
    sortedStudents.forEach { stu ->
      val s = AttendanceAnalytics.summarize(grouped[stu.id].orEmpty())
      val statusLabel =
        when {
          s.totalDays == 0 -> "No Records"
          s.isLowAttendance -> "Low Attendance (<75%)"
          else -> "Good Standing"
        }
      summaryRows +=
        listOf(
          stu.rollNumber,
          stu.fullName,
          stu.className,
          stu.section,
          stu.genderEnum().label,
          s.presentDays.toString(),
          s.absentDays.toString(),
          s.totalDays.toString(),
          "${s.percentage.toInt()}%",
          statusLabel,
        )
    }

    val detailRows = mutableListOf<List<String>>()
    detailRows +=
      listOf("Date", "Class", "Roll Number", "Student Name", "Status", "Method", "Marked By", "Notes")
    payload.records.sortedByDescending { it.dateKey }.forEach { rec ->
      detailRows +=
        listOf(
          rec.dateKey,
          rec.className,
          rec.rollNumber,
          rec.studentName,
          rec.statusEnum().label,
          rec.methodEnum().label,
          rec.markedByName,
          rec.notes.orEmpty(),
        )
    }

    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zip ->
      fun writeEntry(name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
      }

      writeEntry(
        "[Content_Types].xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>""",
      )

      writeEntry(
        "_rels/.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""",
      )

      writeEntry(
        "xl/workbook.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Student Summary" sheetId="1" r:id="rId1"/>
    <sheet name="Daily Records" sheetId="2" r:id="rId2"/>
  </sheets>
</workbook>""",
      )

      writeEntry(
        "xl/_rels/workbook.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>""",
      )

      writeEntry(
        "xl/styles.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/></font>
  </fonts>
  <fills count="2">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
  </cellXfs>
</styleSheet>""",
      )

      writeEntry("xl/worksheets/sheet1.xml", buildWorksheetXml(summaryRows, boldRows = setOf(0)))
      writeEntry("xl/worksheets/sheet2.xml", buildWorksheetXml(detailRows, boldRows = setOf(0)))
    }
    return baos.toByteArray()
  }

  private fun buildWorksheetXml(rows: List<List<String>>, boldRows: Set<Int>): String {
    val sb = StringBuilder()
    sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
    rows.forEachIndexed { rowIdx, cols ->
      val rNum = rowIdx + 1
      sb.append("""<row r="$rNum">""")
      cols.forEachIndexed { colIdx, rawVal ->
        val ref = "${columnLetter(colIdx)}$rNum"
        val styleAttr = if (rowIdx in boldRows) """ s="1"""" else ""
        sb.append("""<c r="$ref" t="inlineStr"$styleAttr><is><t>${escapeXml(rawVal)}</t></is></c>""")
      }
      sb.append("</row>")
    }
    sb.append("</sheetData></worksheet>")
    return sb.toString()
  }

  private fun columnLetter(index: Int): String {
    var n = index
    val sb = StringBuilder()
    while (n >= 0) {
      sb.append(('A' + (n % 26)))
      n = (n / 26) - 1
    }
    return sb.reverse().toString()
  }

  private fun escapeXml(input: String): String =
    input
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&apos;")

  fun shareGeneratedFile(context: Context, generated: GeneratedReportFile) {
    val authority = "${context.packageName}.fileprovider"
    val uri = FileProvider.getUriForFile(context, authority, generated.file)
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = generated.format.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Vidyasagar Attendance Report (${generated.format.label})")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    val chooser =
      Intent.createChooser(intent, "Share or Open ${generated.format.label} Report").apply {
        if (context !is android.app.Activity) {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      }
    context.startActivity(chooser)
  }

  suspend fun copyGeneratedFileToUri(
    context: Context,
    generated: GeneratedReportFile,
    targetUri: Uri,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      try {
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
          generated.file.inputStream().use { input -> input.copyTo(out) }
        } ?: return@withContext Result.failure(IllegalStateException("Unable to open destination file"))
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }
}
