package com.example.robotoperator.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Plain HTTP is a security decision, so it is pinned by a test: only the loopback hosts and the rover's own
 * access point (192.168.4.1) may use cleartext, and nothing else.
 */
class NetworkSecurityConfigTest {

    private val config: Element by lazy {
        val candidates = listOf(
            File("src/main/res/xml/network_security_config.xml"),
            File("app/src/main/res/xml/network_security_config.xml")
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("network_security_config.xml not found from ${File(".").absolutePath}")
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
    }

    private fun children(parent: Element, tag: String) =
        (0 until parent.childNodes.length).map { parent.childNodes.item(it) }.filterIsInstance<Element>().filter { it.tagName == tag }

    @Test
    fun cleartextIsOffByDefault() {
        val base = children(config, "base-config").single()
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))
    }

    @Test
    fun onlyLoopbackAndTheRoversOwnAddressMayUseCleartext() {
        val allowed = children(config, "domain-config")
            .filter { it.getAttribute("cleartextTrafficPermitted") == "true" }
            .flatMap { children(it, "domain") }
        assertEquals(
            setOf("localhost", "127.0.0.1", "10.0.2.2", "192.168.4.1"),
            allowed.map { it.textContent.trim() }.toSet()
        )
        // exact hosts only: no wildcard-style subdomain matching and no whole private ranges
        allowed.forEach { assertFalse(it.textContent, it.getAttribute("includeSubdomains") == "true") }
    }

    @Test
    fun userInstalledCertificatesAreTrustedInDebugBuildsOnly() {
        val base = children(config, "base-config").single()
        val baseSources = children(children(base, "trust-anchors").single(), "certificates").map { it.getAttribute("src") }
        assertEquals(listOf("system"), baseSources)
        val debug = children(config, "debug-overrides").single()
        val debugSources = children(children(debug, "trust-anchors").single(), "certificates").map { it.getAttribute("src") }
        assertTrue(debugSources.contains("user"))
    }
}
