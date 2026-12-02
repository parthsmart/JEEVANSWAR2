package `in`.yaad.diary.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.yaad.diary.R
import `in`.yaad.diary.model.*
import `in`.yaad.diary.ui.theme.*
import `in`.yaad.diary.viewmodel.AppTab

@Composable
fun MastheadBar(
    lang: AppLang,
    isFamilyMode: Boolean,
    onBrandClick: () -> Unit,
    onSelectElder: () -> Unit,
    onSelectFamily: () -> Unit,
    onSelectLang: (AppLang) -> Unit,
    onSettingsClick: () -> Unit,
) {
    val l10n = L10n(lang)
    var langMenuOpen by remember { mutableStateOf(false) }

    Surface(
        color = MastSurface,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onBrandClick)
                        .padding(vertical = 4.dp, horizontal = 4.dp)
                        .testTag("brand_logo_button"),
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_jeevanswar_logo),
                        contentDescription = stringResource(R.string.cd_app_logo),
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp)),
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        fontFamily = LoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 23.sp,
                        letterSpacing = (-0.8).sp,
                        color = TealPrimary,
                        maxLines = 1,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Compact Elder / Family mode switch pill
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFF3F5ED))
                            .border(1.dp, SageBorder, RoundedCornerShape(12.dp))
                            .padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ModeChip(
                            label = l10n.t("बुज़ुर्ग", "Elder", "ज्येष्ठ", "மூத்த"),
                            selected = !isFamilyMode,
                            onClick = onSelectElder,
                            tag = "mode_elder_button",
                        )
                        ModeChip(
                            label = l10n.t("परिवार", "Family", "कुटुंब", "குடும்ப"),
                            selected = isFamilyMode,
                            onClick = onSelectFamily,
                            tag = "mode_family_button",
                        )
                    }

                    Box {
                        TextButton(
                            onClick = { langMenuOpen = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("language_selector_button"),
                        ) {
                            Text(
                                text = lang.label,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TealInk,
                                maxLines = 1,
                            )
                            Icon(
                                Icons.Outlined.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = TealInk,
                            )
                        }
                        DropdownMenu(
                            expanded = langMenuOpen,
                            onDismissRequest = { langMenuOpen = false },
                        ) {
                            AppLang.entries.forEach { entry ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            entry.label,
                                            fontWeight = if (entry == lang) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    onClick = {
                                        langMenuOpen = false
                                        onSelectLang(entry)
                                    },
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onSettingsClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_shortcut_button"),
                    ) {
                        Icon(
                            Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.cd_settings),
                            tint = TealPrimary,
                        )
                    }
                }
            }
            HorizontalDivider(color = SageBorder, thickness = 1.dp)
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) TealPrimary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else TealInk,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
fun JeevanSwarBottomBar(
    activeTab: AppTab,
    l10n: L10n,
    onSelectTab: (AppTab) -> Unit,
    onSpeakClick: () -> Unit,
) {
    Surface(
        color = IvorySurface,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            HorizontalDivider(color = SageBorder, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavItemButton(
                    icon = Icons.Outlined.Home,
                    label = l10n.t("आज", "Today", "आज", "இன்று"),
                    selected = activeTab == AppTab.TODAY,
                    highlighted = false,
                    onClick = { onSelectTab(AppTab.TODAY) },
                    modifier = Modifier.weight(1f).testTag("nav_today"),
                )
                NavItemButton(
                    icon = Icons.Outlined.FavoriteBorder,
                    label = l10n.t("सेहत", "Health", "आरोग्य", "உடல்"),
                    selected = activeTab == AppTab.HEALTH || activeTab == AppTab.MEDS,
                    highlighted = false,
                    onClick = { onSelectTab(AppTab.HEALTH) },
                    modifier = Modifier.weight(1f).testTag("nav_health"),
                )
                NavItemButton(
                    icon = Icons.Outlined.Mic,
                    label = l10n.t("बोलें", "Speak", "बोला", "பேசு"),
                    selected = false,
                    highlighted = true,
                    onClick = onSpeakClick,
                    modifier = Modifier.weight(1f).testTag("nav_speak"),
                )
                NavItemButton(
                    icon = Icons.Outlined.Groups,
                    label = l10n.t("साथी", "Connect", "सोबत", "தொடர்பு"),
                    selected = activeTab == AppTab.CONNECT,
                    highlighted = false,
                    onClick = { onSelectTab(AppTab.CONNECT) },
                    modifier = Modifier.weight(1f).testTag("nav_connect"),
                )
                NavItemButton(
                    icon = Icons.Outlined.HealthAndSafety,
                    label = l10n.t("सहायता", "Care", "मदत", "பராமரி"),
                    selected = activeTab == AppTab.CARE,
                    highlighted = false,
                    onClick = { onSelectTab(AppTab.CARE) },
                    modifier = Modifier.weight(1f).testTag("nav_care"),
                )
            }
        }
    }
}

