package com.rasid.balances

import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.ui.viewmodel.CustomersStats
import com.rasid.balances.util.ContactMatchQuality
import com.rasid.balances.util.ContactMatcher
import com.rasid.balances.util.DeviceContactEntry
import com.rasid.balances.util.ParsedCsvCustomer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactMatcherAndDiffTest {

    @Test
    fun matchMissingCustomerPhonesMatchesArabicVariantsAliasesAndAvoidsDuplicates() {
        val customers = listOf(
            CustomerEntity(
                id = 1L,
                name = "أحمد علي الصلاحي",
                normalizedName = "احمد علي الصلاحي",
                phone = "",
                normalizedPhone = "",
                balance = 45000.0,
            ),
            CustomerEntity(
                id = 2L,
                name = "ابراهيم احمد (بقالة الأمل)",
                normalizedName = "ابراهيم احمد (بقاله البركه)",
                phone = "",
                normalizedPhone = "",
                balance = 31300.0,
            ),
            CustomerEntity(
                id = 3L,
                name = "أمين الضبري",
                normalizedName = "امين الضبري",
                phone = "",
                normalizedPhone = "",
                balance = 12000.0,
            ),
            CustomerEntity(
                id = 4L,
                name = "عميل لديه رقم مسبقاً",
                normalizedName = "عميل لديه رقم مسبقا",
                phone = "+967770000111",
                normalizedPhone = "967770000111",
                balance = 5000.0,
            ),
            CustomerEntity(
                id = 5L,
                name = "خالد بدون تطابق",
                normalizedName = "خالد بدون تطابق",
                phone = "",
                normalizedPhone = "",
                balance = 8000.0,
            ),
            CustomerEntity(
                id = 6L,
                name = "سعيد مكرر رقم بالهاتف",
                normalizedName = "سعيد مكرر رقم بالهاتف",
                phone = "",
                normalizedPhone = "",
                balance = 1000.0,
            ),
        )

        val contacts = listOf(
            DeviceContactEntry("الأخ احمد علي الصلاحي", "0771234567"),
            DeviceContactEntry("بقالة الأمل", "+967 773 999 888"),
            DeviceContactEntry("امين مساعد الضبري", "733445566"),
            DeviceContactEntry("احمد الصلاحي مكرر", "967770000111"), // Already used by customer #4
            DeviceContactEntry("الاخ سعيد مكرر رقم بالهاتف", "967770000111"), // Also collides with #4's phone
        )

        val matches = ContactMatcher.matchMissingCustomerPhones(
            customers = customers,
            contacts = contacts,
            defaultCountryCode = "967",
        )

        // Should match customers 1, 2, 3; skip 4 (already has phone), 5 (no match), 6 (phone already in DB)
        assertEquals(3, matches.size)

        val match1 = matches.first { it.customerId == 1L }
        assertEquals("967771234567", match1.normalizedPhone)
        assertEquals("+967771234567", match1.formattedPhone)
        assertTrue(match1.quality == ContactMatchQuality.EXACT || match1.quality == ContactMatchQuality.STRONG)
        assertTrue(match1.selected)

        val match2 = matches.first { it.customerId == 2L }
        assertEquals("967773999888", match2.normalizedPhone)
        assertEquals(ContactMatchQuality.STRONG, match2.quality)
        assertTrue(match2.selected)

        val match3 = matches.first { it.customerId == 3L }
        assertEquals("967733445566", match3.normalizedPhone)
        assertEquals(ContactMatchQuality.CLOSE, match3.quality)
        assertFalse(match3.selected) // CLOSE matches require user confirmation by default
    }

    @Test
    fun matchMissingCustomerPhonesPreventsTwoCustomersClaimingSamePhone() {
        val customers = listOf(
            CustomerEntity(id = 10L, name = "بقالة النور", normalizedName = "بقاله النور", balance = 1000.0),
            CustomerEntity(id = 11L, name = "بقالة النور التجارية", normalizedName = "بقاله النور التجاريه", balance = 2000.0),
        )
        val contacts = listOf(
            DeviceContactEntry("بقالة النور", "771112233"),
        )

        val matches = ContactMatcher.matchMissingCustomerPhones(customers, contacts, "967")
        assertEquals(1, matches.size)
        assertEquals(10L, matches.first().customerId)
    }

    @Test
    fun parsedCsvCustomerComputesBalanceDeltaAndChangedFlags() {
        val increased = ParsedCsvCustomer(
            rowNumber = 1,
            name = "أحمد",
            normalizedName = "احمد",
            phone = "",
            normalizedPhone = "",
            arrearsAmount = 0.0,
            currentDebtAmount = 0.0,
            balance = 25000.0,
            currency = "ريال يمني",
            previousBalance = 20000.0,
        )
        assertTrue(increased.hasBalanceChanged)
        assertEquals(5000.0, increased.balanceDelta!!, 0.001)

        val decreased = increased.copy(balance = 12000.0, previousBalance = 20000.0)
        assertTrue(decreased.hasBalanceChanged)
        assertEquals(-8000.0, decreased.balanceDelta!!, 0.001)

        val unchanged = increased.copy(balance = 20000.0, previousBalance = 20000.0)
        assertFalse(unchanged.hasBalanceChanged)
        assertEquals(0.0, unchanged.balanceDelta!!, 0.001)

        val brandNew = increased.copy(previousBalance = null)
        assertFalse(brandNew.hasBalanceChanged)
        assertNull(brandNew.balanceDelta)
    }

    @Test
    fun customersStatsComputedMetricsAreAccurate() {
        val stats = CustomersStats(
            totalCount = 10,
            totalReceivable = 150000.0,
            totalPayable = 30000.0,
            oweCount = 6,
            owedToCount = 2,
            settledCount = 2,
            missingPhoneCount = 3,
            overdueCount = 2,
            overdueTotalAmount = 95000.0,
            arrearsTotalAmount = 40000.0,
        )
        assertEquals(120000.0, stats.netBalance, 0.001)
        assertEquals(7, stats.withPhoneCount)
        assertEquals(70, stats.phoneCoveragePercent)
    }
}
