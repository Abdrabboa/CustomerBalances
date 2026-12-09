package com.rasid.balances.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class PdfCustomerParserTest {

    /**
     * Builds a synthetic single-page PDF using 2-byte Identity-H CIDs inside literal `(...) Tj`
     * strings (matching iText / iTextSharp visual-RTL presentation-form output).
     */
    private fun buildIdentityHLiteralPdf(textOps: List<Triple<Float, Float, String>>): ByteArray {
        val uniqueChars = textOps.flatMap { it.third.toList() }.distinct()
        val charToCid = LinkedHashMap<Char, Int>()
        uniqueChars.forEachIndexed { idx, ch ->
            // Start CIDs above 0x0100 to exercise multi-byte high+low encoding including 0x010D (\r)
            charToCid[ch] = 0x0105 + idx
        }

        val cmapBuilder = StringBuilder().apply {
            append("/CIDInit /ProcSet findresource begin\n12 dict begin\nbegincmap\n")
            append("1 begincodespacerange\n<0000><FFFF>\nendcodespacerange\n")
            append("${charToCid.size} beginbfchar\n")
            for ((ch, cid) in charToCid) {
                append(String.format("<%04x><%04x>\n", cid, ch.code))
            }
            append("endbfchar\nendcmap\n")
        }

        fun encodeLiteralCidString(s: String): ByteArray {
            val out = ByteArrayOutputStream()
            out.write('('.code)
            for (ch in s) {
                val cid = charToCid[ch] ?: 0
                val bytes = byteArrayOf(((cid shr 8) and 0xFF).toByte(), (cid and 0xFF).toByte())
                for (b in bytes) {
                    val v = b.toInt() and 0xFF
                    when (v) {
                        '('.code, ')'.code, '\\'.code -> {
                            out.write('\\'.code)
                            out.write(v)
                        }
                        else -> out.write(v)
                    }
                }
            }
            out.write(')'.code)
            return out.toByteArray()
        }

        val contentStream = ByteArrayOutputStream()
        for ((x, y, txt) in textOps) {
            contentStream.write("BT\n1 0 0 1 $x $y Tm\n/F1 12 Tf\n".toByteArray(StandardCharsets.ISO_8859_1))
            contentStream.write(encodeLiteralCidString(txt))
            contentStream.write("Tj\nET\n".toByteArray(StandardCharsets.ISO_8859_1))
        }
        val contentBytes = contentStream.toByteArray()
        val cmapBytes = cmapBuilder.toString().toByteArray(StandardCharsets.ISO_8859_1)

        val pdf = ByteArrayOutputStream()
        fun writeStr(s: String) = pdf.write(s.toByteArray(StandardCharsets.ISO_8859_1))
        writeStr("%PDF-1.4\n")
        writeStr("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n")
        writeStr("2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n")
        writeStr("3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >> endobj\n")
        writeStr("4 0 obj << /Type /Font /Subtype /Type0 /Encoding /Identity-H /DescendantFonts [6 0 R] /ToUnicode 7 0 R >> endobj\n")
        writeStr("6 0 obj << /Type /Font /Subtype /CIDFontType2 >> endobj\n")
        writeStr("5 0 obj << /Length ${contentBytes.size} >> stream\n")
        pdf.write(contentBytes)
        writeStr("\nendstream\nendobj\n")
        writeStr("7 0 obj << /Length ${cmapBytes.size} >> stream\n")
        pdf.write(cmapBytes)
        writeStr("\nendstream\nendobj\n%%EOF\n")
        return pdf.toByteArray()
    }

    @Test
    fun parseBytes_decodesTwoByteIdentityHLiteralWithAccountTypeAndSkipsTotals() {
        val ops = listOf(
            Triple(150f, 720f, "\ufe92\ufe8e\ufeb4\ufea4\ufedf\ufe8d \ufecb\ufeee\ufee7"), // نوع الحساب reversed
            Triple(290f, 720f, "\ufeaa\ufef4\ufebc\ufead\ufedf\ufe8d"),                 // الرصيد reversed
            Triple(440f, 720f, "\ufe92\ufe8e\ufeb4\ufea4\ufedf\ufe8d \ufee2\ufeb4\ufe8d"), // اسم الحساب reversed

            Triple(180f, 690f, "\ufeea\ufedf"),                                           // له reversed
            Triple(290f, 690f, "72,000"),
            Triple(490f, 690f, "\ufef0\ufef4\ufea4\ufef4 \ufef4\ufee0\ufe8e\ufea7"),     // خالي يحيى reversed (ي ل ا خ)

            Triple(180f, 660f, "\ufeca\ufef4\ufee0\ufecb"),                               // عليه reversed
            Triple(290f, 660f, "54,000"),
            Triple(490f, 660f, "\ufea3\ufefc\ufebb"),                                     // صلاح reversed with ligature ﻻ (\ufefc) -> ح + ﻻ + ص

            Triple(290f, 630f, "\ufef2\ufee0\ufea4\ufee3 100"),                          // 100 محلي visual
            Triple(410f, 630f, "\ufeea\ufef4\ufee0\ufecb - \ufef2\ufedf\ufe8e\ufee4\ufea0\ufef9\ufe8d \ufeaa\ufef4\ufebc\ufead\ufedf\ufe8d"), // الرصيد الإجمالي - عليه visual

            Triple(40f, 34f, "08-12-2026"),
            Triple(285f, 34f, "1 /"),
            Triple(480f, 34f, "\ufe95\ufe8e\ufe92\ufe8e\ufeb4\ufea4\ufedf\ufe8d \ufe94\ufee7\ufeee\ufeaa\ufee3 \ufed7\ufef4\ufe92\ufec1\ufe97"), // تطبيق مدونة الحسابات reversed
        )

        val bytes = buildIdentityHLiteralPdf(ops)
        val res = PdfCustomerParser.parseBytes(bytes, defaultCurrency = "ريال يمني", defaultCountryCode = "967")

        assertEquals(2, res.items.size)
        assertEquals("خالي يحيى", res.items[0].name)
        assertEquals(-72000.0, res.items[0].balance, 0.001)
        assertEquals("صلاح", res.items[1].name)
        assertEquals(54000.0, res.items[1].balance, 0.001)
    }

    @Test
    fun parseBytes_unsignedCreditStatementWithFooter_resolvesCreditNegativeAndSkipsTafqeet() {
        val ops = listOf(
            Triple(46f, 682f, "\ufeaa\ufef4\ufebc\ufead\ufedf\ufe8d"),                  // الرصيد reversed
            Triple(146f, 682f, "\ufeea\ufedf"),                                          // له reversed
            Triple(235f, 682f, "\ufeca\ufef4\ufee0\ufecb"),                              // عليه reversed
            Triple(393f, 682f, "\ufee2\ufeb4\ufe8d"),                                    // اسم reversed

            Triple(48f, 640f, "18,000"),
            Triple(141f, 640f, "18,000"),
            Triple(445f, 640f, "\ufeaa\ufee4\ufea4\ufe8d"),                              // احمد reversed

            Triple(48f, 610f, "20,000"),
            Triple(234f, 610f, "20,000"),
            Triple(445f, 610f, "\ufef2\ufee0\ufecb"),                                    // علي reversed

            Triple(49f, 577f, "2,000"),
            Triple(141f, 577f, "18,000"),
            Triple(234f, 577f, "20,000"),
            Triple(313f, 577f, "\ufef2\ufedf\ufe8e\ufee4\ufea0\ufef9\ufe8d"),            // الاجمالي reversed

            Triple(164f, 556f, "\ufedd\ufe8e\ufef4\ufead : \ufee2\ufedc\ufef4\ufee0\ufecb"), // عليكم : ريال reversed
        )
        val bytes = buildIdentityHLiteralPdf(ops)
        val res = PdfCustomerParser.parseBytes(bytes, defaultCurrency = "ريال يمني", defaultCountryCode = "967")

        assertEquals(2, res.items.size)
        assertEquals("احمد", res.items[0].name)
        assertEquals(-18000.0, res.items[0].balance, 0.001)
        assertEquals(18000.0, res.items[0].creditBalance, 0.001)
        assertEquals("علي", res.items[1].name)
        assertEquals(20000.0, res.items[1].balance, 0.001)
    }
}
