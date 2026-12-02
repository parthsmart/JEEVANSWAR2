package `in`.yaad.diary.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import `in`.yaad.diary.R
import `in`.yaad.diary.data.OcrAndGeminiService
import `in`.yaad.diary.model.*
import `in`.yaad.diary.ui.theme.*
import `in`.yaad.diary.viewmodel.JeevanSwarUiState
import kotlinx.coroutines.delay

@Composable
private fun ModalContainer(
    title: String,
    fullScreen: Boolean = false,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = if (fullScreen) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth(0.94f)
                    .heightIn(max = 680.dp)
            },
            shape = if (fullScreen) RoundedCornerShape(0.dp) else RoundedCornerShape(24.dp),
            color = Color(0xFFFAFAF4),
            border = if (fullScreen) null else BorderStroke(1.dp, SageBorder),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (fullScreen) Modifier.systemBarsPadding() else Modifier),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TealInk,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp).testTag("modal_close_button"),
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cd_close_dialog), tint = TealPrimary)
                    }
                }
                HorizontalDivider(color = SageBorder)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
fun VoiceReviewDialog(
    state: JeevanSwarUiState,
    autoListen: Boolean,
    medicineToolsOnly: Boolean,
    onListen: ((String) -> Unit) -> Unit,
    onApplyActions: (List<VoiceAction>) -> Unit,
    onDialSos: () -> Unit,
    onOpenMedicineTools: () -> Unit,
    onClose: () -> Unit,
) {
    val l10n = state.l10n
    val db = state.activeData
    var text by remember { mutableStateOf("") }
    var actions by remember { mutableStateOf<List<VoiceAction>?>(null) }

    fun parseText(input: String) {
        text = input
        actions = if (medicineToolsOnly) {
            DiaryEngine.fallbackActions(input, db, state.todayDate)
        } else {
            DiaryEngine.voiceProposals(input, db, state.todayDate)
        }
    }

    LaunchedEffect(autoListen) {
        if (autoListen) onListen(::parseText)
    }

    fun actionTitle(type: String): String = when (type) {
        "companion" -> l10n.t("साथी खोजें", "Find a companion")
        "vitals" -> l10n.t("रक्तचाप / नाड़ी", "BP and pulse")
        "symptoms" -> l10n.t("लक्षण", "Symptom note")
        "wellness" -> l10n.t("हालचाल", "Wellness")
        "help" -> l10n.t("मदद", "Help or refill")
        "plan" -> l10n.t("प्लान", "Planner")
        "sos" -> "SOS"
        "stock" -> l10n.t("बची गोलियाँ", "Stock count")
        "taken" -> l10n.t("दवा ले ली", "Dose taken")
        "skip" -> l10n.t("खुराक छोड़ी", "Skip dose")
        "snooze" -> l10n.t("10 मिनट बाद", "Snooze dose")
        else -> l10n.t("सेहत का नोट", "Wellness note")
    }

    val scheduled = state.todayRows
    fun isMedAction(a: VoiceAction) = a.type in listOf("stock", "taken", "skip", "snooze")
    fun isValid(a: VoiceAction): Boolean = when {
        a.type == "vitals" -> DiaryEngine.validVital(a.bp, a.pulse)
        a.type == "plan" -> DiaryEngine.validPlan(a.text, a.whenStamp) && (!a.moving || a.targetPlanId.isNotBlank())
        isMedAction(a) -> db.medicines.any { it.id == a.medicineId } && (
            if (a.type == "stock") Regex("^\\d+$").matches(a.text.trim())
            else scheduled.any { it.medicine.id == a.medicineId && it.time == a.time }
        )
        else -> a.text.trim().isNotEmpty()
    }

    ModalContainer(
        title = if (medicineToolsOnly) {
            l10n.t("आवाज़ से अपडेट", "Voice update", "आवाजाने नोंद", "குரல் பதிவு")
        } else {
            l10n.t("बोलकर बताएं", "Tell JeevanSwar")
        },
        onClose = onClose,
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; actions = null },
            label = {
                Text(
                    if (medicineToolsOnly) l10n.t("बोलें या लिखें", "Speak or type")
                    else l10n.t("एक साथ कई बातें बताएं", "Tell us several things at once")
                )
            },
            placeholder = {
                Text(if (medicineToolsOnly) "subah ki goli le li, chaar bachi hain…" else l10n.voiceExample)
            },
            minLines = 3,
            modifier = Modifier.fillMaxWidth().testTag("voice_review_input"),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            JeevanSecondaryButton(
                text = l10n.t("बोलें", "Speak"),
                icon = Icons.Outlined.Mic,
                onClick = { onListen(::parseText) },
                modifier = Modifier.weight(1f).testTag("voice_review_speak_button"),
            )
            JeevanPrimaryButton(
                text = l10n.t("काम जाँचें", "Review actions"),
                enabled = text.isNotBlank(),
                onClick = { parseText(text) },
                modifier = Modifier.weight(1f).testTag("voice_review_parse_button"),
            )
        }

        if (!medicineToolsOnly) {
            JeevanSecondaryButton(
                text = l10n.t("डेमो वाक्य आज़माएँ", "Try demo sentence"),
                onClick = { parseText(l10n.voiceExample) },
                modifier = Modifier.fillMaxWidth().testTag("voice_try_demo_sentence"),
            )
        }

        if (state.voiceStatus.isNotBlank()) {
            Text(state.voiceStatus, style = MaterialTheme.typography.bodyMedium, color = TealPrimary)
        }

        val currentActions = actions
        if (currentActions != null) {
            if (currentActions.isEmpty()) {
                Text(
                    l10n.t(
                        "कोई काम नहीं मिला। उदाहरण आज़माएँ या संबंधित स्क्रीन पर जाएँ।",
                        "Try the example or enter the details on the relevant screen.",
                    ),
                    color = TealMuted,
                )
            } else {
                currentActions.forEachIndexed { idx, action ->
                    Surface(
                        color = InsetBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(actionTitle(action.type), style = MaterialTheme.typography.titleMedium, color = TealInk)
                                IconButton(
                                    onClick = { actions = currentActions.filterIndexed { i, _ -> i != idx } },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.cd_remove_item), tint = SosRed)
                                }
                            }

                            when (action.type) {
                                "sos" -> {
                                    JeevanPrimaryButton(
                                        text = l10n.t("112 डायल करें", "Dial 112"),
                                        icon = Icons.Outlined.Call,
                                        containerColor = SosRed,
                                        onClick = onDialSos,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                "vitals" -> {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = action.bp,
                                            onValueChange = { nv ->
                                                actions = currentActions.mapIndexed { i, a -> if (i == idx) a.copy(bp = nv) else a }
                                            },
                                            label = { Text(l10n.t("रक्तचाप", "BP")) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        OutlinedTextField(
                                            value = action.pulse,
                                            onValueChange = { nv ->
                                                actions = currentActions.mapIndexed { i, a -> if (i == idx) a.copy(pulse = nv) else a }
                                            },
                                            label = { Text(l10n.t("नाड़ी", "Pulse")) },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                "plan" -> {
                                    OutlinedTextField(
                                        value = action.text,
                                        onValueChange = { nv ->
                                            actions = currentActions.mapIndexed { i, a -> if (i == idx) a.copy(text = nv) else a }
                                        },
                                        label = { Text(l10n.t("क्या करना है?", "What is it?")) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    OutlinedTextField(
                                        value = action.whenStamp,
                                        onValueChange = { nv ->
                                            actions = currentActions.mapIndexed { i, a -> if (i == idx) a.copy(whenStamp = nv) else a }
                                        },
                                        label = { Text(l10n.t("तारीख़ और समय (YYYY-MM-DDTHH:mm)", "Date & time (YYYY-MM-DDTHH:mm)")) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                else -> {
                                    if (isMedAction(action)) {
                                        // Medicine selector chips
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            db.medicines.forEach { med ->
                                                FilterChip(
                                                    selected = action.medicineId == med.id,
                                                    onClick = {
                                                        val firstTime = scheduled.firstOrNull { it.medicine.id == med.id }?.time.orEmpty()
                                                        actions = currentActions.mapIndexed { i, a ->
                                                            if (i == idx) a.copy(medicineId = med.id, time = firstTime) else a
                                                        }
                                                    },
                                                    label = { Text(med.name, fontSize = 12.sp) },
                                                )
                                            }
                                        }
                                    }
                                    if (isMedAction(action) && action.type != "stock") {
                                        val times = scheduled.filter { it.medicine.id == action.medicineId }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            times.forEach { row ->
                                                FilterChip(
                                                    selected = action.time == row.time,
                                                    onClick = {
                                                        actions = currentActions.mapIndexed { i, a ->
                                                            if (i == idx) a.copy(time = row.time) else a
                                                        }
                                                    },
                                                    label = { Text(DiaryEngine.formatTime12h(row.time)) },
                                                )
                                            }
                                        }
                                    } else {
                                        OutlinedTextField(
                                            value = action.text,
                                            onValueChange = { nv ->
                                                actions = currentActions.mapIndexed { i, a -> if (i == idx) a.copy(text = nv) else a }
                                            },
                                            label = { Text(actionTitle(action.type)) },
                                            keyboardOptions = if (action.type == "stock") KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val canConfirm = currentActions.any { it.type != "sos" } && currentActions.all(::isValid)
                JeevanPrimaryButton(
                    text = l10n.t("चुने हुए काम सहेजें", "Confirm selected actions", "निवड जतन करा", "தேர்ந்தவற்றைச் சேமி"),
                    icon = Icons.Outlined.Check,
                    enabled = canConfirm,
                    onClick = { onApplyActions(currentActions) },
                    modifier = Modifier.fillMaxWidth().testTag("voice_confirm_actions_button"),
                )
            }
        }

        if (!medicineToolsOnly) {
            JeevanSecondaryButton(
                text = l10n.t("दवा की आवाज़ वाली एंट्री", "Medicine voice tools"),
                onClick = onOpenMedicineTools,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun DoseDetailDialog(
    state: JeevanSwarUiState,
    row: DoseRow,
    onExplain: () -> Unit,
    onMarkTaken: () -> Unit,
    onClose: () -> Unit,
) {
    val l10n = state.l10n
    val liveRow = state.todayRows.find { it.id == row.id } ?: row
    val food = l10n.food(liveRow.medicine.food)

    ModalContainer(title = liveRow.medicine.name, onClose = onClose) {
        Text(
            text = listOf(DiaryEngine.formatTime12h(liveRow.time), liveRow.medicine.dose, food)
                .filter { it.isNotBlank() }
                .joinToString(" · "),
            style = MaterialTheme.typography.titleMedium,
            color = TealMuted,
        )
        StatusBadge(status = liveRow.event.status, l10n = l10n)
        JeevanSecondaryButton(
            text = l10n.t("दवा समझें", "Explain medicine", "औषध समजून घ्या", "மருந்து விளக்கம்"),
            icon = Icons.Outlined.MenuBook,
            onClick = onExplain,
            modifier = Modifier.fillMaxWidth().testTag("dose_explain_button"),
        )
        if (liveRow.isActive) {
            JeevanPrimaryButton(
                text = l10n.t("मैंने ले ली", "I took it", "मी घेतली", "எடுத்தேன்"),
                icon = Icons.Outlined.Check,
                onClick = {
                    onMarkTaken()
                    onClose()
                },
                modifier = Modifier.fillMaxWidth().testTag("dose_mark_taken_button"),
            )
        }
    }
}

@Composable
fun ExplanationDialog(
    state: JeevanSwarUiState,
    medicine: Medicine,
    ocrService: OcrAndGeminiService,
    onSpeak: (String) -> Unit,
    onClose: () -> Unit,
) {
    val l10n = state.l10n
    val db = state.activeData
    var lines by remember(medicine.id, state.lang) { mutableStateOf<List<String>?>(null) }
    var failed by remember(medicine.id, state.lang) { mutableStateOf(false) }

    LaunchedEffect(medicine.id, state.lang) {
        lines = null
        failed = false
        val times = db.schedules.filter { it.medicineId == medicine.id }.map { it.time }
        val remote = ocrService.explainWithGemini(state.geminiEndpoint, state.lang, medicine, times)
        if (remote != null) {
            lines = remote
        } else {
            val info = DiaryEngine.sampleInfo(medicine, l10n)
            if (info != null) {
                val scheduleLine = listOf(
                    medicine.dose,
                    times.joinToString(", ") { DiaryEngine.formatTime12h(it) },
                    l10n.food(medicine.food),
                ).filter { it.isNotBlank() }.joinToString(" · ")
                lines = listOf(info.first, scheduleLine, info.second)
            } else {
                failed = true
            }
        }
    }

    ModalContainer(title = medicine.name, onClose = onClose) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(30.dp))
                .background(StatusTakenBg)
                .padding(horizontal = 12.dp, vertical = 5.dp),
        ) {
            Text(
                l10n.t("सामान्य जानकारी", "General information", "सामान्य माहिती", "பொதுத் தகவல்"),
                color = StatusTakenInk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
            )
        }
        when {
            failed -> Text(
                l10n.t(
                    "अभी विवरण उपलब्ध नहीं है। अपनी पर्ची देखें।",
                    "Explanation unavailable. Refer to your prescription.",
                    "माहिती सध्या उपलब्ध नाही. चिठ्ठी पहा.",
                    "விளக்கம் கிடைக்கவில்லை. மருந்துச் சீட்டைப் பார்க்கவும்.",
                ),
                style = MaterialTheme.typography.bodyLarge,
            )
            lines == null -> CircularProgressIndicator(color = TealPrimary)
            else -> lines!!.forEach { line ->
                Text(line, style = MaterialTheme.typography.bodyLarge, color = TealInk)
            }
        }
        Text(DISCLAIMER_TEXT, style = MaterialTheme.typography.bodyMedium, color = TealMuted)
        Text(FINAL_DOCTOR_LINE, style = MaterialTheme.typography.bodyMedium, color = TealMuted)
        JeevanSecondaryButton(
            text = l10n.t("सुनें", "Read aloud", "ऐका", "கேட்கவும்"),
            icon = Icons.Outlined.VolumeUp,
            onClick = { onSpeak(((lines ?: emptyList()) + FINAL_DOCTOR_LINE).joinToString(". ")) },
            modifier = Modifier.fillMaxWidth().testTag("explain_read_aloud_button"),
        )
    }
}

@Composable
fun ReminderFullScreenDialog(
    state: JeevanSwarUiState,
    reminder: DoseRow,
    onRespond: (String) -> Unit,
    onListen: ((String) -> Unit) -> Unit,
    onSetVoiceMessage: (String) -> Unit,
    onClose: () -> Unit,
) {
    val l10n = state.l10n
    val slotName = l10n.slots[DiaryEngine.groupIndex(reminder.time)]

    ModalContainer(
        title = if (state.isDemoMode) "Demo · JeevanSwar" else "JeevanSwar",
        fullScreen = true,
        onClose = onClose,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF6E3C4)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = Color(0xFF9A642A), modifier = Modifier.size(46.dp))
            }
            Text(
                text = l10n.t("दवा का समय", "Medicine reminder", "औषधाची वेळ", "மருந்து நேரம்"),
                style = MaterialTheme.typography.displaySmall,
                color = TealInk,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "$slotName · ${DiaryEngine.formatTime12h(reminder.time)}",
                style = MaterialTheme.typography.titleMedium,
                color = TealMuted,
            )
            Text(
                text = "${reminder.medicine.name} · ${reminder.medicine.dose}",
                style = MaterialTheme.typography.headlineMedium,
                color = TealPrimary,
                textAlign = TextAlign.Center,
            )
            val food = l10n.food(reminder.medicine.food)
            if (food.isNotBlank()) {
                Text(food, style = MaterialTheme.typography.bodyLarge, color = TealMuted)
            }

            Spacer(Modifier.height(8.dp))
            JeevanPrimaryButton(
                text = l10n.t("ले ली", "Taken", "घेतली", "எடுத்தேன்"),
                icon = Icons.Outlined.DoneAll,
                onClick = { onRespond("taken") },
                modifier = Modifier.fillMaxWidth().testTag("reminder_taken_button"),
            )
            JeevanSecondaryButton(
                text = l10n.t("10 मिनट बाद", "Snooze 10 min", "१० मिनिटांनी", "10 நிமிடம் கழித்து"),
                icon = Icons.Outlined.Alarm,
                onClick = { onRespond("snoozed") },
                modifier = Modifier.fillMaxWidth().testTag("reminder_snooze_button"),
            )
            JeevanSecondaryButton(
                text = l10n.t("छोड़ें", "Skip", "वगळा", "தவிர்"),
                onClick = { onRespond("missed") },
                modifier = Modifier.fillMaxWidth().testTag("reminder_skip_button"),
            )
            JeevanSecondaryButton(
                text = l10n.t("जवाब बोलें", "Speak response", "उत्तर बोला", "பதில் சொல்லவும்"),
                icon = Icons.Outlined.Mic,
                onClick = {
                    onListen { spoken ->
                        when {
                            Regex("baad|बाद|later|snooze|नंतर|பிறகு", RegexOption.IGNORE_CASE).containsMatchIn(spoken) -> onRespond("snoozed")
                            Regex("skip|छोड़|वगळ|தவிர்", RegexOption.IGNORE_CASE).containsMatchIn(spoken) -> onRespond("missed")
                            !Regex("not|nahi|नहीं|नाही|இல்லை", RegexOption.IGNORE_CASE).containsMatchIn(spoken) &&
                                Regex("le li|ले ली|taken|took|घेतली|எடுத்தேன்", RegexOption.IGNORE_CASE).containsMatchIn(spoken) -> onRespond("taken")
                            else -> onSetVoiceMessage(l10n.t("कृपया बटन चुनें", "Please tap a response", "बटण निवडा", "பதிலைத் தேர்ந்தெடுக்கவும்"))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("reminder_speak_button"),
            )
            if (state.voiceStatus.isNotBlank()) {
                Text(state.voiceStatus, style = MaterialTheme.typography.bodyLarge, color = TealPrimary)
            }
        }
    }
}

@Composable
fun PlannerDialog(
    state: JeevanSwarUiState,
    initial: PlanEntry?,
    onListen: ((String) -> Unit) -> Unit,
    onSave: (String?, String, String, String) -> Unit,
    onClose: () -> Unit,
) {
    val l10n = state.l10n
    var text by remember(initial?.id) { mutableStateOf(initial?.text.orEmpty()) }
    var whenStamp by remember(initial?.id) { mutableStateOf(initial?.whenStamp?.ifBlank { DiaryEngine.localStamp(state.effectiveNow) } ?: DiaryEngine.localStamp(state.effectiveNow)) }
    var category by remember(initial?.id) { mutableStateOf(initial?.category?.ifBlank { "task" } ?: "task") }

    val overlap = DiaryEngine.planOverlap(state.activeData, initial?.id, text, whenStamp)
    val valid = DiaryEngine.validPlan(text, whenStamp)

    ModalContainer(title = l10n.t("मेरा प्लान", "My planner"), onClose = onClose) {
        if (overlap.isNotBlank()) {
            Surface(color = Color(0xFFFBEBCF), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "${l10n.t("इस समय पहले से तय है", "Also scheduled at this time")}: $overlap",
                    color = Color(0xFF674524),
                    modifier = Modifier.padding(10.dp),
                )
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(l10n.t("क्या करना है?", "What is it?")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("planner_text_input"),
        )
        OutlinedTextField(
            value = whenStamp,
            onValueChange = { whenStamp = it },
            label = { Text(l10n.t("तारीख़ और समय (YYYY-MM-DDTHH:mm)", "Date and time (YYYY-MM-DDTHH:mm)")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("planner_when_input"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "task" to l10n.t("काम", "Task"),
                "appointment" to l10n.t("मुलाक़ात", "Appointment"),
                "activity" to l10n.t("गतिविधि", "Activity"),
            ).forEach { (code, label) ->
                FilterChip(
                    selected = category == code,
                    onClick = { category = code },
                    label = { Text(label) },
                )
            }
        }
        JeevanSecondaryButton(
            text = l10n.t("बोलें", "Speak"),
            icon = Icons.Outlined.Mic,
            onClick = {
                onListen { spoken ->
                    val parsed = DiaryEngine.voiceProposals(spoken, state.activeData, state.todayDate)
                        .firstOrNull { it.type == "plan" }
                    text = spoken
                    if (!parsed?.whenStamp.isNullOrBlank()) whenStamp = parsed!!.whenStamp
                    if (!parsed?.category.isNullOrBlank()) category = parsed!!.category
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        JeevanPrimaryButton(
            text = l10n.t("प्लान सहेजें", "Save plan"),
            icon = Icons.Outlined.Check,
            enabled = valid,
            onClick = { onSave(initial?.id, text, whenStamp, category) },
            modifier = Modifier.fillMaxWidth().testTag("planner_save_button"),
        )
    }
}

@Composable
fun WellnessSessionDialog(
    state: JeevanSwarUiState,
    kind: String,
    onSpeak: (String) -> Unit,
    onFinish: () -> Unit,
    onClose: () -> Unit,
) {
    val l10n = state.l10n
    val steps = if (kind == "yoga") YOGA_STEPS else MEDITATION_STEPS
    var stepIndex by remember(kind) { mutableIntStateOf(0) }
    var seconds by remember(kind) { mutableIntStateOf(30) }
    var running by remember(kind) { mutableStateOf(false) }

    val (hi, en) = steps[stepIndex]
    val instruction = l10n.t(hi, en)

    LaunchedEffect(running, seconds) {
        if (running && seconds > 0) {
            delay(1000L)
            seconds = (seconds - 1).coerceAtLeast(0)
            if (seconds == 0) running = false
        }
    }

    ModalContainer(
        title = if (kind == "yoga") l10n.t("कुर्सी योग", "Chair yoga") else l10n.t("ध्यान", "Guided meditation"),
        onClose = onClose,
    ) {
        Text(
            text = "${stepIndex + 1} / ${steps.size}",
            style = MaterialTheme.typography.labelLarge,
            color = TealMuted,
        )
        Text(
            text = instruction,
            style = MaterialTheme.typography.headlineMedium,
            color = TealInk,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SoftSageSurface)
                .padding(vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "${seconds}s",
                style = MaterialTheme.typography.displayLarge,
                color = TealPrimary,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            JeevanSecondaryButton(
                text = if (running) l10n.t("रुकें", "Pause") else l10n.t("शुरू करें", "Start"),
                enabled = seconds > 0,
                onClick = {
                    val willStart = !running
                    running = willStart
                    if (willStart) onSpeak(instruction)
                },
                modifier = Modifier.weight(1f).testTag("session_start_pause_button"),
            )
            val isLast = stepIndex + 1 == steps.size
            JeevanPrimaryButton(
                text = if (isLast) l10n.t("पूरा करें", "Finish") else l10n.t("अगला", "Next"),
                onClick = {
                    if (isLast) {
                        onFinish()
                        onClose()
                    } else {
                        stepIndex++
                        seconds = 30
                        running = false
                    }
                },
                modifier = Modifier.weight(1f).testTag("session_next_finish_button"),
            )
        }
    }
}

@Composable
fun GeminiEndpointDialog(
    currentEndpoint: String,
    onSave: (String) -> Unit,
    onClose: () -> Unit,
) {
    var endpoint by remember(currentEndpoint) { mutableStateOf(currentEndpoint) }
    ModalContainer(title = "Gemini server", onClose = onClose) {
        Text(
            text = "Optional HTTPS endpoint for cloud prescription reading and explanations. Leave empty to stay fully on-device.",
            style = MaterialTheme.typography.bodyMedium,
            color = TealMuted,
        )
        OutlinedTextField(
            value = endpoint,
            onValueChange = { endpoint = it },
            label = { Text("HTTPS endpoint URL") },
            placeholder = { Text("https://example.com/api/gemini") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("gemini_endpoint_input"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            JeevanSecondaryButton(
                text = "Cancel",
                onClick = onClose,
                modifier = Modifier.weight(1f),
            )
            JeevanPrimaryButton(
                text = "Save",
                onClick = { onSave(endpoint) },
                modifier = Modifier.weight(1f).testTag("gemini_endpoint_save_button"),
            )
        }
    }
}
