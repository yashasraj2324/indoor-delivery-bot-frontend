package com.example.robotoperator.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrVerificationTest {
    private val id = "3f2b8c1e-1111-2222-3333-0123456789ab"
    private val qr = "smartmate://verify?d=$id&t=ABCDEFGHIJKLMNOP"

    @Test fun parsesTheRobotQr() {
        val scan = QrVerification.parse(qr)!!
        assertEquals(id, scan.deliveryId)
        assertEquals("ABCDEFGHIJKLMNOP", scan.token)
    }

    @Test fun parsesTheTypedShortCodeWithDashesAndLowerCase() {
        val scan = QrVerification.parse(" abcd-efgh-ijkl-mnop ")!!
        assertNull(scan.deliveryId)
        assertEquals("ABCDEFGHIJKLMNOP", scan.token)
    }

    @Test fun rejectsOtherSchemesHostsAndGarbage() {
        assertNull(QrVerification.parse("https://evil.example/verify?d=$id&t=ABCDEFGHIJKLMNOP"))
        assertNull(QrVerification.parse("smartmate://other?d=$id&t=ABCDEFGHIJKLMNOP"))
        assertNull(QrVerification.parse("smartmate://verify?d=$id"))
        assertNull(QrVerification.parse("smartmate://verify?d=$id&t=SHORT"))
        assertNull(QrVerification.parse("abc"))
        assertNull(QrVerification.parse(""))
        assertNull(QrVerification.parse(null))
        assertNull(QrVerification.parse("x".repeat(400)))
    }

    @Test fun aQrForAnotherDeliveryIsNeverSent() {
        val scan = QrVerification.parse(qr)!!
        assertNull(QrVerification.requestFor(scan, "some-other-delivery"))
        assertEquals(qr, QrVerification.requestFor(scan, id)!!.token)
        val typed = QrVerification.parse("ABCD-EFGH-IJKL-MNOP")!!
        assertEquals("ABCDEFGHIJKLMNOP", QrVerification.requestFor(typed, id)!!.token)
    }

    @Test fun onlyAnArrivedDeliveryAwaitsVerification() {
        assertTrue(QrVerification.isAwaitingVerification(Delivery(id = id, status = "ARRIVED")))
        assertFalse(QrVerification.isAwaitingVerification(Delivery(id = id, status = "GO_TO_DESTINATION")))
        assertFalse(QrVerification.isAwaitingVerification(Delivery(id = id, status = "DELIVERED")))
    }

    @Test fun inboxKeepsOnlyValidLinksAndClears() {
        QrScanInbox.consume()
        QrScanInbox.offer("https://evil.example")
        assertNull(QrScanInbox.pending.value)
        QrScanInbox.offer(qr)
        assertNotNull(QrScanInbox.pending.value)
        QrScanInbox.consume()
        assertNull(QrScanInbox.pending.value)
    }
}
