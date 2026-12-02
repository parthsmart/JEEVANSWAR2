package `in`.yaad.diary.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.yaad.diary.R
import `in`.yaad.diary.model.*
import `in`.yaad.diary.ui.theme.*
import `in`.yaad.diary.viewmodel.ActiveModal
import `in`.yaad.diary.viewmodel.JeevanSwarUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TodayScreen(
    state: JeevanSwarUiState,
    onDemoStart: () -> Unit,
    onAddPrescription: () -> Unit,
    onSpeakUpdate: () -> Unit,
    onDoseClick: (DoseRow) -> Unit,
    onRefillWhatsApp: (Medicine) -> Unit,
    onOpenPlanner: (PlanEntry?) -> Unit,
    onPlanDone: (String) -> Unit,
    onPlanCancel: (String) -> Unit,
    onOpenSession: (String) -> Unit,
    onTogglePauseMovement: (Boolean) -> Unit,
) {
    val l10n = state.l10n
    val slotNames = l10n.slots
    val englishSlotNames = listOf("Morning", "Afternoon", "Evening", "Night")
    val slotIcons = listOf(
        Icons.Outlined.WbTwilight,
        Icons.Outlined.WbSunny,
        Icons.Outlined.Brightness6,
        Icons.Outlined.Bedtime,
    )
    val slotColors = listOf(
        SlotMorningTint to SlotMorningInk,
        SlotAfternoonTint to SlotAfternoonInk,
        SlotEveningTint to SlotEveningInk,
        SlotNightTint to SlotNightInk,
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Intro header with date + Demo mode pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = TealMuted, modifier = Modifier.size(16.dp))
                    Text(
                        text = l10n.formatDate(state.effectiveNow),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TealMuted,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = l10n.t("नमस्ते, अम्मा", "Namaste, Amma", "नमस्कार, अम्मा", "வணக்கம், அம்மா"),
                        style = MaterialTheme.typography.displaySmall,
                        color = TealInk,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "✺",
                        fontFamily = LoraFontFamily,
                        fontSize = 24.sp,
                        color = MarigoldAccent,
                    )
                }
            }
            OutlinedButton(
                onClick = onDemoStart,
                shape = RoundedCornerShape(99.dp),
                border = BorderStroke(1.dp, SageBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = IvorySurface,
                    contentColor = TealPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("demo_mode_button"),
            ) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = Color(0xFF29705B), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = l10n.t("डेमो मोड", "Demo mode", "डेमो मोड", "செயல்விளக்கம்"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Hero Next Dose Card
        NextDoseHeroCard(state = state, l10n = l10n, slotNames = slotNames)

        // Quick Tools: Add Prescription + Speak an update
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QuickToolTile(
                title = l10n.t("पर्ची जोड़ें", "Add prescription", "चिठ्ठी जोडा", "சீட்டு சேர்க்கவும்"),
                subtitle = l10n.t("फ़ोटो या टेक्स्ट", "Photo or text", "फोटो किंवा मजकूर", "படம் அல்லது உரை"),
                icon = Icons.Outlined.NoteAdd,
                bg = SoftSageSurface,
                border = Color(0xFFD1DBC3),
                iconBg = SoftSageIconBg,
                iconTint = SoftSageInk,
                onClick = onAddPrescription,
                modifier = Modifier.weight(1f).testTag("quick_add_prescription"),
            )
            QuickToolTile(
                title = l10n.t("बोलकर बताएं", "Speak an update", "बोलून सांगा", "பேசிப் பதிவிடு"),
                subtitle = l10n.t("या लिखें", "Or type", "किंवा लिहा", "அல்லது எழுதவும்"),
                icon = Icons.Outlined.Mic,
                bg = ApricotSurface,
                border = ApricotBorder,
                iconBg = ApricotIconBg,
                iconTint = ApricotInk,
                onClick = onSpeakUpdate,
                modifier = Modifier.weight(1f).testTag("quick_speak_update"),
            )
        }

        // Low stock refills on Today screen
        state.lowStockMedicines.forEach { med ->
            RefillAlertCard(
                medicine = med,
                l10n = l10n,
                onWhatsApp = { onRefillWhatsApp(med) },
            )
        }

        // Daily Schedule Header
        Column(modifier = Modifier.padding(top = 6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(22.dp)
                        .height(2.dp)
                        .background(Color(0xFF70927B)),
                )
                Text(
                    text = "DAILY SCHEDULE",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF677B67),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = l10n.t("आज की दवाइयाँ", "Today’s medicines", "आजची औषधे", "இன்றைய மருந்துகள்"),
                style = MaterialTheme.typography.headlineMedium,
                color = TealInk,
            )
        }

        // 4 Daily Schedule Slot Cards
        slotNames.forEachIndexed { idx, slotTitle ->
            val slotRows = state.todayRows.filter { DiaryEngine.groupIndex(it.time) == idx }
            val (tint, ink) = slotColors[idx]
            ScheduleSlotCard(
                slotTitle = slotTitle,
                englishSub = if (state.lang != AppLang.EN) englishSlotNames[idx] else null,
                icon = slotIcons[idx],
                tint = tint,
                ink = ink,
                rows = slotRows,
                l10n = l10n,
                onDoseClick = onDoseClick,
            )
        }

        // Today's Planner Card
        val activePlans = state.activeData.life.plan
            .filter { !it.done && !it.cancelled }
            .sortedBy { it.whenStamp }

        LifeCard(
            title = l10n.t("मेरा प्लान", "My planner", "माझा प्लॅन", "என் திட்டம்"),
            icon = Icons.Outlined.CalendarMonth,
        ) {
            JeevanSecondaryButton(
                text = l10n.t("काम या मुलाक़ात जोड़ें", "Add a task or appointment"),
                icon = Icons.Outlined.Add,
                onClick = { onOpenPlanner(null) },
                modifier = Modifier.fillMaxWidth().testTag("today_add_plan_button"),
            )
            Spacer(Modifier.height(10.dp))
            if (activePlans.isEmpty()) {
                Text(
                    text = l10n.t("अभी कोई काम तय नहीं है।", "Nothing planned yet."),
                    style = MaterialTheme.typography.bodyLarge,
                    color = TealMuted,
                )
            } else {
                activePlans.forEachIndexed { idx, plan ->
                    if (idx > 0) HorizontalDivider(color = SageBorder, modifier = Modifier.padding(vertical = 10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(plan.text, style = MaterialTheme.typography.titleMedium, color = TealInk)
                        Text(
                            DiaryEngine.formatWhenDisplay(plan.whenStamp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TealMuted,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            JeevanSecondaryButton(
                                text = l10n.t("बदलें", "Edit"),
                                onClick = { onOpenPlanner(plan) },
                                modifier = Modifier.weight(1f),
                            )
                            JeevanSecondaryButton(
                                text = l10n.t("पूरा हुआ", "Done"),
                                icon = Icons.Outlined.Check,
                                onClick = { onPlanDone(plan.id) },
                                modifier = Modifier.weight(1f),
                            )
                            JeevanSecondaryButton(
                                text = l10n.t("रद्द", "Cancel"),
                                onClick = { onPlanCancel(plan.id) },
                            )
                        }
                    }
                }
            }
        }

        // Time for Yourself (Chair Yoga + Meditation)
        LifeCard(
            title = l10n.t("अपने लिए समय", "Time for yourself"),
            icon = Icons.Outlined.Spa,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                JeevanSecondaryButton(
                    text = l10n.t("कुर्सी योग", "Gentle chair yoga"),
                    enabled = !state.activeData.settings.pauseMovement,
                    onClick = { onOpenSession("yoga") },
                    modifier = Modifier.weight(1f).testTag("start_yoga_button"),
                )
                JeevanSecondaryButton(
                    text = l10n.t("ध्यान", "Guided meditation"),
                    onClick = { onOpenSession("meditation") },
                    modifier = Modifier.weight(1f).testTag("start_meditation_button"),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onTogglePauseMovement(!state.activeData.settings.pauseMovement) }
                    .padding(vertical = 4.dp),
            ) {
                Checkbox(
                    checked = state.activeData.settings.pauseMovement,
                    onCheckedChange = onTogglePauseMovement,
                    modifier = Modifier.testTag("pause_movement_checkbox"),
                )
                Text(
                    text = l10n.t(
                        "डॉक्टर की सलाह पर शारीरिक गतिविधियाँ रोकें",
                        "Pause movement sessions on my clinician’s advice",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TealInk,
                )
            }
        }
    }
}

