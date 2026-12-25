package urokplan.client.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import urokplan.client.Settings
import urokplan.client.components.FormModel
import urokplan.client.network.Api

class SessionModel(val api: Api, private val settings: Settings) : FormModel() {
    val repository = AuthRepository(api)
    private val currentAccount = MutableStateFlow<Account?>(null)
    val account = currentAccount.asStateFlow()
    private val revision = MutableStateFlow(0)
    val sessionRevision = revision.asStateFlow()
    init {
        api.server = settings.get("server") ?: settings.defaultServer
        edit("server", api.server)
        edit("role", "STUDENT")
        api.onUnauthorized = ::clearSession
    }
    fun connect() {
        val address = value("server").trim().trimEnd('/')
        if (!validate("server" to if (Regex("https?://[^/\\s]+(:[0-9]+)?").matches(address)) null else "Введите http://адрес:порт без пути")) return
        load {
            if (api.server != address) clearSession()
            api.server = address
            settings.put("server", address)
            repository.health()
            operation.value = operation.value.copy(notice = "Подключение установлено. Настройки сохранены.")
        }
    }
    fun authenticate(register: Boolean) {
        val login = value("login").trim()
        val password = value("password")
        if (!validate(
                "login" to if (Regex("[A-Za-z0-9._-]{3,50}").matches(login)) null else "3–50 латинских букв, цифр или . _ -",
                "password" to if (password.length in 8..128) null else "От 8 до 128 символов",
                "name" to if (!register || value("name").trim().length in 2..100) null else "От 2 до 100 символов",
                "confirm" to if (!register || value("confirm") == password) null else "Пароли не совпадают",
            )) return
        submit(if (register) "Аккаунт создан. Теперь войдите." else "Вход выполнен") {
            if (register) {
                repository.register(value("name").trim(), login, password, value("role").ifEmpty { "STUDENT" })
            } else {
                val result = repository.login(login, password)
                api.token = result.accessToken
                currentAccount.value = repository.profile()
                revision.value++
                edit("password", ""); edit("confirm", "")
            }
        }
    }
    fun logout() = submit("Вы вышли из аккаунта") {
        repository.logout()
        clearSession()
    }
    fun clearSession() {
        api.token = null
        currentAccount.value = null
        revision.value++
    }
    override fun onCleared() { api.close() }
}
