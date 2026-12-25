package urokplan.client.payments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import urokplan.client.components.ConfirmButton
import urokplan.client.components.InfoCard
import urokplan.client.components.Screen
import urokplan.client.components.money

@Composable
fun PaymentScreen(model: PaymentModel, canPay: Boolean, back: () -> Unit) {
    val state by model.state.collectAsState()
    val summary by model.summary.collectAsState()
    val preview by model.preview.collectAsState()
    val current by model.payment.collectAsState()
    val fields by model.fields.collectAsState()
    val errors by model.fieldErrors.collectAsState()
    LaunchedEffect(Unit) { model.reload() }
    DisposableEffect(Unit) { onDispose { model.stopWatching() } }
    val payments = summary?.payments ?: listOfNotNull(current)
    val pending = payments.any { it.status == "PENDING" }
    Screen(if (canPay) "Баланс и оплата" else "Финансовая сводка", state, back, model::reload) {
        summary?.let { data ->
            InfoCard("Баланс занятий", containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f), borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)) {
                Text("${data.availableUnits} занятий", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                Text("Задолженность: ${data.charges.count { it.status == "OPEN" }} занятий")
                Text("Будущих занятий покрыто: ${data.futureCoveredLessonIds.size}")
            }
            if (canPay && !pending) {
                Text("Пополнить баланс", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(fields["units"].orEmpty(), model::changeUnits, Modifier.fillMaxWidth(), label = { Text("Количество занятий") }, isError = errors["units"] != null, singleLine = true, enabled = !state.submitting)
                errors["units"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(onClick = model::calculate, enabled = !state.loading && !state.submitting && !state.uncertain) { Text("Рассчитать оплату") }
                preview?.let { calculation -> InfoCard("К оплате: ${money(calculation.amountMinor)}") {
                    Text("${calculation.unitsToBuy} занятий × ${money(calculation.unitPriceMinor)}")
                    Text("Покрытие задолженности: ${calculation.debtLessonIds.size}; будущих занятий: ${calculation.futureLessonIds.size}")
                    Text("Остаток после покрытия: ${calculation.remainingUnits}")
                    ConfirmButton("Оплатить занятия", "Оплатить занятия на сумму ${money(calculation.amountMinor)}?", !state.submitting && !state.uncertain) { model.create() }
                } }
            }
        }
        Text("Платежи", style = MaterialTheme.typography.titleMedium)
        if (payments.isEmpty() && !state.loading) Text("Платежей пока нет")
        payments.asReversed().sortedBy { it.status != "PENDING" }.forEach { PaymentItem(it) }
    }
}

@Composable
private fun PaymentItem(payment: Payment) {
    val (label, accent) = when (payment.status) {
        "PENDING" -> "Обрабатывается банком" to Color(0xFF806016)
        "SUCCEEDED" -> "Оплата подтверждена" to MaterialTheme.colorScheme.primary
        else -> "Банк отклонил оплату" to Color(0xFF944B65)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = if (payment.status == "PENDING") Color(0xFFFFF6DD) else accent.copy(alpha = 0.06f),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.6f)),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = RoundedCornerShape(50), color = accent.copy(alpha = 0.12f)) {
                Text(label, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = accent, style = MaterialTheme.typography.labelLarge)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(money(payment.amountMinor), style = MaterialTheme.typography.titleLarge)
                Text("${payment.units} занятий", style = MaterialTheme.typography.bodyLarge)
            }
            Text("Платёж №${payment.id.take(8)}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}
