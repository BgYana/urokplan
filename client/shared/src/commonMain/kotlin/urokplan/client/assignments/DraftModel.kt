package urokplan.client.assignments

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import urokplan.client.components.links
import urokplan.client.components.validLinks
import urokplan.client.network.OperationModel
import urokplan.client.network.ApiFailure

class DraftModel(
    private val repository: AssignmentRepository,
    private val assignmentId: String,
    private val publicId: String,
) : OperationModel() {
    private val draftState = MutableStateFlow(DraftState())
    val draft = draftState.asStateFlow()
    private var initialized = false
    private var waiting: Job? = null
    private val mutex = Mutex()

    fun initialize(assignment: Assignment) {
        if (initialized) return
        val latest = assignment.students.firstOrNull { it.studentPublicId == publicId }?.submissions?.maxByOrNull { it.attemptNumber }
        if (latest?.status == "DRAFT") draftState.value = DraftState(text = latest.text.orEmpty(), links = latest.links.joinToString("\n"), message = "Черновик сохранён")
        initialized = true
    }

    fun edit(text: String = draft.value.text, links: String = draft.value.links) {
        if (state.value.submitting) return
        draftState.value = draft.value.copy(text = text, links = links, dirty = true, version = draft.value.version + 1, message = "Есть несохранённые изменения")
        waiting?.cancel()
        if (!draft.value.paused) waiting = viewModelScope.launch {
            delay(2000)
            waiting = null
            mutex.withLock { persist() }
        }
    }

    private suspend fun persist(): Boolean {
        if (!draft.value.dirty) return true
        if (draft.value.paused) return false
        if (!validLinks(draft.value.links)) {
            draftState.value = draft.value.copy(message = "Ссылки должны начинаться с http:// или https://")
            return false
        }
        val snapshot = draft.value
        draftState.value = snapshot.copy(saving = true, message = "Сохранение…")
        return try {
            repository.save(assignmentId, snapshot.text, links(snapshot.links))
            val dirty = draft.value.version != snapshot.version
            draftState.value = draft.value.copy(saving = false, dirty = dirty, message = if (dirty) "Есть несохранённые изменения" else "Черновик сохранён")
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            draftState.value = draft.value.copy(saving = false, paused = true, message = "Не удалось убедиться, что ответ сохранён. Нажмите «Проверить сохранение». Текст останется на экране.")
            false
        }
    }

    fun checkSaved() = load {
        mutex.withLock {
            val assignment = repository.get(assignmentId)
            val latest = assignment.students.first { it.studentPublicId == publicId }.submissions.maxByOrNull { it.attemptNumber }
            val matches = latest?.status == "DRAFT" && latest.text.orEmpty() == draft.value.text.trim() && latest.links == links(draft.value.links)
            draftState.value = draft.value.copy(dirty = !matches, paused = !matches, message = if (matches) "Черновик сохранён" else "Сохранённый ответ отличается от текущего. Ваш текст остался на экране. Нажмите «Сохранить текущий ответ», если хотите сохранить его.")
        }
    }

    fun cancelPendingSave() {
        waiting?.cancel()
        waiting = null
    }

    fun saveExplicitly() {
        if (state.value.loading || state.value.submitting || draft.value.saving) return
        waiting?.cancel()
        draftState.value = draft.value.copy(paused = false)
        viewModelScope.launch { mutex.withLock { persist() } }
    }

    fun send(done: () -> Unit) {
        if (draft.value.text.isBlank() && links(draft.value.links).isEmpty()) {
            draftState.value = draft.value.copy(message = "Введите ответ или добавьте ссылку")
            return
        }
        if (draft.value.paused) return
        waiting?.cancel()
        submit("Работа отправлена на проверку") {
            mutex.withLock {
                if (!persist() || draft.value.dirty) throw ApiFailure("Не удалось сохранить ответ. Работа пока не отправлена на проверку.")
                repository.submit(assignmentId)
                done()
            }
        }
    }
}
