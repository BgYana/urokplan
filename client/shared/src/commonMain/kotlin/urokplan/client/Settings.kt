package urokplan.client

interface Settings {
    val defaultServer: String
    fun get(key: String): String?
    fun put(key: String, value: String?)
}
