const list = document.querySelector('#payments');
const message = document.querySelector('#message');
const refresh = document.querySelector('#refresh');
let busy = false;
let stopped = false;

async function request(path, options = {}) {
  const response = await fetch(path, { ...options, signal: AbortSignal.timeout(10000) });
  if (!response.ok) throw new Error('Не удалось завершить действие.');
  return response.json();
}

function showMessage(text, error = false) {
  message.textContent = text;
  message.className = error ? 'error' : '';
}

async function load() {
  if (busy) return;
  busy = true;
  refresh.disabled = true;
  try {
    const payments = await request('/api/mock-payments/pending');
    list.replaceChildren();
    for (const payment of payments) {
      const card = document.createElement('article');
      const title = document.createElement('h3');
      title.textContent = `Платёж №${payment.paymentId.slice(0, 8)}`;
      const details = document.createElement('p');
      details.textContent = `УрокПлан · ${payment.units} занятий · ${new Intl.NumberFormat('ru-RU', { style: 'currency', currency: 'RUB' }).format(payment.amountMinor / 100)} · ${new Date(payment.createdAt).toLocaleString('ru-RU')}`;
      const actions = document.createElement('div');
      actions.className = 'actions';
      for (const [label, outcome] of [['Подтвердить', 'SUCCESS'], ['Отклонить', 'FAILURE']]) {
        const button = document.createElement('button');
        button.textContent = label;
        if (outcome === 'FAILURE') button.className = 'secondary';
        button.onclick = () => resolve(payment.providerPaymentId, outcome);
        actions.append(button);
      }
      card.append(title, details, actions);
      list.append(card);
    }
    if (!payments.length) list.textContent = 'Ожидающих платежей нет. Создайте платёж в приложении ученика.';
    stopped = false;
  } catch {
    showMessage('Не удалось обновить список платежей. Нажмите «Обновить», чтобы попробовать снова.', true);
    stopped = true;
  } finally {
    busy = false;
    refresh.disabled = false;
  }
}

async function resolve(id, outcome) {
  if (busy) return;
  busy = true;
  refresh.disabled = true;
  list.querySelectorAll('button').forEach(button => button.disabled = true);
  let success = false;
  try {
    await request(`/api/mock-payments/${encodeURIComponent(id)}/result`, {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ outcome })
    });
    showMessage(outcome === 'SUCCESS' ? 'Оплата подтверждена.' : 'Банк отклонил оплату.');
    success = true;
  } catch {
    showMessage('Не удалось узнать результат. Обновите список платежей перед повторным подтверждением.', true);
    stopped = true;
  } finally {
    busy = false;
    refresh.disabled = false;
  }
  if (success) await load();
}

refresh.onclick = () => { showMessage(''); load(); };
setInterval(() => { if (!stopped && !document.hidden) load(); }, 2000);
load();
