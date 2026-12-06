package com.rasid.balances.util

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class BalanceDirection {
    DEBIT_ON_CUSTOMER, // عليه
    CREDIT_TO_CUSTOMER, // له
    SETTLED, // مسدّد
}

/**
 * Normalization, number parsing, and currency/phone formatting helpers.
 */
object NormalizationUtils {

    private val invisibleAndSpaceRegex = Regex("[\\u00A0\\u202F\\u2007\\s]+")
    private val bidiControlRegex = Regex("[\\u200E\\u200F\\u200B-\\u200D\\uFEFF\\u202A-\\u202E]")
    private val arabicDiacriticsRegex = Regex("[\\u064B-\\u065F\\u0670\\u0640]")

    private val amountFormat = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))

    /**
     * Converts Arabic-Indic and Eastern Arabic-Indic digits to standard ASCII digits.
     */
    fun toAsciiDigits(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - 0x0660)).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - 0x06F0)).toChar())
                '\u066B' -> sb.append('.')
                '\u066C' -> sb.append(',')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private val scientificPhoneRegex = Regex("^[+-]?\\d+(?:\\.\\d+)?[eE][+-]?\\d+$")
    private val trailingDecimalZerosRegex = Regex("[.,]0+$")
    private val multiPhoneSplitRegex = Regex("[/|\\\\\\n؛،,;]+")

    fun cleanDisplayName(raw: String): String {
        val preNormalized = raw.replace("\uFDFC", "ريال")
        val normalized = Normalizer.normalize(preNormalized, Normalizer.Form.NFKC)
        return normalized
            .replace(bidiControlRegex, "")
            .replace("\u0640", "")
            .replace(invisibleAndSpaceRegex, " ")
            .trim()
    }

    /**
     * Produces a canonical Arabic/Latin comparison key so duplicate customer names
     * cannot be imported or entered twice due to spacing, Alef forms, or diacritics.
     */
    fun normalizeName(raw: String): String {
        val cleaned = cleanDisplayName(toAsciiDigits(raw))
            .replace(arabicDiacriticsRegex, "")
        val sb = StringBuilder(cleaned.length)
        for (ch in cleaned) {
            when (ch) {
                'أ', 'إ', 'آ' -> sb.append('ا')
                'ى' -> sb.append('ي')
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }

    /**
     * Produces canonical international digits without leading '+' (e.g. "967770123456")
     * for both duplicate detection and WhatsApp URL targeting. Returns "" if empty/invalid.
     */
    fun normalizePhone(raw: String, defaultCountryCode: String = "967"): String {
        val ascii = toAsciiDigits(raw)
            .replace(bidiControlRegex, "")
            .replace("tel:", "", ignoreCase = true)
            .replace("whatsapp:", "", ignoreCase = true)
            .trim()
        if (ascii.isEmpty()) return ""

        // If cell contains multiple numbers (e.g. "770123456 / 733111222"), pick first valid number
        val candidates = if (multiPhoneSplitRegex.containsMatchIn(ascii)) {
            ascii.split(multiPhoneSplitRegex).map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            listOf(ascii)
        }

        for (candidate in candidates) {
            val resolved = normalizeSinglePhoneCandidate(candidate, defaultCountryCode)
            if (resolved.isNotEmpty()) return resolved
        }
        return ""
    }

    private fun normalizeSinglePhoneCandidate(candidate: String, defaultCountryCode: String): String {
        var working = candidate.replace(invisibleAndSpaceRegex, "")
        if (scientificPhoneRegex.matches(working)) {
            working = runCatching { BigDecimal(working).toPlainString() }.getOrDefault(working)
        }
        working = working.replace(trailingDecimalZerosRegex, "")

        val digitsOnly = buildString {
            for (ch in working) {
                if (ch.isDigit()) append(ch)
            }
        }
        if (digitsOnly.length < 6 || digitsOnly.length > 15) return ""

        var digits = digitsOnly
        if (digits.startsWith("00")) {
            digits = digits.drop(2)
        }
        if (digits.length < 6 || digits.length > 15) return ""

        val cc = defaultCountryCode.filter { it.isDigit() }
        if (cc.isNotEmpty()) {
            if (digits.startsWith("0") && digits.length in 9..11) {
                digits = cc + digits.drop(1)
            } else if (digits.length == 9 && !digits.startsWith(cc) && (cc != "967" || digits.startsWith("7"))) {
                digits = cc + digits
            } else if (digits.length == 8 && !digits.startsWith(cc)) {
                digits = cc + digits
            }
        }
        return digits
    }

    fun looksLikePhoneNumber(raw: String): Boolean {
        var trimmed = toAsciiDigits(raw).replace(bidiControlRegex, "").trim()
        if (trimmed.isEmpty()) return false
        trimmed = trimmed.replace(trailingDecimalZerosRegex, "")
        // Reject obvious non-zero fractional amounts or date patterns like 14-10-2026
        if (Regex("^\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}$").matches(trimmed)) return false
        if (Regex("^-?\\d[\\d\\s]*[.,]\\d{1,2}$").matches(trimmed)) return false
        val hasLetters = trimmed.any { it.isLetter() && it !in listOf('e', 'E') }
        if (hasLetters && !trimmed.contains("tel", ignoreCase = true) && !trimmed.contains("wa", ignoreCase = true)) {
            return false
        }
        val compact = trimmed.replace(Regex("[\\s\\-()+.]"), "")
        val digitCount = compact.count { it.isDigit() }
        if (digitCount !in 7..15) return false
        if (trimmed.startsWith("+") || trimmed.startsWith("00") || trimmed.startsWith("07") || trimmed.startsWith("05")) {
            return true
        }
        if (digitCount == 9 && (compact.startsWith("7") || compact.startsWith("5"))) return true
        if (digitCount == 8 && (compact.startsWith("7") || compact.startsWith("0"))) return true
        if (digitCount >= 10 && compact.all { it.isDigit() }) return true
        return false
    }

    fun formatPhoneForDisplay(rawPhone: String, defaultCountryCode: String = "967"): String {
        val trimmed = toAsciiDigits(rawPhone).replace(bidiControlRegex, "").trim()
        if (trimmed.isEmpty()) return ""
        val normalized = normalizePhone(trimmed, defaultCountryCode)
        return if (normalized.isNotEmpty()) "+$normalized" else trimmed
    }

    /**
     * Parses numbers from both SmartPhone accounting CSVs ("-153\u00A0694,25", "-0,07", "20\u00A0300", "2500-")
     * and standard international/Arabic CSVs ("23750.0", "1,250.50").
     */
    fun parseLocalizedNumber(raw: String): Double? {
        var cleaned = toAsciiDigits(raw)
            .replace(bidiControlRegex, "")
            .replace("−", "-")
            .replace("–", "-")
            .trim()
        if (cleaned.isEmpty()) return null
        if (cleaned.endsWith("-") && !cleaned.startsWith("-")) {
            cleaned = "-" + cleaned.dropLast(1).trim()
        } else if (cleaned.startsWith("(") && cleaned.endsWith(")") && cleaned.length > 2) {
            cleaned = "-" + cleaned.substring(1, cleaned.length - 1).trim()
        }

        val hadSpaceSeparator = invisibleAndSpaceRegex.containsMatchIn(cleaned)
        var compact = cleaned.replace(invisibleAndSpaceRegex, "")
        // Keep only valid numeric characters (-, +, ., , and digits)
        compact = buildString {
            for (ch in compact) {
                if (ch.isDigit() || ch == '-' || ch == '+' || ch == '.' || ch == ',') append(ch)
            }
        }
        if (compact.isEmpty() || compact == "-" || compact == "+") return null

        val hasComma = compact.contains(',')
        val hasDot = compact.contains('.')

        val normalized = when {
            hasComma && hasDot -> {
                val lastComma = compact.lastIndexOf(',')
                val lastDot = compact.lastIndexOf('.')
                if (lastComma > lastDot) {
                    compact.replace(".", "").replace(',', '.')
                } else {
                    compact.replace(",", "")
                }
            }
            hasComma -> {
                val commaCount = compact.count { it == ',' }
                if (commaCount > 1) {
                    compact.replace(",", "")
                } else {
                    val afterComma = compact.substringAfter(',')
                    val beforeComma = compact.substringBefore(',').trimStart('-', '+')
                    // SmartPhone exports use space for thousands and comma for decimals;
                    // standard English CSV without spaces might use comma for thousands when 3 digits follow.
                    val isThousandsComma = !hadSpaceSeparator &&
                        afterComma.length == 3 &&
                        beforeComma.isNotEmpty() &&
                        beforeComma != "0"
                    if (isThousandsComma) {
                        compact.replace(",", "")
                    } else {
                        compact.replace(',', '.')
                    }
                }
            }
            else -> compact
        }

        return normalized.toDoubleOrNull()?.let {
            if (abs(it) < 0.0001) 0.0 else it
        }
    }

    fun directionOf(balance: Double): BalanceDirection {
        return when {
            balance > 0.004 -> BalanceDirection.DEBIT_ON_CUSTOMER
            balance < -0.004 -> BalanceDirection.CREDIT_TO_CUSTOMER
            else -> BalanceDirection.SETTLED
        }
    }

    fun directionLabel(balance: Double): String {
        return when (directionOf(balance)) {
            BalanceDirection.DEBIT_ON_CUSTOMER -> "عليه"
            BalanceDirection.CREDIT_TO_CUSTOMER -> "له"
            BalanceDirection.SETTLED -> "مسدّد"
        }
    }

    fun formatAbsAmount(amount: Double): String {
        val absVal = abs(amount)
        val clean = if (absVal < 0.005) 0.0 else (absVal * 100.0).roundToLong() / 100.0
        return amountFormat.format(clean)
    }
}
