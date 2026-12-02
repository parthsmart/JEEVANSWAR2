package `in`.yaad.diary.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.yaad.diary.model.*
import `in`.yaad.diary.ui.theme.*
import `in`.yaad.diary.viewmodel.JeevanSwarUiState

@Composable
fun MedicinesScreen(
    state: JeevanSwarUiState,
    onAddPrescription: () -> Unit,
    onExplainMedicine: (Medicine) -> Unit,
    onEditMedicine: (Medicine) -> Unit,
) {
    val l10n = state.l10n
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(l10n.formatDate(state.effectiveNow), style = MaterialTheme.typography.bodyMedium, color = TealMuted)
                Text(
                    l10n.t("दवाइयाँ", "Medicines", "औषधे", "மருந்துகள்"),
                    style = MaterialTheme.typography.displaySmall,
                    color = TealInk,
                )
            }
            JeevanPrimaryButton(
                text = l10n.t("पर्ची जोड़ें", "Add prescription", "चिठ्ठी जोडा", "சீட்டு சேர்"),
                icon = Icons.Outlined.Add,
                onClick = onAddPrescription,
                modifier = Modifier.testTag("meds_add_prescription"),
            )
        }

        MedicineListSection(
            state = state,
            onExplainMedicine = onExplainMedicine,
            onEditMedicine = onEditMedicine,
        )
    }
}

