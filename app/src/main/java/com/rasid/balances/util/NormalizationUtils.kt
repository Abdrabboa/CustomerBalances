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

    private val amountFormat: ThreadLocal<DecimalFormat> = ThreadLocal.withInitial {
        DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))
    }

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
                '\u066B', '\uFF0E' -> sb.append('.')
                '\u066C', '\uFF0C' -> sb.append(',')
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

    fun normalizeSearchText(raw: String): String {
        val cleaned = cleanDisplayName(toAsciiDigits(raw))
            .replace(arabicDiacriticsRegex, "")
        val sb = StringBuilder(cleaned.length)
        for (ch in cleaned) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ى', 'ئ' -> sb.append('ي')
                'ؤ' -> sb.append('و')
                'ة' -> sb.append('ه')
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }

    /**
     * Supports partial/gapped Arabic & Latin keyword search (e.g. "عبد من الهم" matches "عبدربه منصور الشامي"),
     * Hamza equivalence, and phone-number digit search.
     */
    fun matchesCustomerSearch(
        name: String,
        phone: String,
        normalizedPhone: String,
        query: String,
    ): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return true

        val normTarget = normalizeSearchText(name)
        val normQuery = normalizeSearchText(trimmed)
        if (normQuery.isNotEmpty()) {
            if (normTarget.contains(normQuery)) return true
            val queryTokens = normQuery.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (queryTokens.isNotEmpty()) {
                val targetWords = normTarget.split(Regex("\\s+")).filter { it.isNotEmpty() }
                val allTokensMatch = queryTokens.all { tok ->
                    targetWords.any { word ->
                        if (tok.length == 1) word.startsWith(tok) else word.contains(tok)
                    } || normTarget.contains(tok)
                }
                if (allTokensMatch) return true
            }
        }

        val qDigits = toAsciiDigits(trimmed).filter { it.isDigit() }
        if (qDigits.length >= 2) {
            val cleanTargetDigits = toAsciiDigits(phone).filter { it.isDigit() }
            if (normalizedPhone.contains(qDigits) || cleanTargetDigits.contains(qDigits)) {
                return true
            }
        }
        return false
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
        // Reject obvious non-zero fractional amounts, space-grouped omitted decimals, or date patterns
        if (Regex("^\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}$").matches(trimmed)) return false
        if (Regex("^-?\\d[\\d\\s]*[.,]\\d{1,2}$").matches(trimmed)) return false
        if (Regex("^-?[1-9]\\d{0,2}(?:[\\u00A0\\u202F\\u2007]\\d{3})*[\\u00A0\\u202F\\u2007]\\d{4,5}$").matches(trimmed)) return false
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
     * Flags suspicious mobile numbers such as truncated Yemen mobile digits
     * (e.g. "+96777345188" with 8 local digits instead of 9).
     */
    fun isLikelyIncompleteMobilePhone(
        normalizedPhone: String,
        defaultCountryCode: String = "967",
    ): Boolean {
        val digits = normalizedPhone.filter { it.isDigit() }
        if (digits.isEmpty()) return false
        val cc = defaultCountryCode.filter { it.isDigit() }
        if (cc.isNotEmpty() && digits.startsWith(cc)) {
            val local = digits.removePrefix(cc)
            if (cc == "967" && local.startsWith("7")) {
                return local.length != 9
            }
            if (local.length < 7) return true
        }
        return digits.length < 8
    }

    private val primaryNumericSpanRegex = Regex(
        "[+-]?[\\u00A0\\u202F\\u2007 ]*(?:[.,]\\d+|\\d(?:[\\d\\u00A0\\u202F\\u2007 .,]*\\d)?)",
    )
    private val spaceGroupSplitRegex = Regex("[\\u00A0\\u202F\\u2007 ]+")
    private val omittedDotUnderOneRegex = Regex("^0\\d{1,2}$")
    private val dateLikeRegex = Regex("^\\d{1,4}[-/]\\d{1,2}[-/]\\d{1,4}$")

    /**
     * Parses numbers from SmartPhone accounting CSVs (including "-153\u00A0694,25", "-0,07",
     * omitted-decimal exports such as "394\u00A025682", "-207\u00A072925", "-007", "05"),
     * trailing/parenthesis negatives ("2500-", "(1,250.50)"), and standard US/Arabic formats.
     */
    fun parseLocalizedNumber(raw: String): Double? {
        var cleaned = toAsciiDigits(raw)
            .replace('\u060C', ',')
            .replace(bidiControlRegex, "")
            .replace("−", "-")
            .replace("–", "-")
            .trim()
        if (cleaned.isEmpty() || dateLikeRegex.matches(cleaned)) return null
        if (cleaned.endsWith("-") && !cleaned.startsWith("-")) {
            cleaned = "-" + cleaned.dropLast(1).trim()
        } else if (cleaned.startsWith("(") && cleaned.endsWith(")") && cleaned.length > 2) {
            cleaned = "-" + cleaned.substring(1, cleaned.length - 1).trim()
        }

        val spaceCollapsed = cleaned.replace(invisibleAndSpaceRegex, "")
        if (scientificPhoneRegex.matches(spaceCollapsed.replace(',', '.'))) {
            val sciVal = runCatching { BigDecimal(spaceCollapsed.replace(',', '.')).toDouble() }.getOrNull()
            if (sciVal != null && sciVal.isFinite()) {
                return if (abs(sciVal) < 0.0001) 0.0 else sciVal
            }
        }

        val token = primaryNumericSpanRegex.find(cleaned)?.value?.trim() ?: return null
        val signPrefix = when {
            token.startsWith("-") -> "-"
            token.startsWith("+") -> "+"
            else -> ""
        }
        val unsignedSpaced = token.trimStart('-', '+', ' ', '\u00A0', '\u202F', '\u2007')
        if (unsignedSpaced.isEmpty()) return null

        val hadSpaceSeparator = spaceGroupSplitRegex.containsMatchIn(unsignedSpaced)
        val unsigned = unsignedSpaced.replace(spaceGroupSplitRegex, "")
        if (unsigned.isEmpty()) return null

        val hasComma = unsigned.contains(',')
        val hasDot = unsigned.contains('.')

        val normalizedUnsigned = when {
            hasComma && hasDot -> {
                val lastComma = unsigned.lastIndexOf(',')
                val lastDot = unsigned.lastIndexOf('.')
                if (lastComma > lastDot) {
                    val onlyCommas = unsigned.replace(".", "")
                    val cIdx = onlyCommas.lastIndexOf(',')
                    onlyCommas.substring(0, cIdx).replace(",", "") + "." + onlyCommas.substring(cIdx + 1)
                } else {
                    val onlyDots = unsigned.replace(",", "")
                    val dIdx = onlyDots.lastIndexOf('.')
                    onlyDots.substring(0, dIdx).replace(".", "") + "." + onlyDots.substring(dIdx + 1)
                }
            }
            hasComma -> {
                val groups = unsigned.split(',')
                if (groups.size > 2) {
                    val tailAll3 = groups.drop(1).all { it.length == 3 }
                    val midAll3AndShortTail = groups.drop(1).dropLast(1).all { it.length == 3 } &&
                        groups.last().length in 1..2
                    when {
                        midAll3AndShortTail -> groups.dropLast(1).joinToString("") + "." + groups.last()
                        tailAll3 -> groups.joinToString("")
                        else -> groups.joinToString("")
                    }
                } else {
                    val before = groups[0]
                    val after = groups[1]
                    val isThousandsComma = !hadSpaceSeparator &&
                        after.length == 3 &&
                        before.isNotEmpty() &&
                        before != "0"
                    if (isThousandsComma) before + after else "$before.$after"
                }
            }
            hasDot -> {
                val groups = unsigned.split('.')
                if (groups.size > 2) {
                    val tailAll3 = groups.drop(1).all { it.length == 3 }
                    val midAll3AndShortTail = groups.drop(1).dropLast(1).all { it.length == 3 } &&
                        groups.last().length in 1..2
                    when {
                        midAll3AndShortTail -> groups.dropLast(1).joinToString("") + "." + groups.last()
                        tailAll3 -> groups.joinToString("")
                        else -> groups.dropLast(1).joinToString("") + "." + groups.last()
                    }
                } else {
                    unsigned
                }
            }
            hadSpaceSeparator -> {
                val spaceGroups = unsignedSpaced.split(spaceGroupSplitRegex).filter { it.isNotEmpty() }
                val hasRestorableFraction = spaceGroups.size >= 2 &&
                    spaceGroups.all { g -> g.all(Char::isDigit) } &&
                    spaceGroups.first().length in 1..3 &&
                    spaceGroups.first().first() != '0' &&
                    spaceGroups.drop(1).dropLast(1).all { it.length == 3 } &&
                    spaceGroups.last().length in 4..5
                if (hasRestorableFraction) {
                    val lastGroup = spaceGroups.last()
                    spaceGroups.dropLast(1).joinToString("") +
                        lastGroup.substring(0, 3) + "." + lastGroup.substring(3)
                } else {
                    unsigned
                }
            }
            omittedDotUnderOneRegex.matches(unsigned) -> "0." + unsigned.substring(1)
            else -> unsigned
        }

        val normalized = signPrefix + normalizedUnsigned
        return normalized.toDoubleOrNull()?.let {
            if (!it.isFinite()) null else if (abs(it) < 0.0001) 0.0 else it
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
        return amountFormat.get()?.format(clean) ?: clean.toString()
    }
}
