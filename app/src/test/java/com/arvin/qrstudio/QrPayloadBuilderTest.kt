package com.arvin.qrstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrPayloadBuilderTest {
    @Test fun wifiSupportsWpaWepAndOpenNetworks() {
        assertEquals("WIFI:T:WPA;S:Home;P:secret;;", QrPayloadBuilder.build("Wi-Fi", "Home", "secret", "WPA"))
        assertEquals("WIFI:T:WEP;S:Guest;P:key;;", QrPayloadBuilder.build("Wi-Fi", "Guest", "key", "WEP"))
        assertEquals("WIFI:T:nopass;S:Public;;", QrPayloadBuilder.build("Wi-Fi", "Public", "", "nopass"))
    }

    @Test fun wifiEscapesReservedCharacters() {
        assertEquals("WIFI:T:WPA;S:Lab\\;5G;P:p\\;a\\,s\\:s\\\\word;;", QrPayloadBuilder.build("Wi-Fi", "Lab;5G", "p;a,s:s\\word", "WPA"))
    }

    @Test fun geoCoordinatesAreRangeChecked() {
        assertEquals("geo:35.7,51.4", QrPayloadBuilder.build("Location", "35.7", "51.4", ""))
        assertTrue(QrPayloadBuilder.build("Location", "91", "51.4", "").isEmpty())
        assertTrue(QrPayloadBuilder.build("Location", "35.7", "181", "").isEmpty())
    }

    @Test fun emailOmitsEmptyOptionalParameters() {
        assertEquals("mailto:a@example.com?body=hello", QrPayloadBuilder.build("Email", "a@example.com", "", "hello"))
        assertEquals("mailto:a@example.com?subject=Hi", QrPayloadBuilder.build("Email", "a@example.com", "Hi", ""))
    }

    @Test fun urlPreservesExplicitSchemesAndPhoneRemovesFormatting() {
        assertEquals("mailto:user@example.com", QrPayloadBuilder.build("URL", "mailto:user@example.com", "", ""))
        assertEquals("tel:+15551234", QrPayloadBuilder.build("Phone", "+1 (555) 123-4", "", ""))
    }

    @Test fun textPlannerUsesDesktopCorrectionAndPageLimits() {
        val short = QrPayloadBuilder.planText("hello", "M", false)
        assertEquals(listOf("hello"), short.pages)
        assertEquals("M", short.errorCorrection)
        val withLogo = QrPayloadBuilder.planText("hello", "M", true)
        assertEquals("H", withLogo.errorCorrection)
    }

    @Test fun emailOmitsEmptyOptionalParameters() {
        assertEquals("mailto:a@example.com?body=hello", QrPayloadBuilder.build("Email", "a@example.com", "", "hello"))
        assertEquals("mailto:a@example.com?subject=Hi", QrPayloadBuilder.build("Email", "a@example.com", "Hi", ""))
    }

    @Test fun urlPreservesExplicitSchemesAndPhoneRemovesFormatting() {
        assertEquals("mailto:user@example.com", QrPayloadBuilder.build("URL", "mailto:user@example.com", "", ""))
        assertEquals("tel:+15551234", QrPayloadBuilder.build("Phone", "+1 (555) 123-4", "", ""))
    }

    @Test fun textPlannerUsesDesktopCorrectionAndPageLimits() {
        val short = QrPayloadBuilder.planText("hello", "M", false)
        assertEquals(listOf("hello"), short.pages)
        assertEquals("M", short.errorCorrection)
        val withLogo = QrPayloadBuilder.planText("hello", "M", true)
        assertEquals("H", withLogo.errorCorrection)
    }

    @Test fun vcardIncludesOrganizationAndWebsite() {
        val value = QrPayloadBuilder.build("Contact", "A User", "123", "a@example.com", "Example Org", "https://example.com")
        assertTrue(value.contains("ORG:Example Org"))
        assertTrue(value.contains("URL:https://example.com"))
    }

    @Test fun vcardEscapesContactFieldsAndOmitsEmptyOptionalLines() {
        val value = QrPayloadBuilder.build("Contact", "A;B", "", "a@example.com")
        assertTrue(value.contains("FN:A\\;B"))
        assertTrue(!value.contains("TEL:"))
        assertTrue(value.endsWith("END:VCARD"))
    }
}
