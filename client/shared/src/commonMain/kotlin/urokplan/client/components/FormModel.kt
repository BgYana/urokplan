package urokplan.client.components

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import urokplan.client.network.OperationModel

open class FormModel : OperationModel() {
    private val values = MutableStateFlow<Map<String, String>>(emptyMap())
    private val errors = MutableStateFlow<Map<String, String>>(emptyMap())
    val fields = values.asStateFlow()
    val fieldErrors = errors.asStateFlow()
    fun value(key: String) = values.value[key].orEmpty()
    fun edit(key: String, value: String) {
        values.value = values.value + (key to value)
        errors.value = errors.value - key
    }
    fun validate(vararg rules: Pair<String, String?>): Boolean {
        errors.value = rules.mapNotNull { (key, error) -> error?.let { key to it } }.toMap()
        return errors.value.isEmpty()
    }
}
