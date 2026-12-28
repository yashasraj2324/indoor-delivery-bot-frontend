package com.example.robotoperator.data.prefs

import com.example.BuildConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

enum class BackendEnvironment(val label: String) {
    DEVELOPMENT("Development"),
    STAGING("Staging"),
    PRODUCTION("Production")
}

private val developmentCleartextHosts = setOf("localhost", "127.0.0.1", "10.0.2.2")

private fun isPrivateLanHost(host: String): Boolean {
    val parts = host.split('.')
    if (parts.size != 4) return false
    val octets = parts.map { it.toIntOrNull() ?: return false }
    if (octets.any { it !in 0..255 }) return false
    return octets[0] == 10 ||
        (octets[0] == 192 && octets[1] == 168) ||
        (octets[0] == 172 && octets[1] in 16..31)
}

/**
 * Normalizes a backend URL and permits cleartext only for development targets.
 */
internal fun validateBackendEndpoint(
    raw: String,
    environment: BackendEnvironment,
    allowDebugLan: Boolean = BuildConfig.DEBUG
): String {
    val input = raw.trim()
    require(input.isNotBlank()) { "Enter a backend URL." }

    val withScheme = if (input.contains("://")) input else "https://$input"
    val url = withScheme.toHttpUrlOrNull()
        ?: throw IllegalArgumentException("Enter a valid backend URL.")
    require(url.username.isEmpty() && url.password.isEmpty()) {
        "Backend URLs must not contain credentials."
    }
    require(url.query == null && url.fragment == null) {
        "Backend URLs must not contain a query string or fragment."
    }

    if (url.scheme == "http") {
        val allowedDevHost = url.host in developmentCleartextHosts ||
            (allowDebugLan && isPrivateLanHost(url.host))
        require(environment == BackendEnvironment.DEVELOPMENT && allowedDevHost) {
            "HTTP is allowed only for Development loopback/emulator hosts (private LAN in debug builds)."
        }
    } else {
        require(url.scheme == "https") { "Backend endpoints must use HTTPS." }
    }

    return url.toString().removeSuffix("/")
}

/** A build-provided endpoint is a suggestion only; selecting an environment remains explicit. */
internal fun selectedBackendEndpoint(
    selectedEnvironment: BackendEnvironment?,
    configuredEndpoints: Map<BackendEnvironment, String?>
): String? = selectedEnvironment?.let(configuredEndpoints::get)?.takeIf { it.isNotBlank() }
