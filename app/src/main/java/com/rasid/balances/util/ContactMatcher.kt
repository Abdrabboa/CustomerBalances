package com.rasid.balances.util

import android.content.Context
import android.provider.ContactsContract
import com.rasid.balances.data.local.CustomerEntity

data class DeviceContactEntry(
    val displayName: String,
    val rawPhone: String,
)

enum class ContactMatchQuality(val label: String) {
    EXACT("تطابق تام"),
    STRONG("تطابق قوي"),
    CLOSE("تطابق مقارب"),
}

data class ContactPhoneMatch(
    val customerId: Long,
    val customerName: String,
    val customerBalance: Double,
    val contactDisplayName: String,
    val formattedPhone: String,
    val normalizedPhone: String,
    val quality: ContactMatchQuality,
    val selected: Boolean,
)

/**
 * Matches customers who have no stored phone number against the user's Android contacts list
 * using Arabic normalization, honorific/parenthetical stripping, and multi-token similarity.
 */
object ContactMatcher {

    private val honorificStopWords = setOf(
        "الاخ", "اخ", "الشيخ", "استاذ", "دكتور", "مهندس",
        "محل", "محلات", "بقاله", "مؤسسه", "شركه", "وكاله", "متجر", "معرض", "مركز",
        "مكتب", "د", "م", "ا",
    )

    private val parensRegex = Regex("\\(([^)]+)\\)")