@Composable
fun FamilyScreen(
    state: JeevanSwarUiState,
    onAddPrescription: () -> Unit,
    onExplainMedicine: (Medicine) -> Unit,
    onEditMedicine: (Medicine) -> Unit,
    onRefillWhatsApp: (Medicine) -> Unit,
    onAcceptHelpRequest: (String) -> Unit,
) {
    val l10n = state.l10n
    val db = state.activeData
    val missedRows = state.todayRows.filter { it.event.status == "unknown" || it.event.status == "missed" }
    val activeHelp = db.life.help.filter { !it.done }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(l10n.formatDate(state.effectiveNow), style = MaterialTheme.typography.bodyMedium, color = TealMuted)
                Text(
                    l10n.t("परिवार", "Family", "कुटुंब", "குடும்பம்"),
                    style = MaterialTheme.typography.displaySmall,
                    color = TealInk,
                )
            }
            JeevanPrimaryButton(
                text = l10n.t("पर्ची जोड़ें", "Add prescription", "चिठ्ठी जोडा", "சீட்டு சேர்"),
                icon = Icons.Outlined.Add,
                onClick = onAddPrescription,
                modifier = Modifier.testTag("family_add_prescription"),
            )
        }

        // 3-stat strip
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            StatTile(
                value = "${state.takenCount}/${state.todayRows.size}",
                label = l10n.t("पुष्ट खुराक", "Confirmed", "पुष्टी मात्रा", "உறுதி"),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = missedRows.size.toString(),
                label = l10n.t("छूटी / अपुष्ट", "Missed", "चुकलेली", "தவறியவை"),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = state.lowStockMedicines.size.toString(),
                label = l10n.t("रिफ़िल चाहिए", "Refills", "रिफिल", "மீண்டும்"),
                modifier = Modifier.weight(1f),
            )
        }

        // Missed / unconfirmed rows
        missedRows.forEach { row ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = IvorySurface,
                border = BorderStroke(1.dp, SageBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(row.medicine.name, style = MaterialTheme.typography.titleMedium, color = TealInk)
                        Text(DiaryEngine.formatTime12h(row.time), style = MaterialTheme.typography.bodyMedium, color = TealMuted)
                    }
                    StatusBadge(status = row.event.status, l10n = l10n)
                }
            }
        }

        // Refill alerts
        state.lowStockMedicines.forEach { med ->
            RefillAlertCard(
                medicine = med,
                l10n = l10n,
                onWhatsApp = { onRefillWhatsApp(med) },
            )
        }

        // Open Help Requests for Family
        if (activeHelp.isNotEmpty()) {
            LifeCard(title = l10n.t("सहायता के अनुरोध", "Help requests"), icon = Icons.Outlined.VolunteerActivism) {
                activeHelp.reversed().forEachIndexed { idx, req ->
                    if (idx > 0) HorizontalDivider(color = SageBorder, modifier = Modifier.padding(vertical = 10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(req.text, style = MaterialTheme.typography.titleMedium, color = TealInk)
                        if (req.accepted) {
                            Text(
                                l10n.t("स्वीकार किया गया", "Accepted"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = StatusTakenInk,
                                fontWeight = FontWeight.SemiBold,
                            )
                        } else {
                            JeevanPrimaryButton(
                                text = l10n.t("ज़िम्मेदारी लें", "I’ll handle this"),
                                onClick = { onAcceptHelpRequest(req.id) },
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = l10n.t("दवाइयाँ", "Medicines", "औषधे", "மருந்துகள்"),
            style = MaterialTheme.typography.headlineMedium,
            color = TealInk,
        )
        MedicineListSection(
            state = state,
            onExplainMedicine = onExplainMedicine,
            onEditMedicine = onEditMedicine,
        )

        // Today's notes
        db.notes.filter { it.date == state.todayDate }.forEach { note ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = IvorySurface,
                border = BorderStroke(1.dp, SageBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.FavoriteBorder, contentDescription = null, tint = TealPrimary)
                    Text(note.text, style = MaterialTheme.typography.bodyLarge, color = TealInk)
                }
            }
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = IvorySurface,
        border = BorderStroke(1.dp, SageBorder),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = TealInk)
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TealMuted, maxLines = 2)
        }
    }
}

@Composable
fun MedicineListSection(
    state: JeevanSwarUiState,
    onExplainMedicine: (Medicine) -> Unit,
    onEditMedicine: (Medicine) -> Unit,
) {
    val db = state.activeData
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        db.medicines.forEach { med ->
            val timesStr = db.schedules
                .filter { it.medicineId == med.id }
                .joinToString(", ") { DiaryEngine.formatTime12h(it.time) }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = IvorySurface,
                border = BorderStroke(1.dp, SageBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFE3EEE3)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Medication, contentDescription = null, tint = Color(0xFF226152))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(med.name, style = MaterialTheme.typography.titleMedium, color = TealInk)
                        Text(
                            text = buildString {
                                append(med.dose)
                                if (timesStr.isNotBlank()) append(" · $timesStr")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TealMuted,
                        )
                    }
                    IconButton(
                        onClick = { onExplainMedicine(med) },
                        modifier = Modifier.size(48.dp).testTag("explain_med_${med.id}"),
                    ) {
                        Icon(Icons.Outlined.MenuBook, contentDescription = "Explain ${med.name}", tint = TealPrimary)
                    }
                    IconButton(
                        onClick = { onEditMedicine(med) },
                        modifier = Modifier.size(48.dp).testTag("edit_med_${med.id}"),
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit ${med.name}", tint = TealPrimary)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    state: JeevanSwarUiState,
    onSavePhone: (String) -> Unit,
    onInvalidPhone: (String) -> Unit,
    onToggleVoice: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onConfigureGeminiServer: () -> Unit,
) {
    val l10n = state.l10n
    val db = state.activeData
    var phone by remember(db.settings.contact) { mutableStateOf(db.settings.contact) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text(l10n.formatDate(state.effectiveNow), style = MaterialTheme.typography.bodyMedium, color = TealMuted)
            Text(
                l10n.t("सेटिंग्स", "Settings", "सेटिंग्ज", "அமைப்புகள்"),
                style = MaterialTheme.typography.displaySmall,
                color = TealInk,
            )
        }

        LifeCard(
            title = l10n.t("परिवार और आवाज़", "Family & Voice", "कुटुंब आणि आवाज", "குடும்பம் மற்றும் குரல்"),
            icon = Icons.Outlined.Tune,
        ) {
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = {
                    Text(
                        l10n.t(
                            "परिवार का WhatsApp नंबर",
                            "Family WhatsApp number",
                            "कुटुंबाचा WhatsApp क्रमांक",
                            "குடும்ப WhatsApp எண்",
                        )
                    )
                },
                placeholder = { Text("+91 98765 43210") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth().testTag("settings_phone_input"),
            )
            Spacer(Modifier.height(10.dp))
            JeevanPrimaryButton(
                text = l10n.t("नंबर सहेजें", "Save number", "क्रमांक जतन करा", "எண்ணைச் சேமிக்கவும்"),
                icon = Icons.Outlined.Check,
                onClick = {
                    val cleaned = phone.replace(Regex("[\\s()+-]"), "")
                    if (cleaned.isNotEmpty() && !Regex("^\\d{10,15}$").matches(cleaned)) {
                        onInvalidPhone(
                            l10n.t(
                                "पूरा नंबर दर्ज करें",
                                "Enter a full phone number",
                                "पूर्ण क्रमांक लिहा",
                                "முழு எண்ணை உள்ளிடவும்",
                            )
                        )
                    } else {
                        val normalized = if (cleaned.length == 10) "91$cleaned" else cleaned
                        onSavePhone(normalized)
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("settings_save_phone_button"),
            )

            HorizontalDivider(color = SageBorder, modifier = Modifier.padding(vertical = 14.dp))

            JeevanSecondaryButton(
                text = "${l10n.t("आवाज़", "Voice", "आवाज", "குரல்")} · ${if (db.settings.voice) "ON" else "OFF"}",
                icon = Icons.Outlined.VolumeUp,
                onClick = onToggleVoice,
                modifier = Modifier.fillMaxWidth().testTag("settings_voice_toggle"),
            )
            Spacer(Modifier.height(10.dp))
            val notifStatus = if (state.notificationsEnabled) "granted" else "default"
            JeevanSecondaryButton(
                text = "${l10n.t("सूचनाएँ", "Notifications", "सूचना", "அறிவிப்புகள்")} · $notifStatus",
                icon = Icons.Outlined.Notifications,
                onClick = onRequestNotificationPermission,
                modifier = Modifier.fillMaxWidth().testTag("settings_notifications_button"),
            )
            Spacer(Modifier.height(10.dp))
            JeevanSecondaryButton(
                text = "Gemini server" + if (state.geminiEndpoint.isNotBlank()) " · configured" else "",
                icon = Icons.Outlined.CloudQueue,
                onClick = onConfigureGeminiServer,
                modifier = Modifier.fillMaxWidth().testTag("settings_gemini_server_button"),
            )
        }
    }
}
