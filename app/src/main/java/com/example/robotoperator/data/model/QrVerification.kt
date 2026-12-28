package com.example.robotoperator.data.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Body of POST /deliveries/{id}/verify-qr. [token] is the scanned QR text or the typed code. */
data class VerifyQrRequest(val token: String)

/** A scan, parsed. [deliveryId] is null when the user typed the short code instead of scanning. */
data class QrScan(val deliveryId: String?, val token: String)

object QrVerification {
    const val SCHEME = "smartmate"
    const val HOST = "verify"

    /**
     * Accepts either the robot's QR text (`smartmate://verify?d=<delivery id>&t=<token>`) or the short code
     * shown under it (dashes/spaces/case ignored). Anything else, including other URL schemes, is rejected,
     * so the app never posts arbitrary scanned text to the backend.
     */
    fun parse(raw: String?): QrScan? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty() || text.length > 300) return null
        if (text.contains("://")) {
            val schemeEnd = text.indexOf("://")
            if (!text.substring(0, schemeEnd).equals(SCHEME, ignoreCase = true)) return null
            val rest = text.substring(schemeEnd + 3)
            if (!rest.substringBefore('?').equals(HOST, ignoreCase = true)) return null
            val params = rest.substringAfter('?', "").split('&').mapNotNull {
                val i = it.indexOf('=')
                if (i <= 0) null else it.substring(0, i) to it.substring(i + 1)
            }.toMap()
            val id = params["d"]?.takeIf { it.isNotBlank() }
            val token = normalizeCode(params["t"].orEmpty())
            return if (id != null && token.length >= 8) QrScan(id, token) else null
        }
        val code = normalizeCode(text)
        return if (code.length in 8..32) QrScan(null, code) else null
    }

    fun normalizeCode(s: String): String = s.filter { it.isLetterOrDigit() }.uppercase()

    /** What to send to the backend: the full QR text when we have it, else the short code. */
    fun requestFor(scan: QrScan, deliveryId: String): VerifyQrRequest? {
        if (scan.deliveryId != null && scan.deliveryId != deliveryId) return null   // QR belongs to another delivery
        val tokenText = if (scan.deliveryId != null) "$SCHEME://$HOST?d=${scan.deliveryId}&t=${scan.token}" else scan.token
        return VerifyQrRequest(tokenText)
    }

    fun isAwaitingVerification(delivery: Delivery): Boolean = delivery.status.equals("ARRIVED", ignoreCase = true)
}

/** Receives `smartmate://verify...` links opened by the phone's camera / QR reader (see AndroidManifest). */
object QrScanInbox {
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending.asStateFlow()
    fun offer(raw: String?) { if (QrVerification.parse(raw) != null) _pending.value = raw }
    fun consume() { _pending.value = null }
}
