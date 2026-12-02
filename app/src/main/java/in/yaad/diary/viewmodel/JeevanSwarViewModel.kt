package `in`.yaad.diary.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import `in`.yaad.diary.data.DeviceBridge
import `in`.yaad.diary.data.DiaryRepository
import `in`.yaad.diary.data.LoadedPhoto
import `in`.yaad.diary.data.OcrAndGeminiService
import `in`.yaad.diary.model.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

enum class AppTab { TODAY, HEALTH, CONNECT, CARE, MEDS, FAMILY, SETTINGS }

sealed interface ActiveModal {
    data class Prescription(val editMedicine: Medicine? = null) : ActiveModal
    data class VoiceReview(val autoListen: Boolean = false) : ActiveModal
    data object MedicineVoiceTools : ActiveModal
    data class Planner(val initial: PlanEntry? = null) : ActiveModal
    data class Session(val kind: String) : ActiveModal // yoga | meditation
    data class Explain(val medicine: Medicine) : ActiveModal
    data class DoseDetail(val row: DoseRow) : ActiveModal
    data object GeminiEndpointConfig : ActiveModal
}

data class JeevanSwarUiState(
    val db: DiaryDb = DiaryEngine.seed(),
    val demoDb: DiaryDb? = null,
    val timeOffsetMs: Long = 0L,
    val clockMs: Long = System.currentTimeMillis(),
    val activeTab: AppTab = AppTab.TODAY,
    val activeModal: ActiveModal? = null,
    val dueReminder: DoseRow? = null,
    val voiceStatus: String = "",
    val toastMessage: String = "",
    val geminiEndpoint: String = "",
    val notificationsEnabled: Boolean = false,
) {
    val activeData: DiaryDb get() = demoDb ?: db
    val isDemoMode: Boolean get() = demoDb != null
    val effectiveNow: Long get() = clockMs + timeOffsetMs
    val todayDate: String get() = DiaryEngine.dayString(effectiveNow)
    val lang: AppLang get() = AppLang.fromCode(activeData.settings.lang)
    val l10n: L10n get() = L10n(lang)
    val todayRows: List<DoseRow> get() = DiaryEngine.rows(activeData, todayDate)
    val takenCount: Int get() = todayRows.count { it.event.status == "taken" }
    val nextDose: DoseRow?
        get() = todayRows.filter { it.isActive }.minByOrNull { it.targetMillis }
    val lowStockMedicines: List<Medicine>
        get() = activeData.medicines.filter { med ->
            val dailyCount = todayRows.count { it.medicine.id == med.id }
            dailyCount > 0 && med.stock != null && med.stock <= 3 * dailyCount
        }
}

class JeevanSwarViewModel(application: Application) : AndroidViewModel(application) {
    val repository = DiaryRepository(application)
    val device = DeviceBridge(application)
    val ocrService = OcrAndGeminiService(application)

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<JeevanSwarUiState> = _uiState.asStateFlow()

    private val announcedDoses = mutableSetOf<String>()
    private val announcedPlans = mutableSetOf<String>()

    init {
        device.setSpeakingListener { speaking ->
            val l10n = _uiState.value.l10n
            _uiState.update {
                it.copy(
                    voiceStatus = if (speaking) {
                        l10n.t("बोल रहा है…", "Speaking…", "बोलत आहे…", "பேசுகிறது…")
                    } else ""
                )
            }
        }
        startTicker()
    }

    private fun loadInitialState(): JeevanSwarUiState {
        val db = repository.load()
        val startTab = if (db.settings.mode == "family") AppTab.FAMILY else AppTab.TODAY
        return JeevanSwarUiState(
            db = db,
            activeTab = startTab,
            geminiEndpoint = repository.getGeminiEndpoint(),
            notificationsEnabled = device.notificationsEnabled(),
        )
    }

    private fun startTicker() {
        viewModelScope.launch {
            while (isActive) {
                val nowReal = System.currentTimeMillis()
                _uiState.update { it.copy(clockMs = nowReal) }
                checkRemindersAndStale()
                delay(5000L)
            }
        }
    }