@Composable
private fun NavItemButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = when {
        highlighted -> TealPrimary
        selected -> NavActiveBg
        else -> Color.Transparent
    }
    val fg = when {
        highlighted -> Color.White
        selected -> TealPrimary
        else -> NavInactiveInk
    }
    Column(
        modifier = modifier
            .padding(horizontal = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = 52.dp)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = if (selected || highlighted) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun StatusBadge(status: String, l10n: L10n) {
    val (bg, fg, icon) = when (status) {
        "taken" -> Triple(StatusTakenBg, StatusTakenInk, Icons.Outlined.Check)
        "snoozed" -> Triple(StatusSnoozedBg, StatusSnoozedInk, Icons.Outlined.Alarm)
        "missed" -> Triple(StatusMissedBg, StatusMissedInk, Icons.Outlined.RemoveCircleOutline)
        "unknown" -> Triple(StatusMissedBg, StatusMissedInk, Icons.Outlined.HelpOutline)
        else -> Triple(StatusPendingBg, StatusPendingInk, Icons.Outlined.Schedule)
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(30.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
        Text(
            text = l10n.status(status),
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
fun LifeCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    containerColor: Color = IvorySurface,
    borderColor: Color = SageBorder,
    iconBg: Color = SoftSageSurface,
    iconTint: Color = TealPrimary,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(iconBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TealInk,
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider(
                color = Color(0xFFDFE6D9),
                modifier = Modifier.padding(vertical = 12.dp),
            )
            content()
        }
    }
}

@Composable
fun RefillAlertCard(
    medicine: Medicine,
    l10n: L10n,
    onWhatsApp: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = RefillBg,
        border = BorderStroke(1.dp, SageBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = "${l10n.t("रिफ़िल चाहिए", "Refill needed", "रिफिल हवे", "மீண்டும் வாங்க")} · ${medicine.name}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TealInk,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${medicine.stock ?: 0} ${l10n.t("गोलियाँ बाकी", "tablets left", "गोळ्या बाकी", "மாத்திரைகள் மீதி")}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TealMuted,
                )
            }
            OutlinedButton(
                onClick = onWhatsApp,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SageBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = IvorySurface,
                    contentColor = TealPrimary,
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("refill_whatsapp_${medicine.id}"),
            ) {
                Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("WhatsApp", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun DisclaimerBanner(onDismiss: () -> Unit) {
    Surface(
        color = Color(0xFFEDF1E7),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SageBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = TealPrimary, modifier = Modifier.size(20.dp))
            Text(
                text = DISCLAIMER_TEXT,
                style = MaterialTheme.typography.bodyMedium,
                color = TealInk,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp).testTag("dismiss_disclaimer_button"),
            ) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_dismiss_disclaimer),
                    tint = TealInk,
                )
            }
        }
    }
}

@Composable
fun DemoModeBanner(
    clockLabel: String,
    l10n: L10n,
    onExitDemo: () -> Unit,
) {
    Surface(
        color = DemoStripBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ApricotBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Science, contentDescription = null, tint = ApricotInk, modifier = Modifier.size(20.dp))
                Text(
                    text = "Demo · $clockLabel",
                    style = MaterialTheme.typography.titleMedium,
                    color = ApricotInk,
                )
            }
            OutlinedButton(
                onClick = onExitDemo,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = IvorySurface, contentColor = TealPrimary),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("exit_demo_button"),
            ) {
                Text(l10n.t("डेमो बंद करें", "Exit demo", "डेमो बंद करा", "வெளியேறு"))
            }
        }
    }
}

@Composable
fun DisclaimerFooter() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = TealMuted, modifier = Modifier.size(18.dp))
        Text(
            text = DISCLAIMER_TEXT,
            style = MaterialTheme.typography.bodyMedium,
            color = TealMuted,
        )
    }
}

@Composable
fun JeevanPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    containerColor: Color = TealPrimary,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = Color.White,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier.defaultMinSize(minHeight = 52.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun JeevanSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SageBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = IvorySurface,
            contentColor = TealPrimary,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = modifier.defaultMinSize(minHeight = 52.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
