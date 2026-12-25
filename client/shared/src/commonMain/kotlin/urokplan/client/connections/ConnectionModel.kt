package urokplan.client.connections

import kotlinx.coroutines.flow.MutableStateFlow
import urokplan.client.auth.Account
import urokplan.client.components.FormModel

class ConnectionModel(private val repository: ConnectionRepository, val account: Account) : FormModel() {
    val connections = MutableStateFlow<List<Connection>>(emptyList())
    val requests = MutableStateFlow<List<ConnectionRequest>>(emptyList())
    val found = MutableStateFlow<Account?>(null)
    private suspend fun refresh() {
        connections.value = repository.connections()
        requests.value = repository.requests()
    }
    fun reload() = load { refresh() }
    fun find() {
        if (!validate("publicId" to if (value("publicId").isNotBlank()) null else "Введите публичный ID")) return
        found.value = null
        load { found.value = repository.find(value("publicId").trim()) }
    }
    fun invite() = submit("Запрос отправлен") {
        repository.invite(requireNotNull(found.value).publicId, account.teacher)
        refreshAfterChange { refresh() }
    }
    fun decide(id: String, accept: Boolean) = submit(if (accept) "Учебная связь установлена" else "Запрос отклонён") {
        repository.decide(id, accept)
        refreshAfterChange { refresh() }
    }
}
