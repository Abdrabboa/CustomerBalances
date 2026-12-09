package com.rasid.balances.util

import com.rasid.balances.data.local.CustomerEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class CsvExporterTest {

    @Test
    fun buildCsvContent_writesPlainDecimalsWithoutScientificNotationAndRoundTripsCleanly() {
        val customers = listOf(
            CustomerEntity(
                id = 1L,
                name = "حساب الزيادة والعجز",
                normalizedName = "حساب الزياده والعجز",
                phone = "",
                normalizedPhone = "",
                arrearsAmount = 266606.82,
                currentDebtAmount = 127650.0,
                balance = 394256.82,
                debitBalance = 394256.82,
                creditBalance = 0.0,
                currency = "ريال يمني",
            ),
            CustomerEntity(
                id = 2L,
                name = "مؤسسة الأمل",
                normalizedName = "مؤسسه الامل",
                phone = "+967773451882",
                normalizedPhone = "967773451882",
                arrearsAmount = 0.0,
                currentDebtAmount = 0.0,
                balance = 1699762.25,
                debitBalance = 1699762.25,
                creditBalance = 0.0,
                currency = "ريال يمني",
            ),
        )

        val csvText = CsvExporter.buildCsvContent(customers)
        assertFalse(csvText.contains("E6"))
        assertFalse(csvText.contains("E5"))
        assertTrue(csvText.contains("394256.82"))
        assertTrue(csvText.contains("1699762.25"))

        val parsedBack = CsvParser.parseBytes(
            bytes = csvText.toByteArray(StandardCharsets.UTF_8),
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )
        assertEquals(2, parsedBack.items.size)
        assertEquals(394256.82, parsedBack.items[0].balance, 0.0001)
        assertEquals(1699762.25, parsedBack.items[1].balance, 0.0001)
    }
}
