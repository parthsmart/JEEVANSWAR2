package `in`.yaad.diary.ui

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import `in`.yaad.diary.R
import `in`.yaad.diary.data.LoadedPhoto
import `in`.yaad.diary.data.OcrAndGeminiService
import `in`.yaad.diary.model.*
import `in`.yaad.diary.ui.theme.*
import `in`.yaad.diary.viewmodel.JeevanSwarUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun PrescriptionDialog(
    state: JeevanSwarUiState,
    initialMedicine: Medicine?,
    ocrService: OcrAndGeminiService,
    pickedPhotoUri: Uri?,
    onClearPickedPhoto: () -> Unit,
    onPickPhoto: () -> Unit,
    onTakePhoto: () -> Unit,
    onListen: ((String) -> Unit) -> Unit,
    onSpeak: (String) -> Unit,
    onSaveDrafts: (List<MedicineDraft>) -> Unit,
    onSaveArchive: (String, List<MedicineDraft>, String) -> Unit,
    onToggleAutoVision: () -> Unit,
    onClose: () -> Unit,
) {
    val l10n = state.l10n
    val db = state.activeData
    val scope = rememberCoroutineScope()

    var demoMode by remember { mutableStateOf(false) }
    var items by remember(initialMedicine?.id) {
        mutableStateOf(
            if (initialMedicine != null) {
                listOf(
                    MedicineDraft(
                        id = initialMedicine.id,
                        name = initialMedicine.name,
                        dose = initialMedicine.dose,
                        timesPerDay = initialMedicine.timesPerDay.takeIf { it > 0 }?.toString().orEmpty(),
                        times = db.schedules.filter { it.medicineId == initialMedicine.id }.map { it.time },
                        food = initialMedicine.food,
                        days = initialMedicine.days?.toString().orEmpty(),
                        purpose = initialMedicine.purpose,
                        stock = initialMedicine.stock?.toString().orEmpty(),
                        start = initialMedicine.start,
                    )
                )
            } else emptyList()
        )
    }
    var sourceText by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<LoadedPhoto?>(null) }
    var scanned by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }
    var archiveOnly by remember { mutableStateOf(false) }
    var historicalDate by remember { mutableStateOf("") }
    var showPhotoPreview by remember { mutableStateOf(true) }
    var scanJob by remember { mutableStateOf<Job?>(null) }

    fun summaryOf(drafts: List<MedicineDraft>): String {
        return drafts.joinToString(". ") { m ->
            listOf(
                m.name,
                m.dose,
                m.times.joinToString(", ") { DiaryEngine.formatTime12h(it) },
                l10n.food(m.food),
                if (m.days.isNotBlank()) "${m.days} ${l10n.t("दिन", "days", "दिवस", "நாட்கள்")}" else "",
            ).filter { it.isNotBlank() }.joinToString(", ")
        }
    }

    fun runExtract(cloud: Boolean = false) {
        if (busy) return
        scanJob?.cancel()
        scanJob = scope.launch {
            busy = true
            errorMsg = ""
            try {
                if (cloud || (photo != null && !scanned && db.settings.autoVision && state.geminiEndpoint.isNotBlank())) {
                    val found = ocrService.extractWithGemini(
                        endpoint = state.geminiEndpoint,
                        lang = state.lang,
                        text = sourceText,
                        photoBase64 = photo?.base64Jpeg,
                        date = state.todayDate,
                    )
                    if (found != null) {
                        archiveOnly = found.any { it.times.isEmpty() }
                        items = found
                        onSpeak(summaryOf(found))
                    } else {
                        errorMsg = l10n.t(
                            "Gemini सर्वर उपलब्ध नहीं है या पर्ची पढ़ नहीं पाया। फ़ोन पर पढ़ें या टेक्स्ट भरें।",
                            "Gemini could not read this prescription. Use the on-device reader or type the text.",
                            "Gemini उपलब्ध नाही. फोनवर वाचा किंवा लिहा.",
                            "Gemini கிடைக்கவில்லை. சாதனத்தில் படிக்கவும் அல்லது எழுதவும்.",
                        )
                    }
                } else if (photo != null && !scanned) {
                    val recognized = ocrService.recognizeTextOnDevice(photo!!.bitmap, state.lang)
                    if (recognized.length < 3) {
                        errorMsg = l10n.t(
                            "लिखावट साफ़ नहीं पढ़ी गई। एक पन्ने की सीधी, रोशनी में फ़ोटो लें, या दवा का नाम लिखें।",
                            "Text unclear. Retake one page in good light, or type the medicine details.",
                            "मजकूर अस्पष्ट आहे. उजेडात एका पानाचा फोटो घ्या किंवा तपशील लिहा.",
                            "எழுத்து தெளிவில்லை. வெளிச்சத்தில் படம் எடுக்கவும் அல்லது விவரங்களை எழுதவும்.",
                        )
                    } else {
                        sourceText = listOf(sourceText.trim(), recognized).filter { it.isNotBlank() }.joinToString("\n")
                        val printed = DiaryEngine.localDrafts(recognized, state.todayDate)
                        val liquids = DiaryEngine.liquidDrafts(recognized, state.todayDate)
                        val liquidDirs = liquids.map { it.directions }.toSet()
                        val otherText = recognized.lines().filterNot { it.trim() in liquidDirs }.joinToString("\n")
                        val found = if (liquids.isNotEmpty()) {
                            liquids + DiaryEngine.localDrafts(otherText, state.todayDate)
                        } else printed
                        archiveOnly = liquids.isNotEmpty() || printed.isEmpty() || found.any { it.times.isEmpty() }
                        val reviewed = found.ifEmpty { listOf(MedicineDraft(directions = recognized, start = state.todayDate)) }
                        items = reviewed
                        scanned = true
                        onSpeak(summaryOf(reviewed))
                        errorMsg = l10n.t(
                            "फ़ोटो से मिलाकर नीचे का टेक्स्ट जाँचें। गलत अक्षर और संख्या सुधारें।",
                            "Check the text against the photo, especially names and numbers.",
                            "फोटोशी मजकूर जुळवा. नाव आणि अंक तपासा.",
                            "படத்துடன் உரையை ஒப்பிட்டு பெயர், எண்களைச் சரிபார்க்கவும்.",
                        )
                    }
                } else {
                    val candidates = DiaryEngine.localDrafts(sourceText, state.todayDate)
                    val reviewed = candidates.ifEmpty { listOf(MedicineDraft(directions = sourceText, start = state.todayDate)) }
                    items = reviewed
                    onSpeak(summaryOf(reviewed))
                    if (candidates.isEmpty()) {
                        errorMsg = l10n.t(
                            "दवा का विवरण साफ़ नहीं मिला। मूल टेक्स्ट देखकर कार्ड भरें।",
                            "Details unclear. Fill the card using the original text.",
                            "मूळ मजकूर पाहून कार्ड भरा.",
                            "அசல் உரையைப் பார்த்து விவரங்களை நிரப்பவும்.",
                        )
                    }
                }
            } catch (_: CancellationException) {
                // Cancelled cleanly
            } catch (_: Exception) {
                errorMsg = l10n.t(
                    "लिखावट साफ़ नहीं पढ़ी गई। कृपया दवा का विवरण लिखें।",
                    "Text unclear. Please type the medicine details.",
                )
            } finally {
                busy = false
            }
        }
    }

    // Handle photo URI returned by Photo Picker or Camera
    LaunchedEffect(pickedPhotoUri) {
        if (pickedPhotoUri != null) {
            onClearPickedPhoto()
            busy = true
            errorMsg = ""
            scanned = false
            val loaded = ocrService.loadPhotoFromUri(pickedPhotoUri)
            busy = false
            when {
                loaded == null -> {
                    photo = null
                    errorMsg = l10n.t(
                        "फ़ोटो नहीं खुली। दूसरी फ़ोटो चुनें।",
                        "Could not open photo. Choose another.",
                    )
                }
                loaded.isDemoSample -> {
                    demoMode = true
                }
                else -> {
                    photo = loaded
                    runExtract(cloud = false)
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.9f),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFFFAFAF4),
            border = BorderStroke(1.dp, SageBorder),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Modal Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = when {
                            demoMode -> l10n.t("डेमो पर्ची", "Demo prescription", "प्रात्यक्षिक चिठ्ठी", "மாதிரி மருந்துச் சீட்டு")
                            items.isNotEmpty() -> l10n.t("पर्ची जाँचें", "Review prescription", "चिठ्ठी तपासा", "மருந்துச் சீட்டைச் சரிபார்")
                            else -> l10n.t("पर्ची जोड़ें", "Add prescription", "चिठ्ठी जोडा", "மருந்துச் சீட்டு சேர்")
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = TealInk,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp).testTag("rx_close_button"),
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cd_close_dialog), tint = TealPrimary)
                    }
                }
                HorizontalDivider(color = SageBorder)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (demoMode) {
                        DemoPrescriptionContent(
                            l10n = l10n,
                            onSpeak = onSpeak,
                            onDone = onClose,
                        )
                    } else {
                        // 3-step progress bar
                        val activeStep = when {
                            items.isNotEmpty() -> 2
                            scanned -> 1
                            else -> 0
                        }
                        val stepLabels = listOf(
                            l10n.t("पर्ची", "Prescription", "चिठ्ठी", "சீட்டு"),
                            l10n.t("टेक्स्ट जाँचें", "Check text", "मजकूर तपासा", "உரை"),
                            l10n.t("पुष्टि", "Confirm", "पुष्टी", "உறுதி"),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            stepLabels.forEachIndexed { idx, label ->
                                Column(modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .background(if (idx == activeStep) TealPrimary else SageBorder)
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = label,
                                        fontSize = 13.sp,
                                        fontWeight = if (idx == activeStep) FontWeight.Bold else FontWeight.Normal,
                                        color = if (idx == activeStep) TealPrimary else TealMuted,
                                    )
                                }
                            }
                        }

                        // Scanning status
                        if (photo != null && !scanned && items.isEmpty()) {
                            if (busy) {
                                Surface(
                                    color = Color(0xFFE7F1E9),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(28.dp), color = TealPrimary)
                                        Text(
                                            text = l10n.t("पर्ची पढ़ रहे हैं…", "Reading prescription…", "चिठ्ठी वाचत आहे…", "சீட்டைப் படிக்கிறது…"),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TealInk,
                                            modifier = Modifier.weight(1f),
                                        )
                                        JeevanSecondaryButton(
                                            text = l10n.t("रोकें", "Cancel"),
                                            onClick = {
                                                scanJob?.cancel()
                                                busy = false
                                            },
                                        )
                                    }
                                }
                            } else {
                                JeevanPrimaryButton(
                                    text = l10n.t("फिर से पढ़ें", "Retry scan"),
                                    icon = Icons.Outlined.Description,
                                    onClick = { runExtract(cloud = false) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        // Original photo preview + rotate / remove
                        if (photo != null) {
                            Surface(
                                color = Color(0xFFEEF1E8),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { showPhotoPreview = !showPhotoPreview }) {
                                        Text(
                                            l10n.t("मूल फ़ोटो देखें", "View original photo"),
                                            color = TealPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    if (showPhotoPreview) {
                                        Image(
                                            bitmap = photo!!.bitmap.asImageBitmap(),
                                            contentDescription = "Prescription photo",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 220.dp)
                                                .clip(RoundedCornerShape(12.dp)),
                                        )
                                        if (items.isEmpty()) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                JeevanSecondaryButton(
                                                    text = "↻ " + l10n.t("घुमाएँ", "Rotate"),
                                                    enabled = !busy,
                                                    onClick = {
                                                        scope.launch {
                                                            busy = true
                                                            photo = ocrService.rotate90(photo!!)
                                                            scanned = false
                                                            busy = false
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                )
                                                JeevanSecondaryButton(
                                                    text = l10n.t("हटाएँ", "Remove"),
                                                    enabled = !busy,
                                                    onClick = {
                                                        photo = null
                                                        scanned = false
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (items.isEmpty()) {
                            // Step 1: Capture / Demo / Text input
                            JeevanSecondaryButton(
                                text = l10n.t("डेमो पर्ची खोलें", "Open demo prescription", "प्रात्यक्षिक चिठ्ठी उघडा", "மாதிரி மருந்துச் சீட்டு"),
                                icon = Icons.Outlined.Description,
                                enabled = !busy,
                                onClick = { demoMode = true },
                                modifier = Modifier.fillMaxWidth().testTag("rx_open_demo_button"),
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                JeevanSecondaryButton(
                                    text = l10n.t("बोलें", "Speak"),
                                    icon = Icons.Outlined.Mic,
                                    enabled = !busy,
                                    onClick = { onListen { sourceText = it } },
                                    modifier = Modifier.weight(1f),
                                )
                                JeevanPrimaryButton(
                                    text = l10n.t("फ़ोटो चुनें", "Gallery"),
                                    icon = Icons.Outlined.PhotoLibrary,
                                    enabled = !busy,
                                    onClick = onPickPhoto,
                                    modifier = Modifier.weight(1f).testTag("rx_pick_photo_button"),
                                )
                                JeevanSecondaryButton(
                                    text = l10n.t("फ़ोटो लें", "Camera"),
                                    icon = Icons.Outlined.PhotoCamera,
                                    enabled = !busy,
                                    onClick = onTakePhoto,
                                    modifier = Modifier.weight(1f).testTag("rx_take_photo_button"),
                                )
                            }

                            OutlinedTextField(
                                value = sourceText,
                                onValueChange = { sourceText = it },
                                label = { Text(l10n.t("डॉक्टर की पर्ची बोलें या लिखें", "Speak or type the prescription")) },
                                placeholder = { Text(l10n.t("दवा का नाम, खुराक और समय…", "Medicine name, dose and time…")) },
                                minLines = 3,
                                modifier = Modifier.fillMaxWidth().testTag("rx_source_text_input"),
                            )

                            if (photo == null || scanned) {
                                JeevanPrimaryButton(
                                    text = l10n.t("विवरण जाँचें", "Review details", "तपशील तपासा", "விவரங்களைச் சரிபார்"),
                                    icon = Icons.Outlined.Description,
                                    enabled = !busy && sourceText.isNotBlank(),
                                    onClick = { runExtract(cloud = false) },
                                    modifier = Modifier.fillMaxWidth().testTag("rx_review_details_button"),
                                )
                            }

                            if (state.geminiEndpoint.isNotBlank()) {
                                Surface(
                                    color = InsetBg,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            l10n.t("Gemini से पढ़वाएँ", "Read with Gemini"),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TealInk,
                                        )
                                        JeevanSecondaryButton(
                                            text = if (db.settings.autoVision) "Automatic Gemini reading: ON" else "Automatic Gemini reading: OFF",
                                            onClick = onToggleAutoVision,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        JeevanSecondaryButton(
                                            text = "Read with Gemini server",
                                            enabled = !busy && (sourceText.isNotBlank() || photo != null),
                                            onClick = { runExtract(cloud = true) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }

                            JeevanSecondaryButton(
                                text = l10n.t("खुद भरें", "Enter manually", "स्वतः भरा", "கைமுறையாக நிரப்பு"),
                                icon = Icons.Outlined.Keyboard,
                                enabled = !busy,
                                onClick = {
                                    items = listOf(MedicineDraft(start = state.todayDate))
                                    errorMsg = ""
                                },
                                modifier = Modifier.fillMaxWidth().testTag("rx_manual_entry_button"),
                            )
                        } else {
                            // Step 2: Review & Edit Draft Cards
                            if (sourceText.isNotBlank()) {
                                Surface(color = InsetBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(l10n.t("मूल टेक्स्ट", "Source text"), fontWeight = FontWeight.Bold, color = TealInk)
                                        Spacer(Modifier.height(4.dp))
                                        Text(sourceText, style = MaterialTheme.typography.bodyMedium, color = TealMuted)
                                    }
                                }
                            }

                            if (initialMedicine == null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = !archiveOnly,
                                        onClick = { archiveOnly = false },
                                        label = { Text(l10n.t("रिमाइंडर बनाएँ", "Create reminders")) },
                                    )
                                    FilterChip(
                                        selected = archiveOnly,
                                        onClick = { archiveOnly = true },
                                        label = { Text(l10n.t("सिर्फ़ रिकॉर्ड सहेजें", "Save record only")) },
                                    )
                                }
                                if (archiveOnly) {
                                    OutlinedTextField(
                                        value = historicalDate,
                                        onValueChange = { historicalDate = it },
                                        label = { Text("Prescription date (YYYY-MM-DD)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }

                            JeevanSecondaryButton(
                                text = l10n.t("सुनें", "Read aloud", "ऐका", "கேட்கவும்"),
                                icon = Icons.Outlined.VolumeUp,
                                onClick = { onSpeak(summaryOf(items)) },
                                modifier = Modifier.fillMaxWidth(),
                            )

                            items.forEachIndexed { idx, draft ->
                                MedicineDraftCard(
                                    draft = draft,
                                    l10n = l10n,
                                    archiveOnly = archiveOnly,
                                    canRemove = items.size > 1,
                                    onChange = { updated ->
                                        items = items.mapIndexed { i, cur -> if (i == idx) updated else cur }
                                    },
                                    onRemove = {
                                        items = items.filterIndexed { i, _ -> i != idx }
                                    },
                                    onListenCorrection = { words ->
                                        val hits = Regex("subah|सुबह|morning|raat|रात|night|दोपहर|afternoon|शाम|evening", RegexOption.IGNORE_CASE)
                                            .findAll(words)
                                            .map { m ->
                                                when {
                                                    Regex("subah|सुबह|morning", RegexOption.IGNORE_CASE).containsMatchIn(m.value) -> "08:00"
                                                    Regex("raat|रात|night", RegexOption.IGNORE_CASE).containsMatchIn(m.value) -> "21:00"
                                                    Regex("शाम|evening", RegexOption.IGNORE_CASE).containsMatchIn(m.value) -> "18:00"
                                                    else -> "13:00"
                                                }
                                            }.toList()
                                        if (hits.isNotEmpty() && draft.times.size <= 1) {
                                            val updated = draft.copy(times = listOf(hits.last()), timesPerDay = "1")
                                            items = items.mapIndexed { i, cur -> if (i == idx) updated else cur }
                                            onSpeak(summaryOf(listOf(updated)))
                                        } else {
                                            errorMsg = l10n.t("कृपया नीचे बदलाव करें।", "Please edit the fields below.")
                                        }
                                    },
                                    onListen = onListen,
                                )
                            }

                            if (initialMedicine == null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    JeevanSecondaryButton(
                                        text = l10n.t("एक और दवा", "Add medicine"),
                                        icon = Icons.Outlined.Add,
                                        onClick = { items = items + MedicineDraft(start = state.todayDate) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    JeevanSecondaryButton(
                                        text = l10n.t("मूल टेक्स्ट सुधारें", "Edit text"),
                                        onClick = {
                                            items = emptyList()
                                            errorMsg = ""
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            JeevanPrimaryButton(
                                text = l10n.t("पुष्टि करके सहेजें", "Confirm and save", "पुष्टी करून जतन करा", "உறுதி செய்து சேமி"),
                                icon = Icons.Outlined.Check,
                                enabled = !busy,
                                onClick = {
                                    if (archiveOnly && initialMedicine == null) {
                                        if (items.any { it.name.trim().isEmpty() }) {
                                            errorMsg = "Check each medicine name."
                                            return@JeevanPrimaryButton
                                        }
                                        onSaveArchive(historicalDate, items, sourceText)
                                        return@JeevanPrimaryButton
                                    }
                                    val invalid = items.any { m ->
                                        m.name.trim().isEmpty() ||
                                            m.dose.trim().isEmpty() ||
                                            m.times.isEmpty() ||
                                            m.times.any { !Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(it) } ||
                                            m.times.distinct().size != m.times.size ||
                                            (m.timesPerDay.toIntOrNull()?.let { it != m.times.size } ?: false)
                                    }
                                    if (invalid) {
                                        errorMsg = l10n.t(
                                            "नाम, खुराक और हर खुराक का अलग समय (HH:mm) जाँचें।",
                                            "Check name, dose, and a distinct HH:mm time for each daily dose.",
                                        )
                                        return@JeevanPrimaryButton
                                    }
                                    onSaveDrafts(items)
                                },
                                modifier = Modifier.fillMaxWidth().testTag("rx_confirm_save_button"),
                            )
                        }

                        if (errorMsg.isNotBlank()) {
                            Surface(
                                color = Color(0xFFFBEBCF),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = errorMsg,
                                    color = Color(0xFF674524),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DemoPrescriptionContent(
    l10n: L10n,
    onSpeak: (String) -> Unit,
    onDone: () -> Unit,
) {
    var showHandwriting by remember { mutableStateOf(false) }

    Surface(
        color = Color(0xFFE7F1E9),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(TealPrimary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Description, contentDescription = null, tint = Color.White)
            }
            Column {
                Text(
                    l10n.t("पहले से दर्ज उदाहरण", "Prepared sample", "पूर्वनोंद केलेला नमुना", "முன்பதிவு செய்த மாதிரி"),
                    style = MaterialTheme.typography.titleMedium,
                    color = TealInk,
                )
                Text("20 Sep 2022", style = MaterialTheme.typography.bodyMedium, color = TealMuted)
            }
        }
    }

    JeevanSecondaryButton(
        text = l10n.t("मूल लिखावट देखें", "Compare handwriting", "मूळ हस्ताक्षर पहा", "கையெழுத்தை ஒப்பிடு"),
        icon = if (showHandwriting) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
        onClick = { showHandwriting = !showHandwriting },
        modifier = Modifier.fillMaxWidth().testTag("demo_rx_compare_handwriting"),
    )

    if (showHandwriting) {
        Image(
            painter = painterResource(R.drawable.img_sample_handwriting),
            contentDescription = stringResource(R.string.cd_handwriting_sample),
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp)),
        )
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = IvorySurface,
        border = BorderStroke(1.dp, SageBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            DEMO_PRESCRIPTION_ROWS.forEachIndexed { idx, (name, dose, dirs) ->
                if (idx > 0) HorizontalDivider(color = SageBorder)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.titleMedium, color = TealInk)
                        Text(dirs, style = MaterialTheme.typography.bodyMedium, color = TealMuted)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFFE5EEDF))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(dose, fontWeight = FontWeight.Bold, color = Color(0xFF204733))
                    }
                }
            }
        }
    }

    JeevanSecondaryButton(
        text = l10n.t("पर्ची सुनें", "Listen to prescription", "चिठ्ठी ऐका", "சீட்டைக் கேளுங்கள்"),
        icon = Icons.Outlined.VolumeUp,
        onClick = {
            val spoken = DEMO_PRESCRIPTION_ROWS.joinToString(". ") { "${it.first}, ${it.second}, ${it.third}" }
            onSpeak(spoken)
        },
        modifier = Modifier.fillMaxWidth().testTag("demo_rx_listen_button"),
    )

    Text(
        text = l10n.t(
            "अंतिम पंक्ति का अतिरिक्त हस्तलिखित नोट अस्पष्ट है।",
            "The additional handwritten note on the last line is unclear.",
            "शेवटच्या ओळीतील अतिरिक्त हस्तलिखित नोंद अस्पष्ट आहे.",
            "கடைசி வரியின் கூடுதல் கையெழுத்துக் குறிப்பு தெளிவில்லை.",
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = TealMuted,
    )

    JeevanPrimaryButton(
        text = l10n.t("पूरा हुआ", "Done", "पूर्ण", "முடிந்தது"),
        onClick = onDone,
        modifier = Modifier.fillMaxWidth().testTag("demo_rx_done_button"),
    )
}

@Composable
private fun MedicineDraftCard(
    draft: MedicineDraft,
    l10n: L10n,
    archiveOnly: Boolean,
    canRemove: Boolean,
    onChange: (MedicineDraft) -> Unit,
    onRemove: () -> Unit,
    onListenCorrection: (String) -> Unit,
    onListen: ((String) -> Unit) -> Unit,
) {
    var correctionText by remember { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = IvorySurface,
        border = BorderStroke(1.dp, SageBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!archiveOnly && (draft.dose.isBlank() || draft.times.isEmpty())) {
                Surface(color = Color(0xFFFBEBCF), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = l10n.t(
                            "पर्ची देखकर खाली खुराक या रिमाइंडर का समय भरें।",
                            "Check the prescription and fill in the missing dose or reminder time.",
                        ),
                        color = Color(0xFF674524),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Medication, contentDescription = null, tint = TealPrimary)
                Text(
                    draft.name.ifBlank { l10n.t("नई दवा", "New medicine", "नवीन औषध", "புதிய மருந்து") },
                    style = MaterialTheme.typography.titleLarge,
                    color = TealInk,
                    modifier = Modifier.weight(1f),
                )
                if (canRemove) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.cd_remove_item), tint = SosRed)
                    }
                }
            }

            OutlinedTextField(
                value = draft.name,
                onValueChange = { onChange(draft.copy(name = it)) },
                label = { Text(l10n.t("नाम", "Name", "नाव", "பெயர்")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = draft.dose,
                onValueChange = { onChange(draft.copy(dose = it)) },
                label = { Text(l10n.t("खुराक", "Dose", "मात्रा", "அளவு")) },
                placeholder = { Text("5 mg / 1 tablet") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (!archiveOnly) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = draft.days,
                        onValueChange = { onChange(draft.copy(days = it)) },
                        label = { Text(l10n.t("दिन", "Days")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = draft.stock,
                        onValueChange = { onChange(draft.copy(stock = it)) },
                        label = { Text(l10n.t("बची गोलियाँ", "Tablets left")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                // Food chips
                Text(l10n.t("भोजन", "Food instruction"), fontWeight = FontWeight.SemiBold, color = TealInk)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("", "before", "after", "with").forEach { code ->
                        FilterChip(
                            selected = draft.food == code,
                            onClick = { onChange(draft.copy(food = code)) },
                            label = {
                                Text(
                                    if (code.isEmpty()) "—" else l10n.food(code),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                )
                            },
                        )
                    }
                }

                // Reminder times
                Text(l10n.t("याद दिलाने का समय (HH:mm)", "Reminder times (HH:mm)"), fontWeight = FontWeight.SemiBold, color = TealInk)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("08:00" to l10n.slots[0], "13:00" to l10n.slots[1], "18:00" to l10n.slots[2], "21:00" to l10n.slots[3]).forEach { (hhmm, label) ->
                        val active = hhmm in draft.times
                        FilterChip(
                            selected = active,
                            onClick = {
                                val next = if (active) draft.times - hhmm else (draft.times + hhmm).distinct()
                                onChange(draft.copy(times = next, timesPerDay = next.size.takeIf { it > 0 }?.toString().orEmpty()))
                            },
                            label = { Text(label, fontSize = 12.sp) },
                        )
                    }
                }

                draft.times.forEachIndexed { tIdx, tm ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = tm,
                            onValueChange = { nv ->
                                val next = draft.times.mapIndexed { k, v -> if (k == tIdx) nv else v }
                                onChange(draft.copy(times = next, timesPerDay = next.size.toString()))
                            },
                            placeholder = { Text("08:00") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                val next = draft.times.filterIndexed { k, _ -> k != tIdx }
                                onChange(draft.copy(times = next, timesPerDay = next.size.takeIf { it > 0 }?.toString().orEmpty()))
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.cd_remove_item), tint = TealMuted)
                        }
                    }
                }
                JeevanSecondaryButton(
                    text = l10n.t("समय जोड़ें", "Add time"),
                    icon = Icons.Outlined.Add,
                    onClick = {
                        val next = draft.times + "08:00"
                        onChange(draft.copy(times = next, timesPerDay = next.size.toString()))
                    },
                )
            }

            OutlinedTextField(
                value = draft.directions,
                onValueChange = { onChange(draft.copy(directions = it)) },
                label = { Text("Directions as written") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            // Quick voice/text correction
            OutlinedTextField(
                value = correctionText,
                onValueChange = { correctionText = it },
                label = { Text(l10n.t("बदलाव बताएं (जैसे: रात में)", "Correction (e.g., at night)")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                JeevanSecondaryButton(
                    text = l10n.t("बोलें", "Speak"),
                    icon = Icons.Outlined.Mic,
                    onClick = { onListen { words -> onListenCorrection(words) } },
                    modifier = Modifier.weight(1f),
                )
                JeevanSecondaryButton(
                    text = l10n.t("बदलें", "Apply edit"),
                    enabled = correctionText.isNotBlank(),
                    onClick = {
                        onListenCorrection(correctionText)
                        correctionText = ""
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
