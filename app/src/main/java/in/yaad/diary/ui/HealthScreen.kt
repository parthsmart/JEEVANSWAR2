package `in`.yaad.diary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import `in`.yaad.diary.model.*
import `in`.yaad.diary.ui.theme.*
import `in`.yaad.diary.viewmodel.JeevanSwarUiState

@Composable
fun HealthScreen(
    state: JeevanSwarUiState,
    onAddPrescription: () -> Unit,
    onViewMedicines: () -> Unit,
    onAddVital: (String, String) -> Unit,
    onAddWellness: (String) -> Unit,
    onAddSymptom: (String) -> Unit,
    onSaveDoctor: (String, String, String) -> Unit,
    onDialDoctor: (String) -> Unit,
    onOpenBookingUrl: (String) -> Unit,
    onShareWhatsApp: (String, String) -> Unit,
    onPlanAppointment: (String) -> Unit,
    onListen: ((String) -> Unit) -> Unit,
    onSpeak: (String) -> Unit,
) {
    val l10n = state.l10n
    val db = state.activeData

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = TealMuted, modifier = Modifier.size(16.dp))
                Text(l10n.formatDate(state.effectiveNow), style = MaterialTheme.typography.bodyMedium, color = TealMuted)
            }
            Text(
                text = l10n.t("सेहत", "Health", "आरोग्य", "உடல்நலம்"),
                style = MaterialTheme.typography.displaySmall,
                color = TealInk,
            )
        }

        // Medicines summary & saved prescription records
        LifeCard(
            title = l10n.t("दवाइयाँ", "Medicines", "औषधे", "மருந்துகள்"),
            icon = Icons.Outlined.Medication,
        ) {
            Text(
                text = "${db.medicines.size} ${l10n.t("दवाइयाँ", "medicines", "औषधे", "மருந்துகள்")}",
                style = MaterialTheme.typography.titleMedium,
                color = TealInk,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                JeevanPrimaryButton(
                    text = l10n.t("पर्ची जोड़ें", "Add prescription"),
                    icon = Icons.Outlined.Add,
                    onClick = onAddPrescription,
                    modifier = Modifier.weight(1f).testTag("health_add_prescription"),
                )
                JeevanSecondaryButton(
                    text = l10n.t("दवाइयाँ देखें", "View medicines"),
                    onClick = onViewMedicines,
                    modifier = Modifier.weight(1f).testTag("health_view_medicines"),
                )
            }
            if (db.life.prescriptions.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                db.life.prescriptions.reversed().forEach { rec ->
                    var expanded by remember(rec.id) { mutableStateOf(false) }
                    HorizontalDivider(color = SageBorder, modifier = Modifier.padding(vertical = 8.dp))
                    TextButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "${rec.written.ifBlank { rec.date }} · Prescription record",
                            color = TealPrimary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = TealPrimary,
                        )
                    }
                    if (expanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(InsetBg)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            rec.medicines.forEach { m ->
                                Text("${m.name} ${m.dose}".trim(), fontWeight = FontWeight.Bold, color = TealInk)
                                if (m.directions.isNotBlank()) {
                                    Text(m.directions, style = MaterialTheme.typography.bodyMedium, color = TealMuted)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Vitals (BP & Pulse)
        VitalsCard(
            l10n = l10n,
            items = db.life.vitals,
            onSave = onAddVital,
        )

        // Daily Wellness Check-in
        NoteCard(
            title = l10n.t("आज कैसा महसूस हुआ?", "Daily wellness check-in"),
            l10n = l10n,
            items = db.life.wellness,
            allowReadAloud = false,
            onSave = onAddWellness,
            onListen = onListen,
            onSpeak = onSpeak,
            tagPrefix = "wellness",
        )

        // Symptom Diary
        NoteCard(
            title = l10n.t("लक्षण डायरी", "Symptom diary"),
            l10n = l10n,
            items = db.life.symptoms,
            allowReadAloud = true,
            onSave = onAddSymptom,
            onListen = onListen,
            onSpeak = onSpeak,
            tagPrefix = "symptoms",
        )

        // Doctor Connect
        DoctorConnectCard(
            l10n = l10n,
            settings = db.settings,
            symptoms = db.life.symptoms,
            onSaveDoctor = onSaveDoctor,
            onDialDoctor = onDialDoctor,
            onOpenBookingUrl = onOpenBookingUrl,
            onShareWhatsApp = onShareWhatsApp,
            onPlanAppointment = onPlanAppointment,
            onSpeak = onSpeak,
        )
    }
}

@Composable
private fun VitalsCard(
    l10n: L10n,
    items: List<VitalEntry>,
    onSave: (String, String) -> Unit,
) {
    var bp by remember { mutableStateOf("") }
    var pulse by remember { mutableStateOf("") }
    val valid = DiaryEngine.validVital(bp, pulse)

    LifeCard(
        title = l10n.t("रक्तचाप और नाड़ी", "BP and pulse"),
        icon = Icons.Outlined.MonitorHeart,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = bp,
                onValueChange = { bp = it },
                label = { Text(l10n.t("रक्तचाप", "Blood pressure")) },
                placeholder = { Text("130/85") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("vitals_bp_input"),
            )
            OutlinedTextField(
                value = pulse,
                onValueChange = { pulse = it },
                label = { Text(l10n.t("नाड़ी", "Pulse")) },
                placeholder = { Text("78") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).testTag("vitals_pulse_input"),
            )
        }
        Spacer(Modifier.height(10.dp))
        JeevanPrimaryButton(
            text = l10n.t("रीडिंग सहेजें", "Save reading"),
            icon = Icons.Outlined.Check,
            enabled = valid,
            onClick = {
                onSave(bp, pulse)
                bp = ""
                pulse = ""
            },
            modifier = Modifier.fillMaxWidth().testTag("vitals_save_button"),
        )
        items.reversed().forEach { v ->
            HorizontalDivider(color = SageBorder, modifier = Modifier.padding(vertical = 10.dp))
            Text(DiaryEngine.formatMillisMedium(v.at), style = MaterialTheme.typography.bodyMedium, color = TealMuted)
            val summary = listOfNotNull(
                v.bp.takeIf { it.isNotBlank() }?.let { "BP $it mmHg" },
                v.pulse.takeIf { it.isNotBlank() }?.let { "Pulse $it bpm" },
            ).joinToString(" · ")
            Text(summary, style = MaterialTheme.typography.titleMedium, color = TealInk)
        }
    }
}

@Composable
private fun NoteCard(
    title: String,
    l10n: L10n,
    items: List<TextEntry>,
    allowReadAloud: Boolean,
    onSave: (String) -> Unit,
    onListen: ((String) -> Unit) -> Unit,
    onSpeak: (String) -> Unit,
    tagPrefix: String,
) {
    var text by remember { mutableStateOf("") }

    LifeCard(title = title, icon = Icons.Outlined.FavoriteBorder) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(l10n.t("अपनी बात लिखें", "Your notes")) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_note_input"),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            JeevanSecondaryButton(
                text = l10n.t("बोलें", "Speak"),
                icon = Icons.Outlined.Mic,
                onClick = { onListen { spoken -> text = spoken } },
                modifier = Modifier.weight(1f).testTag("${tagPrefix}_speak_button"),
            )
            JeevanPrimaryButton(
                text = l10n.t("सहेजें", "Save"),
                icon = Icons.Outlined.Check,
                enabled = text.trim().isNotEmpty(),
                onClick = {
                    onSave(text.trim())
                    text = ""
                },
                modifier = Modifier.weight(1f).testTag("${tagPrefix}_save_button"),
            )
        }
        items.reversed().forEach { entry ->
            HorizontalDivider(color = SageBorder, modifier = Modifier.padding(vertical = 10.dp))
            Text(DiaryEngine.formatMillisMedium(entry.at), style = MaterialTheme.typography.bodyMedium, color = TealMuted)
            Spacer(Modifier.height(2.dp))
            Text(entry.text, style = MaterialTheme.typography.bodyLarge, color = TealInk)
            if (allowReadAloud) {
                Spacer(Modifier.height(6.dp))
                JeevanSecondaryButton(
                    text = l10n.t("सुनें", "Read aloud"),
                    icon = Icons.Outlined.VolumeUp,
                    onClick = { onSpeak(entry.text) },
                )
            }
        }
    }
}

