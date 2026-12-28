package com.example.robotoperator.data.model

/** What the in-app scanner does with each decoded barcode. Pure logic so it can be unit tested. */
sealed interface ScanOutcome {
    /** A delivery code for this delivery: close the scanner and verify [raw]. */
    data class Accept(val raw: String) : ScanOutcome
    /** Not ours (another QR, another delivery): keep scanning and show [hint]. */
    data class Ignore(val hint: String) : ScanOutcome
}

object QrScanner {
    const val NOT_A_DELIVERY_CODE = "That is not a delivery verification QR code."
    const val OTHER_DELIVERY = "This QR belongs to a different delivery."

    /** Decide on one decoded value. A QR for another delivery or any foreign text is never accepted. */
    fun evaluate(raw: String?, deliveryId: String): ScanOutcome {
        val scan = QrVerification.parse(raw) ?: return ScanOutcome.Ignore(NOT_A_DELIVERY_CODE)
        if (QrVerification.requestFor(scan, deliveryId) == null) return ScanOutcome.Ignore(OTHER_DELIVERY)
        return ScanOutcome.Accept(raw!!.trim())
    }

    /** Camera is only offered while a delivery waits for verification; a denied permission falls back to typing. */
    fun canOpenScanner(delivery: Delivery, permissionDenied: Boolean): Boolean =
        QrVerification.isAwaitingVerification(delivery) && !permissionDenied

    /** Avoid re-reporting the same unreadable code on every camera frame. */
    fun shouldReportHint(previous: String?, hint: String): Boolean = previous != hint
}
