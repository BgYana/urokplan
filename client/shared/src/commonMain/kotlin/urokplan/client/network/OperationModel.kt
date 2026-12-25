package urokplan.client.network

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

open class OperationModel : ViewModel() {
    protected val operation = MutableStateFlow(OperationState())
    val state = operation.asStateFlow()

    fun load(block: suspend () -> Unit) {
        if (operation.value.loading || operation.value.submitting) return
        operation.value = operation.value.copy(loading = true, error = null, notice = null)
        viewModelScope.launch {
            try {
                block()
                operation.value = operation.value.copy(uncertain = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                operation.value = operation.value.copy(error = (failure as? ApiFailure)?.message ?: "Не удалось загрузить данные. Попробуйте обновить экран.")
            } finally {
                operation.value = operation.value.copy(loading = false)
            }
        }
    }

    fun submit(success: String = "Изменения сохранены", block: suspend () -> Unit) {
        if (operation.value.submitting || operation.value.loading || operation.value.uncertain) return
        operation.value = operation.value.copy(submitting = true, error = null, notice = null)
        viewModelScope.launch {
            try {
                block()
                operation.value = operation.value.copy(notice = success)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val apiFailure = failure as? ApiFailure
                operation.value = operation.value.copy(
                    error = apiFailure?.message ?: "Не удалось получить результат действия.",
                    uncertain = apiFailure?.uncertain ?: true,
                )
            } finally {
                operation.value = operation.value.copy(submitting = false)
            }
        }
    }

    protected suspend fun refreshAfterChange(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            operation.value = operation.value.copy(error = "Изменения сохранены, но не удалось обновить данные. Повторите загрузку.")
        }
    }
}
