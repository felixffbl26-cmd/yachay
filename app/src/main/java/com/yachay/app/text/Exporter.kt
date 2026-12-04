package com.yachay.app.text

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import androidx.core.content.FileProvider
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Una línea de Markdown ya clasificada, lista para cualquier formato de salida. */
sealed interface Block {
    data class Heading(val level: Int, val text: String) : Block

    data class Bullet(val mark: String, val text: String, val indent: Int) : Block

    data class Paragraph(val text: String) : Block

    data object Rule : Block

    data object Space : Block
}

/** Una porción de texto con o sin negrita/cursiva. */
data class Run(val text: String, val bold: Boolean = false, val italic: Boolean = false)

/**
 * Exporta apuntes a PDF y a Word, y los comparte. Lee el mismo subconjunto de Markdown que se ve en
 * pantalla, con las fórmulas ya pasadas a símbolos.
 */
object Exporter {
    private val NUMBERED = Regex("""^(\d+[.)]) (.*)$""")

    fun blocks(markdown: String): List<Block> =
        markdown.lines().map { raw ->
            val indent = (raw.length - raw.trimStart().length) / 2
            val t = Latex.replaceInText(raw.trim())
            when {
                t.isEmpty() -> Block.Space
                t.startsWith("### ") -> Block.Heading(3, t.removePrefix("### "))
                t.startsWith("## ") -> Block.Heading(2, t.removePrefix("## "))
                t.startsWith("# ") -> Block.Heading(1, t.removePrefix("# "))
                t.startsWith("- ") || t.startsWith("* ") || t.startsWith("• ") -> Block.Bullet("•", t.drop(2), indent)
                t == "---" -> Block.Rule
                NUMBERED.matches(t) -> NUMBERED.find(t)!!.destructured.let { (n, body) -> Block.Bullet(n, body, indent) }
                else -> Block.Paragraph(t)
            }
        }

    /** **negrita** y *cursiva* en porciones. */
    fun runs(text: String): List<Run> {
        val out = ArrayList<Run>()
        val plain = StringBuilder()
        var i = 0

        fun flush() {
            if (plain.isNotEmpty()) out += Run(plain.toString()).also { plain.clear() }
        }
        while (i < text.length) {
            when {
                text.startsWith("**", i) && text.indexOf("**", i + 2) > 0 -> {
                    flush()
                    val end = text.indexOf("**", i + 2)
                    out += Run(text.substring(i + 2, end), bold = true)
                    i = end + 2
                }
                text[i] == '*' && text.indexOf('*', i + 1) > i + 1 -> {
                    flush()
                    val end = text.indexOf('*', i + 1)
                    out += Run(text.substring(i + 1, end), italic = true)
                    i = end + 1
                }
                text[i] == '`' -> i++
                else -> plain.append(text[i++])
            }
        }
        flush()
        return out
    }

    /** Texto para WhatsApp/correo: sin símbolos de Markdown raros y con las fórmulas legibles. */
    fun plainText(title: String, markdown: String): String =
        buildString {
            append(title).append("\n\n")
            blocks(markdown).forEach { b ->
                when (b) {
                    is Block.Heading -> append('\n').append(if (b.level <= 2) b.text.uppercase() else b.text).append('\n')
                    is Block.Bullet -> append("  ".repeat(b.indent)).append(b.mark).append(' ').append(b.text.replace("**", "*")).append('\n')
                    is Block.Paragraph -> append(b.text.replace("**", "*")).append('\n')
                    Block.Rule -> append("———\n")
                    Block.Space -> append('\n')
                }
            }
        }.replace(Regex("\n{3,}"), "\n\n").trim()

