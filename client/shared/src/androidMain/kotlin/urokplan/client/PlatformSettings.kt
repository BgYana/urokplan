package urokplan.client

import android.content.Context

class PlatformSettings(context: Context) : Settings {
    private val preferences = context.getSharedPreferences("urokplan", Context.MODE_PRIVATE)
    override val defaultServer = "http://10.0.2.2:8080"
    override fun get(key: String): String? = preferences.getString(key, null)
    override fun put(key: String, value: String?) {
        preferences.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }
}