@Composable
private fun DoctorConnectCard(
    l10n: L10n,
    settings: DiarySettings,
    symptoms: List<TextEntry>,
    onSaveDoctor: (String, String, String) -> Unit,
    onDialDoctor: (String) -> Unit,
    onOpenBookingUrl: (String) -> Unit,
    onShareWhatsApp: (String, String) -> Unit,
    onPlanAppointment: (String) -> Unit,
    onSpeak: (String) -> Unit,
) {
    var name by remember(settings.doctorName) { mutableStateOf(settings.doctorName) }
    var phone by remember(settings.doctorPhone) { mutableStateOf(settings.doctorPhone) }
    var url by remember(settings.bookingURL) { mutableStateOf(settings.bookingURL) }
    var reportDraft by remember { mutableStateOf<String?>(null) }
    var savedMark by remember { mutableStateOf(false) }

    val cleaned = phone.replace(Regex("[\\s()-]"), "")
    val phoneValid = Regex("^\\+?\\d{10,15}$").matches(cleaned)
    val urlValid = url.trim().isEmpty() || url.trim().startsWith("https://")
    val savedPhone = settings.doctorPhone

    LifeCard(
        title = l10n.t("डॉक्टर से जुड़ें", "Doctor Connect"),
        icon = Icons.Outlined.MedicalServices,
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; savedMark = false },
            label = { Text(l10n.t("डॉक्टर का नाम", "Doctor’s name")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("doctor_name_input"),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it; savedMark = false },
            label = { Text(l10n.t("फ़ोन नंबर", "Phone number")) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth().testTag("doctor_phone_input"),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = url,
            onValueChange = { url = it; savedMark = false },
            label = { Text(l10n.t("क्लिनिक की बुकिंग लिंक", "Clinic booking link (optional)")) },
            placeholder = { Text("https://") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("doctor_url_input"),
        )
        Spacer(Modifier.height(10.dp))
        JeevanSecondaryButton(
            text = l10n.t("संपर्क सहेजें", "Save doctor") + if (savedMark) " ✓" else "",
            enabled = phoneValid && urlValid,
            onClick = {
                val international = if (cleaned.length == 10) "+91$cleaned" else cleaned
                onSaveDoctor(name.trim(), international, url.trim())
                savedMark = true
            },
            modifier = Modifier.fillMaxWidth().testTag("doctor_save_button"),
        )

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            JeevanSecondaryButton(
                text = l10n.t("डॉक्टर को कॉल करें", "Call doctor"),
                icon = Icons.Outlined.Call,
                enabled = savedPhone.isNotBlank(),
                onClick = { onDialDoctor(savedPhone) },
                modifier = Modifier.weight(1f),
            )
            JeevanSecondaryButton(
                text = l10n.t("रिपोर्ट जाँचें", "Symptom summary"),
                enabled = symptoms.isNotEmpty(),
                onClick = {
                    reportDraft = symptoms.takeLast(10)
                        .joinToString("\n") { "${DiaryEngine.formatMillisMedium(it.at)} — ${it.text}" }
                },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (settings.bookingURL.isNotBlank()) {
                JeevanSecondaryButton(
                    text = l10n.t("क्लिनिक में बुक करें", "Book clinic"),
                    onClick = { onOpenBookingUrl(settings.bookingURL) },
                    modifier = Modifier.weight(1f),
                )
            }
            JeevanSecondaryButton(
                text = l10n.t("मुलाक़ात जोड़ें", "Plan appointment"),
                icon = Icons.Outlined.CalendarMonth,
                onClick = { onPlanAppointment(settings.doctorName) },
                modifier = Modifier.weight(1f),
            )
        }

        if (reportDraft != null) {
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(InsetBg)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = reportDraft.orEmpty(),
                    onValueChange = { reportDraft = it },
                    label = { Text(l10n.t("भेजने से पहले जाँचें", "Review before sharing")) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    JeevanSecondaryButton(
                        text = l10n.t("सुनें", "Read aloud"),
                        icon = Icons.Outlined.VolumeUp,
                        enabled = reportDraft.orEmpty().isNotBlank(),
                        onClick = { onSpeak(reportDraft.orEmpty()) },
                        modifier = Modifier.weight(1f),
                    )
                    JeevanPrimaryButton(
                        text = l10n.t("WhatsApp पर भेजें", "Share WhatsApp"),
                        enabled = savedPhone.isNotBlank() && reportDraft.orEmpty().isNotBlank(),
                        onClick = { onShareWhatsApp(savedPhone, reportDraft.orEmpty()) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = l10n.t(
                "मुलाक़ात प्लान में जोड़ने से क्लिनिक की पुष्टि नहीं होती।",
                "A planner entry is a personal reminder. Booking confirmation comes from the clinic.",
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = TealMuted,
        )
    }
}