@Composable
private fun NextDoseHeroCard(
    state: JeevanSwarUiState,
    l10n: L10n,
    slotNames: List<String>,
) {
    val next = state.nextDose
    val nextTimeDisplay = if (next != null) {
        val until = next.event.until
        val hhmm = if (until != null) {
            SimpleDateFormat("HH:mm", Locale.US).format(Date(until))
        } else next.time
        DiaryEngine.formatTime12h(hhmm)
    } else "—"

    val total = state.todayRows.size.coerceAtLeast(1)
    val progress = state.takenCount.toFloat() / total.toFloat()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(TealDark, TealMid, Color(0xFF236852))
                )
            ),
    ) {
        // Amma illustration anchored to bottom-right
        Image(
            painter = painterResource(R.drawable.img_hero_amma),
            contentDescription = stringResource(R.string.cd_amma_illustration),
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomEnd,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .fillMaxWidth(0.45f)
                .height(185.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth(0.68f)
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(HeroPulse),
                )
                Text(
                    text = l10n.t("अगली खुराक", "Next dose", "पुढील मात्रा", "அடுத்த வேளை"),
                    color = HeroText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = nextTimeDisplay,
                style = MaterialTheme.typography.displayLarge,
                color = HeroText,
                fontSize = 42.sp,
            )

            Spacer(Modifier.height(4.dp))
            if (next != null) {
                Text(
                    text = "${next.medicine.name}  ${next.medicine.dose}",
                    color = HeroText,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                val foodStr = l10n.food(next.medicine.food)
                val mealText = buildString {
                    append(slotNames[DiaryEngine.groupIndex(next.time)])
                    if (foodStr.isNotBlank()) append(" · $foodStr")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, tint = HeroSubtle, modifier = Modifier.size(16.dp))
                    Text(text = mealText, color = HeroSubtle, fontSize = 15.sp)
                }
            } else {
                Text(
                    text = l10n.t("आज और रिमाइंडर नहीं", "No more reminders today", "आज पूर्ण", "இன்று முடிந்தது"),
                    color = HeroText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "${state.takenCount} / ${state.todayRows.size} ${l10n.t("खुराक ली", "doses taken", "मात्रा घेतल्या", "எடுத்த வேளைகள்")}",
                color = Color(0xFFEDF6DF),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = HeroProgressFill,
                trackColor = HeroProgressTrack,
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
        }
    }
}

@Composable
private fun QuickToolTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    bg: Color,
    border: Color,
    iconBg: Color,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF203E31),
                    lineHeight = 21.sp,
                )
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = TealMuted,
                )
            }
        }
    }
}

