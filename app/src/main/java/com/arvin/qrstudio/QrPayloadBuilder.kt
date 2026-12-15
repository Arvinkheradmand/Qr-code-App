package com.arvin.qrstudio

import android.net.Uri

/** Encodes structured QR payloads using the common interoperable text formats. */
object QrPayloadBuilder {
    private fun escapeWifi(value: String): String = value
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace(":", "\\:")

    private fun escapeVCard(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\r", "")
        .replace("\n", "\\n")
        .replace(";", "\\;")
        .replace(",", "\\,")

    fun build(kind: String, a: String, b: String, c: String, d: String = "", e: String = ""): String {
        val first = a.trim()
        return when (kind) {
            "Text" -> a
            "URL" -> if (first.isBlank()) "" else if (first.startsWith("http://", true) || first.startsWith("https://", true)) first else "https://$first"
            "Wi-Fi" -> {
                if (first.isBlank()) return ""
                val security = c.ifBlank { "WPA" }
                if (security !in setOf("WPA", "WEP", "nopass")) return ""
                if (security != "nopass" && b.isBlank()) return ""
                val password = if (security == "nopass") "" else "P:${escapeWifi(b)};"
                "WIFI:T:$security;S:${escapeWifi(first)};$password;"
            }
            "Email" -> if (first.isBlank()) "" else "mailto:$first" +
                if (b.isNotBlank() || c.isNotBlank()) "?subject=${Uri.encode(b)}&body=${Uri.encode(c)}" else ""
            "Phone" -> {
                val phone = first.filter { it.isDigit() || it in "+*#" }
                if (phone.isBlank()) "" else "tel:$phone"
            }
            "SMS" -> {
                val phone = first.filter { it.isDigit() || it in "+*#" }
                if (phone.isBlank()) "" else "SMSTO:$phone:$b"
            }
            "Contact" -> if (first.isBlank()) "" else buildString {
                append("BEGIN:VCARD\r\nVERSION:3.0\r\n")
                append("FN:${escapeVCard(first)}\r\n")
                if (b.isNotBlank()) append("TEL:${escapeVCard(b)}\r\n")
                if (c.isNotBlank()) append("EMAIL:${escapeVCard(c)}\r\n")
                if (d.isNotBlank()) append("ORG:${escapeVCard(d)}\r\n")
                if (e.isNotBlank()) append("URL:${escapeVCard(e)}\r\n")
                append("END:VCARD")
            }
            "Location" -> {
                val latitude = first.toDoubleOrNull() ?: return ""
                val longitude = b.trim().toDoubleOrNull() ?: return ""
                if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return ""
                "geo:$latitude,$longitude"
            }
            else -> first
        }
    }
}
