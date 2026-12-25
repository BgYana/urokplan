package urokplan.client

import java.util.prefs.Preferences
import java.security.MessageDigest

class PlatformSettings : Settings {
    private val preferences = Preferences.userRoot().node("urokplan/client")
    override val defaultServer = "http://localhost:8080"
    private fun storageKey(key: String): String = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
    override fun get(key: String): String? = preferences.get(storageKey(key), null)
    override fun put(key: String, value: String?) {
        if (value == null) preferences.remove(storageKey(key)) else preferences.put(storageKey(key), value)
    }
}
