package urokplan.client.payments

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import urokplan.client.Settings
import urokplan.client.components.FormModel
import urokplan.client.network.ApiFailure

class PaymentModel(
    private val repository: PaymentRepository,
    private val settings: Settings,
    server: String,
    accountId: String,
    private val course: String,
    private val student: String,
) : FormModel() {
    val summary = MutableStateFlow<PaymentSummary?>(null)
    val preview = MutableStateFlow<PaymentPreview?>(null)
    val payment = MutableStateFlow<Payment?>(null)
    val watching = MutableStateFlow(false)
    private val key = "payment:$server:$accountId:$course:$student"
    private var polling: Job? = null
    init { edit("units", "1") }
    fun reload() = load {
        val data = repository.summary(course, student)
        summary.value = data
        val trackedId = payment.value?.id ?: settings.get(key)
        val tracked = data.payments.firstOrNull { it.id == trackedId } ?: data.payments.lastOrNull { it.status == "PENDING" }
        payment.value = tracked
        settings.put(key, tracked?.takeIf { it.status == "PENDING" }?.id)
        if (watching.value && tracked?.status != "PENDING") stopWatching()
    }
    fun calculate() {
        val units = value("units").toIntOrNull()
        if (!validate("units" to if (units != null && units in 1..10000) null else "Целое количество от 1 до 10 000")) return
        preview.value = null
        load { preview.value = repository.preview(course, student, units!!) }
    }
    fun changeUnits(value: String) { edit("units", value); preview.value = null }
    fun create() {
        val calculation = preview.value ?: return
        if (summary.value?.payments?.any { it.status == "PENDING" } == true || payment.value?.status == "PENDING") return
        submit("Платёж создан. Ожидаем подтверждения банка.") {
            val created = repository.create(course, student, calculation.unitsToBuy)
            preview.value = null
            update(created)
            startWatching()
        }
    }
    private suspend fun update(result: Payment) {
        payment.value = result
        summary.value?.let { data ->
            val payments = if (data.payments.any { it.id == result.id }) data.payments.map { if (it.id == result.id) result else it } else data.payments + result
            summary.value = data.copy(payments = payments)
        }
        if (result.status == "PENDING") settings.put(key, result.id)
        else if (settings.get(key) == result.id) settings.put(key, null)
        if (result.status != "PENDING") {
            operation.value = operation.value.copy(notice = if (result.status == "SUCCEEDED") "Оплата подтверждена" else "Банк отклонил оплату")
            refreshAfterChange { summary.value = repository.summary(course, student) }
        }
    }
    fun startWatching() {
        if (watching.value || payment.value?.status != "PENDING") return
        val id = payment.value!!.id
        watching.value = true
        polling = viewModelScope.launch {
            try {
                val result = withTimeoutOrNull(60000) {
                    var latest: Payment
                    do {
                        delay(2000)
                        latest = repository.get(id)
                    } while (latest.status == "PENDING")
                    latest
                }
                if (result != null) update(result)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val message = (failure as? ApiFailure)?.message ?: "Не удалось проверить оплату."
                operation.value = operation.value.copy(error = "$message Нажмите «Обновить», чтобы загрузить актуальные данные.")
            } finally {
                if (coroutineContext[Job] == polling) watching.value = false
            }
        }
    }
    fun stopWatching() { polling?.cancel(); polling = null; watching.value = false }
    override fun onCleared() { stopWatching() }
}
