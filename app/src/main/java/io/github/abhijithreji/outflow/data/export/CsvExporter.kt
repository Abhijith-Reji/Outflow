package io.github.abhijithreji.outflow.data.export

import java.io.BufferedWriter
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

/**
 * Streaming UTF-8 RFC 4180 CSV exporter (PRD §5).
 * Neutralizes spreadsheet formula injection (even after leading whitespace)
 * before applying RFC 4180 quoting.
 */
object CsvExporter {
    private val HEADERS = listOf(
        "Date",
        "Title",
        "Category",
        "Type",
        "Kind",
        "Payment Method",
        "Amount (INR)",
        "Note",
    )

    private val FORMULA_TRIGGERS = setOf('=', '+', '-', '@', '\t', '\r')

    fun write(snapshot: ReportExportSnapshot, outputStream: OutputStream) {
        BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8)).use { writer ->
            writeRow(writer, HEADERS, neutralizeFormula = false)
            for (row in snapshot.ledgerRows) {
                writeRow(
                    writer,
                    listOf(
                        row.date.toString(),
                        neutralizeCell(row.title),
                        neutralizeCell(row.categoryName),
                        row.categoryType,
                        row.entryKind,
                        row.paymentMethod,
                        ReportSnapshotBuilder.formatPlainDecimalInr(row.amountPaise),
                        neutralizeCell(row.note),
                    ),
                    neutralizeFormula = false,
                )
            }
            writer.flush()
        }
    }

    /**
     * Neutralizes user text that starts with a formula-triggering character
     * directly or after leading whitespace (PRD §5).
     */
    internal fun neutralizeCell(raw: String): String {
        if (raw.isEmpty()) return raw
        val first = raw[0]
        val firstNonWs = raw.firstOrNull { !it.isWhitespace() }
        return if (first in FORMULA_TRIGGERS || (firstNonWs != null && firstNonWs in setOf('=', '+', '-', '@'))) {
            "'$raw"
        } else {
            raw
        }
    }

    internal fun escapeRfc4180(value: String): String {
        val needsQuoting = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuoting) return value
        return "\"${value.replace("\"", "\"\"")}\""
    }

    private fun writeRow(writer: BufferedWriter, cells: List<String>, neutralizeFormula: Boolean) {
        val line = cells.joinToString(",") { cell ->
            val safe = if (neutralizeFormula) neutralizeCell(cell) else cell
            escapeRfc4180(safe)
        }
        writer.write(line)
        writer.write("\r\n")
    }
}
