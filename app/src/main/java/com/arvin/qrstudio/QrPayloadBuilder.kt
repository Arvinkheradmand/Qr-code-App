package com.arvin.qrstudio

import java.net.URLEncoder

data class QrTextPlan(val pages: List<String>, val errorCorrection: String)

/** Encodes structured QR payloads using the common interoperable text formats. */
object QrPayloadBuilder {
    private fun escapeWifi(value: String): String = value
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace(":", "\\:")
        .replace("\\\"", "\\\\\"")

    private fun encodeQuery(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20").replace("%7E", "~").replace("*", "%2A")

    private fun escapeVCard(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\r", "")
        .replace("\n", "\\n")
        .replace(";", "\\;")
        .replace(",", "\\,")

    fun planText(text: String, requestedLevel: String = "M", withLogo: Boolean = false): QrTextPlan {
        val bytes = text.toByteArray(Charsets.UTF_8)
        require(bytes.size <= 500_000) { "Text exceeds the 500,000-byte safety limit." }
        val capacities = mapOf("L" to 2953, "M" to 2331, "Q" to 1663, "H" to 1273)
        val requested = if (requestedLevel in capacities) requestedLevel else "M"
        val level = if (withLogo) "H" else if (bytes.size <= capacities.getValue(requested)) requested else "L"
        val capacity = capacities.getValue(level)
        if (bytes.size <= capacity) return QrTextPlan(listOf(text), level)
        val chunks = Utf8QrChunker.split(text, capacity - 24)
        require(chunks.size <= 500) { "Text would require more than 500 QR pages." }
        val total = chunks.size
        return QrTextPlan(chunks.mapIndexed { index, chunk -> "[${index + 1}/$total]\n$chunk" }, level)
    }

    fun build(kind: String, a: String, b: String, c: String, d: String = "", e: String = ""): String {
        val first = a.trim()
        return when (kind) {
            "Text" -> a
            "URL" -> if (first.isBlank()) "" else if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(first)) first else "https://$first"
            "Wi-Fi" -> {
                if (first.isBlank()) return ""
                val security = c.ifBlank { "WPA" }
                if (security !in setOf("WPA", "WEP", "nopass")) return ""
                if (security != "nopass" && b.isBlank()) return ""
                val password = if (security == "nopass") "" else "P:${escapeWifi(b)};"
                "WIFI:T:$security;S:${escapeWifi(first)};$password;"
            }
            "Email" -> if (first.isBlank()) "" else "mailto:$first" + buildList {
                if (b.isNotBlank()) add("subject=${encodeQuery(b)}")
                if (c.isNotBlank()) add("body=${encodeQuery(c)}")
            }.takeIf { it.isNotEmpty() }?.joinToString("&", prefix = "?").orEmpty()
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