    fun writePdf(title: String, subtitle: String, markdown: String, out: OutputStream) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 48
        val width = pageWidth - margin * 2
        var pageNumber = 0
        var page: PdfDocument.Page? = null
        var y = 0f

        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNumber++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            y = margin.toFloat()
        }

        fun draw(text: CharSequence, size: Float, color: Int, bold: Boolean = false, indent: Int = 0, before: Float = 0f) {
            val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
                textSize = size
                this.color = color
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width - indent).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.15f).build()
            if (page == null || y + before + layout.height > pageHeight - margin) newPage()
            y += before
            val canvas = page!!.canvas
            canvas.save()
            canvas.translate((margin + indent).toFloat(), y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height
        }

        draw(title, 22f, Color.BLACK, bold = true)
        draw(subtitle, 11f, Color.GRAY, before = 4f)
        y += 10f
        val accent = Color.rgb(201, 106, 0)
        blocks(markdown).forEach { b ->
            when (b) {
                is Block.Heading ->
                    when (b.level) {
                        1 -> draw(styled(b.text), 18f, Color.BLACK, bold = true, before = 14f)
                        2 -> draw(styled(b.text), 15f, accent, bold = true, before = 14f)
                        else -> draw(styled(b.text), 12.5f, Color.BLACK, bold = true, before = 8f)
                    }
                is Block.Bullet -> draw(styled("${b.mark}  ${b.text}"), 10.5f, Color.rgb(30, 30, 30), indent = 12 + b.indent * 14, before = 2f)
                is Block.Paragraph -> draw(styled(b.text), 10.5f, Color.rgb(30, 30, 30), before = 3f)
                Block.Rule -> y += 8f
                Block.Space -> y += 4f
            }
        }
        page?.let { doc.finishPage(it) }
        doc.writeTo(out)
        doc.close()
    }

    private fun styled(text: String): CharSequence {
        val sb = SpannableStringBuilder()
        runs(text).forEach { r ->
            val start = sb.length
            sb.append(r.text)
            val style = when { r.bold && r.italic -> Typeface.BOLD_ITALIC; r.bold -> Typeface.BOLD; r.italic -> Typeface.ITALIC; else -> null }
            if (style != null) sb.setSpan(StyleSpan(style), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb
    }

    /** Un .docx mínimo (Word, Google Docs y LibreOffice lo abren) con títulos, viñetas y negritas. */
    fun writeDocx(title: String, subtitle: String, markdown: String, out: OutputStream) {
        val body = StringBuilder()

        fun para(runs: List<Run>, size: Int, bold: Boolean = false, color: String? = null, indentTwips: Int = 0, spaceBefore: Int = 60) {
            body.append("<w:p><w:pPr><w:spacing w:before=\"$spaceBefore\" w:after=\"40\"/>")
            if (indentTwips > 0) body.append("<w:ind w:left=\"$indentTwips\" w:hanging=\"240\"/>")
            body.append("</w:pPr>")
            runs.forEach { r ->
                body.append("<w:r><w:rPr>")
                if (bold || r.bold) body.append("<w:b/>")
                if (r.italic) body.append("<w:i/>")
                if (color != null) body.append("<w:color w:val=\"$color\"/>")
                body.append("<w:sz w:val=\"$size\"/></w:rPr><w:t xml:space=\"preserve\">").append(xml(r.text)).append("</w:t></w:r>")
            }
            body.append("</w:p>")
        }
        para(listOf(Run(title)), 40, bold = true, spaceBefore = 0)
        para(listOf(Run(subtitle)), 20, color = "808080")
        blocks(markdown).forEach { b ->
            when (b) {
                is Block.Heading ->
                    when (b.level) {
                        1 -> para(runs(b.text), 34, bold = true, spaceBefore = 240)
                        2 -> para(runs(b.text), 30, bold = true, color = "C96A00", spaceBefore = 240)
                        else -> para(runs(b.text), 25, bold = true, spaceBefore = 160)
                    }
                is Block.Bullet -> para(listOf(Run("${b.mark}  ")) + runs(b.text), 22, indentTwips = 360 + b.indent * 300)
                is Block.Paragraph -> para(runs(b.text), 22)
                Block.Rule, Block.Space -> Unit
            }
        }
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            entry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>""",
            )
            entry(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""",
            )
            entry(
                "word/document.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$body<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134" w:header="0" w:footer="0" w:gutter="0"/></w:sectPr></w:body></w:document>""",
            )
        }
    }

    private fun xml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun safeName(title: String) = title.replace(Regex("""[\\/:*?"<>|]"""), "").take(60).ifBlank { "apuntes" }

    /** Escribe el archivo en la caché y abre el menú de compartir (Drive, WhatsApp, correo, Notion…). */
    fun share(context: Context, title: String, subtitle: String, markdown: String, format: String) {
        val dir = File(context.cacheDir, "export").apply { mkdirs() }
        val file = File(dir, "${safeName(title)}.$format")
        file.outputStream().use { out ->
            if (format == "pdf") writePdf(title, subtitle, markdown, out) else writeDocx(title, subtitle, markdown, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val mime = if (format == "pdf") "application/pdf" else "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        val intent =
            Intent(Intent.ACTION_SEND)
                .setType(mime)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, title)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Compartir apuntes"))
    }

    fun shareText(context: Context, title: String, markdown: String) {
        val intent =
            Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, title)
                .putExtra(Intent.EXTRA_TEXT, plainText(title, markdown))
        context.startActivity(Intent.createChooser(intent, "Compartir apuntes"))
    }
}
