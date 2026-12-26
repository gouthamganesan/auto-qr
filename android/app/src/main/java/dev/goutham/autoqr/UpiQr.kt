package dev.goutham.autoqr

import java.net.URLDecoder

/**
 * A UPI payment QR. [payload] is the exact text from the driver's own code and is never rebuilt from the
 * parsed fields: merchant codes can be signed, and changing even the order of the fields would break them.
 */
data class UpiQr(val payload: String, val name: String, val id: String, val fixedAmount: String?) {
    companion object {
        private const val PREFIX = "upi://pay?"

        fun parse(payload: String): UpiQr? {
            if (!payload.startsWith(PREFIX, ignoreCase = true) || '\uFFFD' in payload) return null
            val fields = payload.substring(PREFIX.length).split('&').mapNotNull { part ->
                val eq = part.indexOf('=')
                if (eq <= 0) null else part.substring(0, eq).lowercase() to decode(part.substring(eq + 1))
            }
            // Two different receivers in one code is a trick, not a mistake.
            val ids = fields.filter { it.first == "pa" }.map { it.second }.distinct()
            val id = ids.singleOrNull()?.takeIf { it.isNotBlank() } ?: return null
            fun field(key: String) = fields.firstOrNull { it.first == key }?.second?.takeIf { it.isNotBlank() }
            val amount = field("am")?.takeIf { (it.toBigDecimalOrNull()?.signum() ?: 1) != 0 }
            return UpiQr(payload, field("pn").orEmpty(), id, amount)
        }

        /** For display only. Drops control and text-direction characters that could disguise a name or ID. */
        private fun decode(raw: String): String {
            val text = try { URLDecoder.decode(raw, "UTF-8") } catch (_: IllegalArgumentException) { raw }
            return text.filterNot { it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() }.trim()
        }
    }
}