@Composable
private fun ScheduleSlotCard(
    slotTitle: String,
    englishSub: String?,
    icon: ImageVector,
    tint: Color,
    ink: Color,
    rows: List<DoseRow>,
    l10n: L10n,
    onDoseClick: (DoseRow) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(19.dp),
        color = IvorySurface,
        border = BorderStroke(1.dp, SageBorder),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            // Gradient header matching style.css
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(tint.copy(alpha = 0.48f), IvorySurface)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tint),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(26.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(slotTitle, style = MaterialTheme.typography.titleLarge, color = TealInk)
                    if (englishSub != null) {
                        Text(englishSub, fontSize = 14.sp, color = TealMuted)
                    }
                }
                val timeSummary = if (rows.isEmpty()) "—" else rows.map { DiaryEngine.formatTime12h(it.time) }.distinct().joinToString(" · ")
                Text(
                    text = timeSummary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TealMuted,
                )
            }
            HorizontalDivider(color = Color(0xFFE6EADF), thickness = 1.dp)

            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                if (rows.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.Eco, contentDescription = null, tint = TealMuted, modifier = Modifier.size(18.dp))
                        Text(
                            text = l10n.t("कोई दवा नहीं", "No medicines scheduled", "औषध नाही", "மருந்து இல்லை"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = TealMuted,
                        )
                    }
                } else {
                    rows.forEachIndexed { idx, row ->
                        if (idx > 0) HorizontalDivider(color = Color(0xFFEDF1E7), modifier = Modifier.padding(vertical = 4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onDoseClick(row) }
                                .defaultMinSize(minHeight = 56.dp)
                                .padding(vertical = 6.dp)
                                .testTag("dose_row_${row.medicine.id}_${row.time}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(PillChipBg)
                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(Icons.Outlined.Medication, contentDescription = null, tint = PillChipInk, modifier = Modifier.size(15.dp))
                                    Text(
                                        text = row.medicine.name,
                                        color = PillChipInk,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                val food = l10n.food(row.medicine.food)
                                Text(
                                    text = buildString {
                                        append(row.medicine.dose)
                                        if (food.isNotBlank()) append(" · $food")
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TealMuted,
                                )
                            }
                            StatusBadge(status = row.event.status, l10n = l10n)
                        }
                    }
                }
            }
        }
    }
}
