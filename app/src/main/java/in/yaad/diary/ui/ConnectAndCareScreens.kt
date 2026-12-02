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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import `in`.yaad.diary.model.*
import `in`.yaad.diary.ui.theme.*
import `in`.yaad.diary.viewmodel.JeevanSwarUiState

@Composable
fun ConnectScreen(
    state: JeevanSwarUiState,
    onSaveInterests: (String) -> Unit,
    onListen: ((String) -> Unit) -> Unit,
    onRequestConnection: (String, String) -> Unit,
    onAcceptDemo: (String) -> Unit,
    onBlockProfile: (String) -> Unit,
    onAddActivityToPlanner: (String) -> Unit,
) {
    val l10n = state.l10n
    val db = state.activeData
    var interests by remember(db.settings.interests) { mutableStateOf(db.settings.interests) }

    val tokens = interests.lowercase().split(Regex("[,\\s]+")).filter { it.isNotBlank() }
    fun rank(item: DemoListing): Int =
        if (tokens.any { (item.name + " " + item.detail).lowercase().contains(it) }) 0 else 1

    val blocked = db.settings.blockedProfiles
    val people = DEMO_PEOPLE.filterNot { it.name in blocked }.sortedBy(::rank)
    val joined = db.life.connections

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = TealMuted, modifier = Modifier.size(16.dp))
                Text(l10n.formatDate(state.effectiveNow), style = MaterialTheme.typography.bodyMedium, color = TealMuted)
            }
            Text(
                text = l10n.t("साथी", "Connect", "सोबत", "தொடர்பு"),
                style = MaterialTheme.typography.displaySmall,
                color = TealInk,
            )
        }

        // My Interests
        LifeCard(title = l10n.t("मेरी रुचियाँ", "My interests"), icon = Icons.Outlined.FavoriteBorder) {
            OutlinedTextField(
                value = interests,
                onValueChange = { interests = it },
                label = { Text(l10n.t("आपको क्या पसंद है?", "What do you enjoy?")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("connect_interests_input"),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                JeevanSecondaryButton(
                    text = l10n.t("बोलें", "Speak"),
                    icon = Icons.Outlined.Mic,
                    onClick = { onListen { interests = it } },
                    modifier = Modifier.weight(1f),
                )
                JeevanPrimaryButton(
                    text = l10n.t("सहेजें", "Save interests"),
                    onClick = { onSaveInterests(interests.trim()) },
                    modifier = Modifier.weight(1f).testTag("connect_save_interests"),
                )
            }
        }

        // Groups and Activities
        DemoListingCard(
            title = l10n.t("समूह और गतिविधियाँ", "Groups and activities"),
            items = DEMO_GROUPS,
            category = "group",
            joined = joined,
            l10n = l10n,
            onRequest = onRequestConnection,
            onAcceptDemo = onAcceptDemo,
            onAddToPlanner = onAddActivityToPlanner,
            onBlock = null,
        )

        // Find a Companion
        DemoListingCard(
            title = l10n.t("साथी खोजें", "Find a companion"),
            items = people,
            category = "person",
            joined = joined,
            l10n = l10n,
            onRequest = onRequestConnection,
            onAcceptDemo = onAcceptDemo,
            onAddToPlanner = onAddActivityToPlanner,
            onBlock = onBlockProfile,
        )
    }
}