    fun loadDeviceContacts(context: Context): List<DeviceContactEntry> {
        val list = mutableListOf<DeviceContactEntry>()
        val cr = context.contentResolver
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER,
        )
        runCatching {
            cr.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val normIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER)
                while (cursor.moveToNext()) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    var num = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    if (num.isBlank() && normIdx >= 0) {
                        num = cursor.getString(normIdx).orEmpty().trim()
                    }
                    if (name.isNotBlank() && num.isNotBlank()) {
                        list.add(DeviceContactEntry(displayName = name, rawPhone = num))
                    }
                }
            }
        }
        return list
    }

    fun matchMissingCustomerPhones(
        customers: List<CustomerEntity>,
        contacts: List<DeviceContactEntry>,
        defaultCountryCode: String,
    ): List<ContactPhoneMatch> {
        val missingCustomers = customers.filter { it.normalizedPhone.isEmpty() }
        if (missingCustomers.isEmpty() || contacts.isEmpty()) return emptyList()

        val existingPhones = customers
            .mapNotNull { it.normalizedPhone.takeIf(String::isNotEmpty) }
            .toMutableSet()

        val preparedContacts = prepareContacts(contacts, defaultCountryCode)
            .filter { it.normalizedPhone !in existingPhones }
        if (preparedContacts.isEmpty()) return emptyList()

        // Token & key index reduces scan from O(N * M) to near-linear over real candidates
        val tokenIndex = HashMap<String, MutableList<PreparedContact>>(preparedContacts.size * 2)
        val keyIndex = HashMap<String, MutableList<PreparedContact>>(preparedContacts.size * 2)
        for (pc in preparedContacts) {
            for (tok in pc.profile.coreTokens) {
                tokenIndex.getOrPut(tok) { mutableListOf() }.add(pc)
            }
            if (pc.profile.fullKey.isNotEmpty()) {
                keyIndex.getOrPut(pc.profile.fullKey) { mutableListOf() }.add(pc)
            }
            if (pc.profile.mainKey.isNotEmpty()) {
                keyIndex.getOrPut(pc.profile.mainKey) { mutableListOf() }.add(pc)
            }
            for (alias in pc.profile.aliasKeys) {
                keyIndex.getOrPut(alias) { mutableListOf() }.add(pc)
            }
        }

        val candidates = mutableListOf<ScoredCandidate>()
        for (customer in missingCustomers) {
            val cProfile = buildNameProfile(customer.name)
            val shortlist = LinkedHashSet<PreparedContact>()
            keyIndex[cProfile.fullKey]?.let { shortlist.addAll(it) }
            keyIndex[cProfile.mainKey]?.let { shortlist.addAll(it) }
            for (alias in cProfile.aliasKeys) {
                keyIndex[alias]?.let { shortlist.addAll(it) }
            }
            for (tok in cProfile.coreTokens) {
                tokenIndex[tok]?.let { shortlist.addAll(it) }
            }
            var bestForCustomer: ScoredCandidate? = null

            for (contact in shortlist) {
                val scored = scorePair(customer, cProfile, contact) ?: continue
                if (bestForCustomer == null || scored.score > bestForCustomer.score) {
                    bestForCustomer = scored
                }
            }

            if (bestForCustomer != null) {
                candidates.add(bestForCustomer)
            }
        }

        // Resolve multiple customers competing for the same normalized phone by keeping highest score first
        val assignedPhones = HashSet<String>()
        val results = mutableListOf<ContactPhoneMatch>()
        for (cand in candidates.sortedByDescending { it.score }) {
            if (!assignedPhones.add(cand.contact.normalizedPhone)) continue
            results.add(
                ContactPhoneMatch(
                    customerId = cand.customer.id,
                    customerName = cand.customer.name,
                    customerBalance = cand.customer.balance,
                    contactDisplayName = cand.contact.rawDisplayName,
                    formattedPhone = "+${cand.contact.normalizedPhone}",
                    normalizedPhone = cand.contact.normalizedPhone,
                    quality = cand.quality,
                    selected = cand.quality == ContactMatchQuality.EXACT || cand.quality == ContactMatchQuality.STRONG,
                ),
            )
        }

        return results.sortedWith(
            compareBy<ContactPhoneMatch> { it.quality.ordinal }
                .thenBy { it.customerName },
        )
    }

    private data class NameProfile(
        val fullKey: String,
        val mainKey: String,
        val aliasKeys: List<String>,
        val tokens: Set<String>,
        val coreTokens: Set<String>,
    )

    private data class PreparedContact(
        val rawDisplayName: String,
        val normalizedPhone: String,
        val profile: NameProfile,
    )

    private data class ScoredCandidate(
        val customer: CustomerEntity,
        val contact: PreparedContact,
        val quality: ContactMatchQuality,
        val score: Int,
    )

    private fun prepareContacts(
        rawContacts: List<DeviceContactEntry>,
        defaultCountryCode: String,
    ): List<PreparedContact> {
        val seenPhoneName = HashSet<String>()
        val result = ArrayList<PreparedContact>(rawContacts.size)
        for (entry in rawContacts) {
            val normPhone = NormalizationUtils.normalizePhone(entry.rawPhone, defaultCountryCode)
            if (normPhone.isEmpty()) continue
            val cleanName = NormalizationUtils.cleanDisplayName(entry.displayName)
            if (cleanName.none { it.isLetter() }) continue
            val dedupKey = "$normPhone|${NormalizationUtils.normalizeName(cleanName)}"
            if (!seenPhoneName.add(dedupKey)) continue
            result.add(
                PreparedContact(
                    rawDisplayName = cleanName,
                    normalizedPhone = normPhone,
                    profile = buildNameProfile(cleanName),
                ),
            )
        }
        return result
    }

    private fun buildNameProfile(raw: String): NameProfile {
        val fullNorm = canonicalKey(raw)
        val aliases = parensRegex.findAll(raw)
            .map { canonicalKey(it.groupValues[1]) }
            .filter { it.length >= 3 }
            .toList()
        val mainOnly = canonicalKey(raw.replace(parensRegex, " "))

        val allTokens = tokenize(fullNorm)
        val core = allTokens.filter { it !in honorificStopWords && it.length >= 2 }.toSet()
        return NameProfile(
            fullKey = fullNorm,
            mainKey = mainOnly.ifEmpty { fullNorm },
            aliasKeys = aliases,
            tokens = allTokens,
            coreTokens = core.ifEmpty { allTokens },
        )
    }

    private fun canonicalKey(raw: String): String {
        return NormalizationUtils.normalizeName(raw)
            .replace("ة", "ه")
            .replace(Regex("[^\\p{L}\\p{Nd}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun tokenize(canonical: String): Set<String> {
        if (canonical.isEmpty()) return emptySet()
        return canonical.split(' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    private fun scorePair(
        customer: CustomerEntity,
        cust: NameProfile,
        contact: PreparedContact,
    ): ScoredCandidate? {
        val con = contact.profile
        if (cust.fullKey.isEmpty() || con.fullKey.isEmpty()) return null

        // 1. Exact full canonical match
        if (cust.fullKey == con.fullKey || cust.mainKey == con.mainKey && cust.mainKey == cust.fullKey && con.mainKey == con.fullKey) {
            return ScoredCandidate(customer, contact, ContactMatchQuality.EXACT, 1000)
        }

        // 2. Strong match: exact match against main body without parentheses or inside parenthetical business alias
        if (cust.mainKey.length >= 4 && (cust.mainKey == con.mainKey || cust.mainKey in con.aliasKeys || con.fullKey == cust.mainKey)) {
            return ScoredCandidate(customer, contact, ContactMatchQuality.STRONG, 900)
        }
        if (cust.aliasKeys.any { alias ->
                alias.length >= 4 && (alias == con.fullKey || alias == con.mainKey || alias in con.aliasKeys)
            }
        ) {
            return ScoredCandidate(customer, contact, ContactMatchQuality.STRONG, 880)
        }

        // 3. Token-level similarity (handles middle-name omissions e.g. "أحمد الضبري" vs "أحمد علي الضبري")
        val custCore = cust.coreTokens
        val conCore = con.coreTokens
        if (custCore.isEmpty() || conCore.isEmpty()) return null

        val common = custCore.intersect(conCore)
        if (common.isEmpty()) return null

        val minSize = minOf(custCore.size, conCore.size)
        val maxSize = maxOf(custCore.size, conCore.size)

        // All core tokens (>= 2 words) of the shorter name are contained in the longer name
        if (minSize >= 2 && common.size == minSize) {
            val sameCountBonus = if (minSize == maxSize) 860 else 820 - (maxSize - minSize) * 15
            val quality = if (sameCountBonus >= 820 && custCore.size == conCore.size) {
                ContactMatchQuality.STRONG
            } else {
                ContactMatchQuality.CLOSE
            }
            return ScoredCandidate(customer, contact, quality, sameCountBonus)
        }

        // 3+ words name matching at least 2 distinct core tokens (>65% of shorter name)
        if (common.size >= 2 && common.size * 3 >= minSize * 2) {
            val score = 600 + common.size * 30 - (maxSize - common.size) * 10
            return ScoredCandidate(customer, contact, ContactMatchQuality.CLOSE, score)
        }

        return null
    }
}
