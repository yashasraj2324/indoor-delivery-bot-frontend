package com.example.robotoperator.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrScannerTest {
    private val qr = "smartmate://verify?d=del-1&t=ABCD2345EFGH6789"

    @Test fun acceptsTheQrOfThisDeliveryAndKeepsTheRawText() {
        assertEquals(ScanOutcome.Accept(qr), QrScanner.evaluate("  $qr ", "del-1"))
    }

    @Test fun acceptsTheTypedShortCodeToo() {
        assertTrue(QrScanner.evaluate("abcd-2345-efgh-6789", "del-1") is ScanOutcome.Accept)
    }

    @Test fun keepsScanningOnAQrForAnotherDelivery() {
        assertEquals(ScanOutcome.Ignore(QrScanner.OTHER_DELIVERY), QrScanner.evaluate(qr, "del-2"))
    }

    @Test fun ignoresForeignQrCodesAndEmptyReads() {
        for (raw in listOf("https://evil.example/?d=del-1&t=ABCD2345EFGH6789", "WIFI:S:x;;", "", null, "hi")) {
            assertEquals(ScanOutcome.Ignore(QrScanner.NOT_A_DELIVERY_CODE), QrScanner.evaluate(raw, "del-1"))
        }
    }

    @Test fun cameraOnlyOpensForAnArrivedDeliveryWithPermission() {
        val arrived = delivery("ARRIVED")
        assertTrue(QrScanner.canOpenScanner(arrived, permissionDenied = false))
        assertFalse(QrScanner.canOpenScanner(arrived, permissionDenied = true))
        assertFalse(QrScanner.canOpenScanner(delivery("GO_TO_DESTINATION"), permissionDenied = false))
    }

    @Test fun theSameHintIsNotReportedOnEveryFrame() {
        assertTrue(QrScanner.shouldReportHint(null, "x"))
        assertFalse(QrScanner.shouldReportHint("x", "x"))
    }

    private fun delivery(status: String) = Delivery(id = "del-1", status = status)
}