@Composable
private fun DemoListingCard(
    title: String,
    items: List<DemoListing>,
    category: String,
    joined: List<ConnectionEntry>,
    l10n: L10n,
    onRequest: (String, String) -> Unit,
    onAcceptDemo: (String) -> Unit,
    onAddToPlanner: (String) -> Unit,
    onBlock: ((String) -> Unit)?,
) {
    LifeCard(title = title, icon = Icons.Outlined.Groups) {
        Text(
            text = l10n.t("डेमो · उदाहरण प्रोफ़ाइल", "Demo · Sample listings"),
            style = MaterialTheme.typography.bodyMedium,
            color = TealMuted,
        )
        items.forEach { item ->
            HorizontalDivider(color = SageBorder, modifier = Modifier.padding(vertical = 10.dp))
            val existing = joined.find { it.name == item.name }
            var showOptions by remember(item.name) { mutableStateOf(false) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium, color = TealInk)
                Text(item.detail, style = MaterialTheme.typography.bodyMedium, color = TealMuted)
                when {
                    existing?.status == "accepted" -> {
                        JeevanPrimaryButton(
                            text = l10n.t("प्लान में जोड़ें", "Add to planner"),
                            icon = Icons.Outlined.CalendarMonth,
                            onClick = { onAddToPlanner(item.name) },
                        )
                    }
                    existing != null -> {
                        JeevanSecondaryButton(
                            text = l10n.t("डेमो स्वीकृति दिखाएँ", "Simulate acceptance"),
                            onClick = { onAcceptDemo(existing.id) },
                        )
                    }
                    else -> {
                        JeevanSecondaryButton(
                            text = if (category == "group") {
                                l10n.t("जुड़ने का डेमो अनुरोध", "Demo join request")
                            } else {
                                l10n.t("साथी के लिए डेमो अनुरोध", "Demo connection request")
                            },
                            onClick = { onRequest(item.name, category) },
                        )
                    }
                }
                if (onBlock != null) {
                    TextButton(
                        onClick = { showOptions = !showOptions },
                        contentPadding = PaddingValues(horizontal = 4.dp),
                    ) {
                        Text(
                            l10n.t("प्रोफ़ाइल विकल्प", "Profile options"),
                            color = TealMuted,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (showOptions) {
                        JeevanSecondaryButton(
                            text = l10n.t("इस डेमो प्रोफ़ाइल को ब्लॉक करें", "Block this demo profile"),
                            onClick = { onBlock(item.name) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CareScreen(
    state: JeevanSwarUiState,
    locationUrl: String?,
    locationStatus: String,
    onDial: (String) -> Unit,
    onSaveContact: (String) -> Unit,
    onOpenFamilyDashboard: () -> Unit,
    onAddHelpRequest: (String, String) -> Unit,
    onResolveHelp: (String) -> Unit,
    onOpenWhatsApp: (String, String) -> Unit,
    onRequestLocationPreview: () -> Unit,
    onClearLocationPreview: () -> Unit,
    onListen: ((String) -> Unit) -> Unit,
) {
    val l10n = state.l10n
    val db = state.activeData
    val savedPhone = db.settings.contact

    var contactInput by remember(savedPhone) { mutableStateOf(savedPhone) }
    val digits = contactInput.replace(Regex("\\D"), "")
    val contactValid = digits.length <= 15 && (digits.isEmpty() || digits.length >= 10)

    var helpText by remember { mutableStateOf("") }
    var helpCategory by remember { mutableStateOf("help") }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = TealMuted, modifier = Modifier.size(16.dp))
                Text(l10n.formatDate(state.effectiveNow), style = MaterialTheme.typography.bodyMedium, color = TealMuted)
            }
            Text(
                text = l10n.t("सहायता", "Care", "मदत", "பராமரிப்பு"),
                style = MaterialTheme.typography.displaySmall,
                color = TealInk,
            )
        }

        // Emergency Help Card (warm coral tint)
        LifeCard(
            title = l10n.t("आपातकालीन मदद", "Emergency help"),
            icon = Icons.Outlined.PhoneInTalk,
            containerColor = CareFirstCardBg,
            borderColor = CareFirstCardBorder,
            iconBg = Color(0xFFF6D9CE),
            iconTint = SosRed,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                JeevanPrimaryButton(
                    text = l10n.t("112 डायल करें", "Dial 112 · India"),
                    icon = Icons.Outlined.Call,
                    containerColor = SosRed,
                    onClick = { onDial("112") },
                    modifier = Modifier.weight(1f).testTag("care_sos_112_button"),
                )
                JeevanSecondaryButton(
                    text = l10n.t("परिवार को कॉल", "Call family"),
                    enabled = savedPhone.isNotBlank(),
                    onClick = { onDial("+$savedPhone") },
                    modifier = Modifier.weight(1f).testTag("care_call_family_button"),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = l10n.t(
                    "कॉल फ़ोन के डायलर में खुलेगी। सहायता ऑपरेटर से माँगें।",
                    "The phone dialer opens. Request medical assistance from the operator.",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = TealMuted,
            )
        }

        // Trusted Contact Card
        LifeCard(title = l10n.t("विश्वसनीय संपर्क", "Trusted contact"), icon = Icons.Outlined.PeopleOutline) {
            OutlinedTextField(
                value = contactInput,
                onValueChange = { contactInput = it },
                label = { Text(l10n.t("WhatsApp नंबर", "WhatsApp number")) },
                placeholder = { Text("+91 98765 43210") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth().testTag("care_contact_input"),
            )
            Spacer(Modifier.height(10.dp))
            JeevanPrimaryButton(
                text = l10n.t("संपर्क सहेजें", "Save contact"),
                enabled = contactValid,
                onClick = {
                    val normalized = if (digits.length == 10) "91$digits" else digits
                    onSaveContact(normalized)
                },
                modifier = Modifier.fillMaxWidth().testTag("care_save_contact_button"),
            )
            Spacer(Modifier.height(10.dp))
            JeevanSecondaryButton(
                text = l10n.t("परिवार का डैशबोर्ड", "Family dashboard"),
                onClick = onOpenFamilyDashboard,
                modifier = Modifier.fillMaxWidth().testTag("care_family_dashboard_button"),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = l10n.t("यह डैशबोर्ड इसी फ़ोन पर है।", "The dashboard is on this device."),
                style = MaterialTheme.typography.bodyMedium,
                color = TealMuted,
            )
        }

        // Refill and Help Requests Card
        LifeCard(title = l10n.t("सहायता अनुरोध", "Refill and help requests"), icon = Icons.Outlined.VolunteerActivism) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = helpCategory == "help",
                    onClick = { helpCategory = "help" },
                    label = { Text(l10n.t("मदद", "Help")) },
                )
                FilterChip(
                    selected = helpCategory == "refill",
                    onClick = { helpCategory = "refill" },
                    label = { Text(l10n.t("रिफ़िल", "Refill")) },
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = helpText,
                onValueChange = { helpText = it },
                label = { Text(l10n.t("क्या चाहिए?", "What do you need?")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("care_help_input"),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                JeevanSecondaryButton(
                    text = l10n.t("बोलें", "Speak"),
                    icon = Icons.Outlined.Mic,
                    onClick = { onListen { helpText = it } },
                    modifier = Modifier.weight(1f),
                )
                JeevanPrimaryButton(
                    text = l10n.t("अनुरोध सहेजें", "Save request"),
                    enabled = helpText.trim().isNotEmpty(),
                    onClick = {
                        onAddHelpRequest(helpText.trim(), helpCategory)
                        helpText = ""
                    },
                    modifier = Modifier.weight(1f).testTag("care_save_help_button"),
                )
            }

            db.life.help.reversed().forEach { req ->
                HorizontalDivider(color = SageBorder, modifier = Modifier.padding(vertical = 10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(req.text, style = MaterialTheme.typography.titleMedium, color = TealInk)
                    val statusLabel = when {
                        req.done -> l10n.t("पूरी हुई", "Resolved")
                        req.accepted -> l10n.t("परिवार ने स्वीकार किया", "Accepted by family")
                        else -> l10n.t("खुला अनुरोध", "Open request")
                    }
                    Text(statusLabel, style = MaterialTheme.typography.bodyMedium, color = TealMuted)
                    if (!req.done) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            JeevanSecondaryButton(
                                text = "WhatsApp",
                                enabled = savedPhone.isNotBlank(),
                                onClick = { onOpenWhatsApp(savedPhone, req.text) },
                                modifier = Modifier.weight(1f),
                            )
                            JeevanSecondaryButton(
                                text = l10n.t("समाधान हुआ", "Mark resolved"),
                                icon = Icons.Outlined.Check,
                                onClick = { onResolveHelp(req.id) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Share Location Card
        LifeCard(title = l10n.t("स्थान साझा करें", "Share location"), icon = Icons.Outlined.LocationOn) {
            JeevanSecondaryButton(
                text = l10n.t("एक बार का स्थान देखें", "Preview current location"),
                enabled = savedPhone.isNotBlank(),
                onClick = onRequestLocationPreview,
                modifier = Modifier.fillMaxWidth().testTag("care_preview_location_button"),
            )
            if (locationStatus.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(locationStatus, style = MaterialTheme.typography.bodyMedium, color = TealInk)
            }
            if (locationUrl != null) {
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(InsetBg)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        l10n.t("वर्तमान स्थान भेजें?", "Share this location with your trusted contact?"),
                        style = MaterialTheme.typography.titleMedium,
                        color = TealInk,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        JeevanPrimaryButton(
                            text = l10n.t("WhatsApp खोलें", "Open WhatsApp"),
                            onClick = { onOpenWhatsApp(savedPhone, locationUrl) },
                            modifier = Modifier.weight(1f),
                        )
                        JeevanSecondaryButton(
                            text = l10n.t("रद्द करें", "Cancel"),
                            onClick = onClearLocationPreview,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = l10n.t(
                    "लाइव स्थान साझा करने के लिए WhatsApp में Location चुनें। वहीं से साझा करना बंद करें।",
                    "For live sharing, open the chat and choose Location → Share live location. You can stop sharing in that chat.",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = TealMuted,
            )
            Spacer(Modifier.height(8.dp))
            JeevanSecondaryButton(
                text = l10n.t("लाइव स्थान के लिए चैट खोलें", "Open chat for live location"),
                enabled = savedPhone.isNotBlank(),
                onClick = { onOpenWhatsApp(savedPhone, "") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