    private fun checkRemindersAndStale() {
        val state = _uiState.value
        val data = state.activeData
        val now = state.effectiveNow
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_MONTH, -1)
        }
        val yesterdayDate = DiaryEngine.dayString(cal.timeInMillis)
        val pending = (DiaryEngine.rows(data, yesterdayDate) + state.todayRows)
            .filter { it.isActive }
            .sortedBy { it.targetMillis }

        val stale = pending.filter { now - it.targetMillis >= 1_800_000L }
        if (stale.isNotEmpty()) {
            commit(feedback = false) { d ->
                stale.fold(d) { acc, row -> DiaryEngine.record(acc, row, "unknown", now) }
            }
            if (state.dueReminder != null && stale.any { it.id == state.dueReminder.id }) {
                _uiState.update { it.copy(dueReminder = null) }
                device.silence()
            }
            return
        }

        if (state.dueReminder != null && pending.none { it.id == state.dueReminder.id }) {
            _uiState.update { it.copy(dueReminder = null) }
            device.silence()
            return
        }

        val due = pending.firstOrNull {
            it.targetMillis <= now && "${it.id}|${it.targetMillis}" !in announcedDoses
        }
        if (due != null && state.dueReminder == null) {
            announcedDoses.add("${due.id}|${due.targetMillis}")
            _uiState.update { it.copy(dueReminder = due) }
            announceDose(due)
        }

        // Check planner reminders (only when not in demo mode)
        if (!state.isDemoMode) {
            val duePlan = data.life.plan.firstOrNull { p ->
                val whenMs = DiaryEngine.parseStamp(p.whenStamp) ?: return@firstOrNull false
                !p.done && !p.cancelled && !p.notified &&
                    whenMs <= now && (now - whenMs) < 1_800_000L &&
                    "${p.id}|${p.whenStamp}" !in announcedPlans
            }
            if (duePlan != null) {
                announcedPlans.add("${duePlan.id}|${duePlan.whenStamp}")
                commit(feedback = false) { d ->
                    d.copy(
                        life = d.life.copy(
                            plan = d.life.plan.map {
                                if (it.id == duePlan.id) it.copy(notified = true) else it
                            }
                        )
                    )
                }
                val l10n = state.l10n
                val title = l10n.t("याद दिलाना", "Planner reminder", "स्मरणपत्र", "நினைவூட்டல்")
                showToast("$title · ${duePlan.text}")
                if (state.activeModal == null && state.dueReminder == null) {
                    speak("$title. ${duePlan.text}")
                }
                device.postNotification(title, duePlan.text, duePlan.id)
            }
        }
    }

    private fun announceDose(row: DoseRow) {
        val state = _uiState.value
        val l10n = state.l10n
        val slotName = l10n.slots[DiaryEngine.groupIndex(row.time)]
        val msg = listOf(slotName, row.medicine.name, row.medicine.dose, l10n.food(row.medicine.food))
            .filter { it.isNotBlank() }
            .joinToString(", ")
        val prefix = l10n.t(
            "दवा का समय है। ",
            "It is time for your medicine. ",
            "औषधाची वेळ झाली आहे. ",
            "மருந்து எடுக்கும் நேரம். ",
        )
        speak(prefix + msg)
        if (!state.isDemoMode) {
            device.postNotification("JeevanSwar", msg, row.id)
        }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
        viewModelScope.launch {
            delay(4000L)
            _uiState.update { if (it.toastMessage == message) it.copy(toastMessage = "") else it }
        }
    }

    fun speak(text: String) {
        val state = _uiState.value
        if (!state.activeData.settings.voice) return
        device.speak(text, state.lang)
    }

    fun stopVoice() {
        device.silence()
        _uiState.update { it.copy(voiceStatus = "") }
    }

    fun setVoiceStatus(status: String) {
        _uiState.update { it.copy(voiceStatus = status) }
    }

    fun commit(feedback: Boolean = true, transform: (DiaryDb) -> DiaryDb) {
        val state = _uiState.value
        val l10n = state.l10n
        if (state.isDemoMode) {
            _uiState.update { cur -> cur.copy(demoDb = transform(cur.demoDb ?: cur.db)) }
            if (feedback) {
                showToast(l10n.t("डेमो में सहेजा", "Saved in demo", "डेमोमध्ये जतन", "செயல்விளக்கத்தில் சேமிக்கப்பட்டது"))
            }
        } else {
            val updated = transform(state.db)
            val saved = repository.save(updated)
            if (saved) {
                _uiState.update { it.copy(db = updated) }
                if (feedback) {
                    showToast(l10n.t("सहेजा गया", "Saved", "जतन केले", "சேமிக்கப்பட்டது"))
                }
            } else {
                showToast(l10n.t("सहेज नहीं पाए", "Could not save", "जतन झाले नाही", "சேமிக்க முடியவில்லை"))
            }
        }
    }

    fun updateSettings(transform: (DiarySettings) -> DiarySettings) {
        commit(feedback = false) { d -> d.copy(settings = transform(d.settings)) }
    }

    fun navigateTo(tab: AppTab) {
        stopVoice()
        _uiState.update { it.copy(activeTab = tab, activeModal = null) }
        if (tab == AppTab.FAMILY) {
            updateSettings { it.copy(mode = "family") }
        } else if (tab == AppTab.TODAY) {
            updateSettings { it.copy(mode = "elder") }
        }
    }

    fun openModal(modal: ActiveModal) {
        stopVoice()
        _uiState.update { it.copy(activeModal = modal) }
    }

    fun closeModal() {
        stopVoice()
        _uiState.update { it.copy(activeModal = null) }
    }

    fun dismissReminder() {
        stopVoice()
        _uiState.update { it.copy(dueReminder = null) }
    }

    fun respondToReminder(status: String) {
        val reminder = _uiState.value.dueReminder ?: return
        val now = System.currentTimeMillis() + _uiState.value.timeOffsetMs
        commit { d -> DiaryEngine.record(d, reminder, status, now) }
        _uiState.update { it.copy(dueReminder = null) }
        stopVoice()
    }

    fun recordDose(row: DoseRow, status: String) {
        val now = _uiState.value.effectiveNow
        commit { d -> DiaryEngine.record(d, row, status, now) }
    }

    fun startDemoMode() {
        closeModal()
        stopVoice()
        val state = _uiState.value
        val sim = state.demoDb ?: state.db
        val now = state.effectiveNow
        val todayActive = DiaryEngine.rows(sim, DiaryEngine.dayString(now))
            .filter { it.isActive }
            .sortedBy { it.targetMillis }
        var next = todayActive.firstOrNull { it.targetMillis >= now } ?: todayActive.firstOrNull()
        if (next == null) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = now
                add(Calendar.DAY_OF_MONTH, 1)
            }
            next = DiaryEngine.rows(sim, DiaryEngine.dayString(cal.timeInMillis))
                .firstOrNull { it.isActive }
        }
        if (next == null) {
            showToast(state.l10n.t("कोई निर्धारित खुराक नहीं", "No scheduled dose", "नियोजित मात्रा नाही", "திட்டமிட்ட வேளை இல்லை"))
            return
        }
        announcedDoses.clear()
        val realNow = System.currentTimeMillis()
        _uiState.update {
            it.copy(
                demoDb = sim,
                dueReminder = null,
                timeOffsetMs = next.targetMillis - realNow,
                clockMs = realNow,
            )
        }
        checkRemindersAndStale()
    }

    fun exitDemoMode() {
        closeModal()
        announcedDoses.clear()
        _uiState.update {
            it.copy(
                demoDb = null,
                dueReminder = null,
                timeOffsetMs = 0L,
                clockMs = System.currentTimeMillis(),
            )
        }
    }

    fun savePrescriptionDrafts(drafts: List<MedicineDraft>) {
        val date = _uiState.value.todayDate
        commit { d -> DiaryEngine.saveDrafts(d, drafts, date) }
        closeModal()
    }

    fun savePrescriptionArchive(writtenDate: String, drafts: List<MedicineDraft>, sourceText: String) {
        val state = _uiState.value
        val record = PrescriptionRecord(
            written = writtenDate,
            medicines = drafts.map { PrescriptionMedLine(it.name.trim(), it.dose.trim(), it.directions.trim()) },
            source = sourceText,
            date = state.todayDate,
            at = state.effectiveNow,
        )
        commit { d -> d.copy(life = d.life.copy(prescriptions = d.life.prescriptions + record)) }
        closeModal()
    }

    fun addVital(bp: String, pulse: String) {
        val state = _uiState.value
        val entry = VitalEntry(bp = bp.trim(), pulse = pulse.trim(), date = state.todayDate, at = state.effectiveNow)
        commit { d -> d.copy(life = d.life.copy(vitals = d.life.vitals + entry)) }
    }

    fun addWellness(text: String) {
        val state = _uiState.value
        val entry = TextEntry(text = text.trim(), date = state.todayDate, at = state.effectiveNow)
        commit { d -> d.copy(life = d.life.copy(wellness = d.life.wellness + entry)) }
    }

    fun addSymptom(text: String) {
        val state = _uiState.value
        val entry = TextEntry(text = text.trim(), date = state.todayDate, at = state.effectiveNow)
        commit { d -> d.copy(life = d.life.copy(symptoms = d.life.symptoms + entry)) }
    }

    fun addSessionCompletion(kind: String) {
        val state = _uiState.value
        val entry = TextEntry(text = kind, date = state.todayDate, at = state.effectiveNow)
        commit { d -> d.copy(life = d.life.copy(sessions = d.life.sessions + entry)) }
    }

    fun savePlan(existingId: String?, text: String, whenStamp: String, category: String) {
        val state = _uiState.value
        if (existingId != null) {
            commit { d ->
                d.copy(
                    life = d.life.copy(
                        plan = d.life.plan.map {
                            if (it.id == existingId) {
                                it.copy(text = text.trim(), whenStamp = whenStamp, category = category, notified = false)
                            } else it
                        }
                    )
                )
            }
        } else {
            val entry = PlanEntry(
                text = text.trim(),
                whenStamp = whenStamp,
                category = category,
                date = state.todayDate,
                at = state.effectiveNow,
            )
            commit { d -> d.copy(life = d.life.copy(plan = d.life.plan + entry)) }
        }
        closeModal()
    }

    fun markPlanDone(id: String) {
        commit { d ->
            d.copy(life = d.life.copy(plan = d.life.plan.map { if (it.id == id) it.copy(done = true) else it }))
        }
    }

    fun cancelPlan(id: String) {
        commit { d ->
            d.copy(life = d.life.copy(plan = d.life.plan.map { if (it.id == id) it.copy(cancelled = true) else it }))
        }
    }

    fun requestConnection(name: String, category: String) {
        val state = _uiState.value
        val entry = ConnectionEntry(name = name, category = category, status = "requested", date = state.todayDate, at = state.effectiveNow)
        commit { d -> d.copy(life = d.life.copy(connections = d.life.connections + entry)) }
    }

    fun acceptDemoConnection(id: String) {
        commit { d ->
            d.copy(
                life = d.life.copy(
                    connections = d.life.connections.map { if (it.id == id) it.copy(status = "accepted") else it }
                )
            )
        }
    }

    fun blockDemoProfile(name: String) {
        updateSettings { s ->
            s.copy(blockedProfiles = (s.blockedProfiles + name).distinct())
        }
    }

    fun addHelpRequest(text: String, category: String) {
        val state = _uiState.value
        val entry = HelpRequest(text = text.trim(), category = category, date = state.todayDate, at = state.effectiveNow)
        commit { d -> d.copy(life = d.life.copy(help = d.life.help + entry)) }
    }

    fun acceptHelpRequest(id: String) {
        commit { d ->
            d.copy(life = d.life.copy(help = d.life.help.map { if (it.id == id) it.copy(accepted = true) else it }))
        }
    }

    fun resolveHelpRequest(id: String) {
        commit { d ->
            d.copy(life = d.life.copy(help = d.life.help.map { if (it.id == id) it.copy(done = true) else it }))
        }
    }

    fun applyVoiceActions(actions: List<VoiceAction>) {
        val state = _uiState.value
        commit { d -> DiaryEngine.applyVoice(d, actions, state.todayDate, state.effectiveNow) }
        if (actions.any { it.type == "companion" }) {
            navigateTo(AppTab.CONNECT)
        } else {
            closeModal()
        }
        speak(state.l10n.t("काम की पुष्टि हुई।", "Actions confirmed.", "कृती पुष्ट झाली.", "செயல்கள் உறுதி செய்யப்பட்டன."))
    }

    fun triggerRefillWhatsApp(med: Medicine) {
        val state = _uiState.value
        val l10n = state.l10n
        val contact = state.activeData.settings.contact
        if (contact.isBlank()) {
            navigateTo(AppTab.SETTINGS)
            showToast(
                l10n.t(
                    "परिवार का WhatsApp नंबर सहेजें",
                    "Save a family WhatsApp number",
                    "WhatsApp क्रमांक जतन करा",
                    "WhatsApp எண்ணைச் சேமிக்கவும்",
                )
            )
            return
        }
        val msg = l10n.t(
            "अम्मा की दवा फिर चाहिए",
            "Amma needs a refill",
            "अम्मांना औषध पुन्हा हवे",
            "அம்மாவுக்கு மருந்து தேவை",
        ) + " — ${med.name} (${med.stock ?: 0})"
        device.openWhatsApp(contact, msg)
    }

    fun saveGeminiEndpoint(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("https://")) {
            repository.setGeminiEndpoint(trimmed)
            _uiState.update { it.copy(geminiEndpoint = trimmed) }
            showToast(_uiState.value.l10n.t("सहेजा गया", "Saved", "जतन केले", "சேமிக்கப்பட்டது"))
            closeModal()
        } else {
            showToast("Enter an HTTPS endpoint.")
        }
    }

    fun refreshNotificationStatus() {
        _uiState.update { it.copy(notificationsEnabled = device.notificationsEnabled()) }
    }

    suspend fun loadPhoto(uri: Uri): LoadedPhoto? = ocrService.loadPhotoFromUri(uri)

    override fun onCleared() {
        super.onCleared()
        device.shutdown()
    }
}
