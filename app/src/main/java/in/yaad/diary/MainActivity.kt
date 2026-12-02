package `in`.yaad.diary

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import `in`.yaad.diary.model.DiaryEngine
import `in`.yaad.diary.model.PlanEntry
import `in`.yaad.diary.ui.*
import `in`.yaad.diary.ui.theme.CreamBackground
import `in`.yaad.diary.ui.theme.JeevanSwarTheme
import `in`.yaad.diary.viewmodel.ActiveModal
import `in`.yaad.diary.viewmodel.AppTab
import `in`.yaad.diary.viewmodel.JeevanSwarViewModel
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JeevanSwarTheme {
                JeevanSwarApp()
            }
        }
    }
}

@Composable
fun JeevanSwarApp(vm: JeevanSwarViewModel = viewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val l10n = state.l10n
    val scrollState = rememberScrollState()

    // Track pending callbacks for native Android ActivityResult launchers
    var speechCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }

    // Location preview state for Care screen
    var locationUrl by remember { mutableStateOf<String?>(null) }
    var locationStatus by remember { mutableStateOf("") }

    // Android Speech Recognizer launcher
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val words = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spoken = words?.firstOrNull().orEmpty()
        vm.setVoiceStatus("")
        if (spoken.isNotBlank()) {
            speechCallback?.invoke(spoken)
        } else {
            vm.setVoiceStatus(
                l10n.t(
                    "माइक उपलब्ध नहीं है। लिखें या बटन दबाएँ।",
                    "Microphone unavailable. Type or tap a button.",
                    "माइक उपलब्ध नाही. लिहा किंवा बटण दाबा.",
                    "மைக் கிடைக்கவில்லை. எழுதவும் அல்லது பொத்தானை அழுத்தவும்.",
                )
            )
        }
        speechCallback = null
    }

    fun startSpeechRecognition(onResult: (String) -> Unit) {
        vm.stopVoice()
        speechCallback = onResult
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, state.lang.localeTag)
        }
        try {
            vm.setVoiceStatus(l10n.t("सुन रहा है…", "Listening…", "ऐकत आहे…", "கேட்கிறது…"))
            speechLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            speechCallback = null
            vm.setVoiceStatus(
                l10n.t(
                    "माइक उपलब्ध नहीं है। लिखें या बटन दबाएँ।",
                    "Microphone unavailable. Type or tap a button.",
                )
            )
        }
    }

    // Zero-permission Android Photo Picker (Google Play compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedPhotoUri = uri
        }
    }

    // Camera capture via FileProvider
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && pendingCaptureUri != null) {
            pickedPhotoUri = pendingCaptureUri
        }
        pendingCaptureUri = null
    }

    fun launchCameraCapture() {
        try {
            val file = File(context.cacheDir, "capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCaptureUri = uri
            cameraLauncher.launch(uri)
        } catch (_: Exception) {
            vm.showToast("Choose a photo from your gallery.")
        }
    }

    // Runtime notification permission (Android 13+)
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        vm.refreshNotificationStatus()
    }

    fun fetchLocationNow() {
        locationStatus = l10n.t("स्थान खोज रहे हैं…", "Finding your location…")
        locationUrl = null
        vm.device.fetchCurrentLocation { url ->
            if (url != null) {
                locationUrl = url
                locationStatus = ""
            } else {
                locationStatus = l10n.t(
                    "स्थान नहीं मिला। फ़ोन की अनुमति जाँचें।",
                    "Location unavailable. Check phone permissions.",
                )
            }
        }
    }

    // Runtime location permission launcher
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms.values.any { it }) {
            fetchLocationNow()
        } else {
            locationStatus = l10n.t(
                "स्थान नहीं मिला। फ़ोन की अनुमति जाँचें।",
                "Location unavailable. Check phone permissions.",
            )
        }
    }

    // Scroll to top when switching tabs
    LaunchedEffect(state.activeTab) {
        scrollState.scrollTo(0)
    }

    // Handle Android Back button cleanly across sub-tabs
    BackHandler(enabled = state.activeTab != AppTab.TODAY) {
        vm.navigateTo(AppTab.TODAY)
    }

    Scaffold(
        containerColor = CreamBackground,
        topBar = {
            MastheadBar(
                lang = state.lang,
                isFamilyMode = state.activeData.settings.mode == "family",
                onBrandClick = { vm.navigateTo(AppTab.TODAY) },
                onSelectElder = { vm.navigateTo(AppTab.TODAY) },
                onSelectFamily = { vm.navigateTo(AppTab.FAMILY) },
                onSelectLang = { newLang -> vm.updateSettings { it.copy(lang = newLang.code) } },
                onSettingsClick = { vm.navigateTo(AppTab.SETTINGS) },
            )
        },
        bottomBar = {
            JeevanSwarBottomBar(
                activeTab = state.activeTab,
                l10n = l10n,
                onSelectTab = vm::navigateTo,
                onSpeakClick = { vm.openModal(ActiveModal.VoiceReview(autoListen = false)) },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(CreamBackground),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .align(Alignment.TopCenter)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!state.activeData.settings.disclaimerSeen) {
                    DisclaimerBanner(
                        onDismiss = { vm.updateSettings { it.copy(disclaimerSeen = true) } }
                    )
                }

                if (state.isDemoMode) {
                    DemoModeBanner(
                        clockLabel = l10n.formatClock(state.effectiveNow),
                        l10n = l10n,
                        onExitDemo = vm::exitDemoMode,
                    )
                }

                when (state.activeTab) {
                    AppTab.TODAY -> TodayScreen(
                        state = state,
                        onDemoStart = vm::startDemoMode,
                        onAddPrescription = { vm.openModal(ActiveModal.Prescription()) },
                        onSpeakUpdate = { vm.openModal(ActiveModal.VoiceReview(autoListen = true)) },
                        onDoseClick = { row -> vm.openModal(ActiveModal.DoseDetail(row)) },
                        onRefillWhatsApp = vm::triggerRefillWhatsApp,
                        onOpenPlanner = { plan -> vm.openModal(ActiveModal.Planner(plan)) },
                        onPlanDone = vm::markPlanDone,
                        onPlanCancel = vm::cancelPlan,
                        onOpenSession = { kind -> vm.openModal(ActiveModal.Session(kind)) },
                        onTogglePauseMovement = { checked -> vm.updateSettings { it.copy(pauseMovement = checked) } },
                    )
                    AppTab.HEALTH -> HealthScreen(
                        state = state,
                        onAddPrescription = { vm.openModal(ActiveModal.Prescription()) },
                        onViewMedicines = { vm.navigateTo(AppTab.MEDS) },
                        onAddVital = vm::addVital,
                        onAddWellness = vm::addWellness,
                        onAddSymptom = vm::addSymptom,
                        onSaveDoctor = { name, phone, url ->
                            vm.updateSettings { it.copy(doctorName = name, doctorPhone = phone, bookingURL = url) }
                        },
                        onDialDoctor = vm.device::dialPhone,
                        onOpenBookingUrl = vm.device::openHttpsUrl,
                        onShareWhatsApp = vm.device::openWhatsApp,
                        onPlanAppointment = { docName ->
                            vm.openModal(
                                ActiveModal.Planner(
                                    PlanEntry(
                                        id = "",
                                        text = docName,
                                        whenStamp = DiaryEngine.localStamp(state.effectiveNow),
                                        category = "appointment",
                                    )
                                )
                            )
                        },
                        onListen = ::startSpeechRecognition,
                        onSpeak = vm::speak,
                    )
                    AppTab.CONNECT -> ConnectScreen(
                        state = state,
                        onSaveInterests = { interests ->
                            vm.updateSettings { it.copy(interests = interests) }
                            vm.showToast(l10n.t("सहेजा गया", "Saved", "जतन केले", "சேமிக்கப்பட்டது"))
                        },
                        onListen = ::startSpeechRecognition,
                        onRequestConnection = vm::requestConnection,
                        onAcceptDemo = vm::acceptDemoConnection,
                        onBlockProfile = vm::blockDemoProfile,
                        onAddActivityToPlanner = { name ->
                            vm.openModal(
                                ActiveModal.Planner(
                                    PlanEntry(
                                        id = "",
                                        text = name,
                                        whenStamp = DiaryEngine.localStamp(state.effectiveNow),
                                        category = "activity",
                                    )
                                )
                            )
                        },
                    )
                    AppTab.CARE -> CareScreen(
                        state = state,
                        locationUrl = locationUrl,
                        locationStatus = locationStatus,
                        onDial = vm.device::dialPhone,
                        onSaveContact = { normalized ->
                            vm.updateSettings { it.copy(contact = normalized) }
                            vm.showToast(l10n.t("सहेजा गया", "Saved", "जतन केले", "சேமிக்கப்பட்டது"))
                        },
                        onOpenFamilyDashboard = { vm.navigateTo(AppTab.FAMILY) },
                        onAddHelpRequest = vm::addHelpRequest,
                        onResolveHelp = vm::resolveHelpRequest,
                        onOpenWhatsApp = vm.device::openWhatsApp,
                        onRequestLocationPreview = {
                            if (vm.device.hasLocationPermission()) {
                                fetchLocationNow()
                            } else {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                    )
                                )
                            }
                        },
                        onClearLocationPreview = { locationUrl = null },
                        onListen = ::startSpeechRecognition,
                    )
                    AppTab.MEDS -> MedicinesScreen(
                        state = state,
                        onAddPrescription = { vm.openModal(ActiveModal.Prescription()) },
                        onExplainMedicine = { med -> vm.openModal(ActiveModal.Explain(med)) },
                        onEditMedicine = { med -> vm.openModal(ActiveModal.Prescription(med)) },
                    )
                    AppTab.FAMILY -> FamilyScreen(
                        state = state,
                        onAddPrescription = { vm.openModal(ActiveModal.Prescription()) },
                        onExplainMedicine = { med -> vm.openModal(ActiveModal.Explain(med)) },
                        onEditMedicine = { med -> vm.openModal(ActiveModal.Prescription(med)) },
                        onRefillWhatsApp = vm::triggerRefillWhatsApp,
                        onAcceptHelpRequest = vm::acceptHelpRequest,
                    )
                    AppTab.SETTINGS -> SettingsScreen(
                        state = state,
                        onSavePhone = { normalized ->
                            vm.updateSettings { it.copy(contact = normalized) }
                            vm.showToast(l10n.t("सहेजा गया", "Saved", "जतन केले", "சேமிக்கப்பட்டது"))
                        },
                        onInvalidPhone = vm::showToast,
                        onToggleVoice = { vm.updateSettings { it.copy(voice = !it.voice) } },
                        onRequestNotificationPermission = {
                            if (Build.VERSION.SDK_INT >= 33) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                vm.refreshNotificationStatus()
                            }
                        },
                        onConfigureGeminiServer = { vm.openModal(ActiveModal.GeminiEndpointConfig) },
                    )
                }

                DisclaimerFooter()
            }

            // Floating Toast pill
            if (state.toastMessage.isNotBlank()) {
                Surface(
                    color = Color(0xFF183F34),
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp, start = 16.dp, end = 16.dp),
                ) {
                    Text(
                        text = state.toastMessage,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }

    // Active Modal Dialogs
    when (val modal = state.activeModal) {
        is ActiveModal.Prescription -> PrescriptionDialog(
            state = state,
            initialMedicine = modal.editMedicine,
            ocrService = vm.ocrService,
            pickedPhotoUri = pickedPhotoUri,
            onClearPickedPhoto = { pickedPhotoUri = null },
            onPickPhoto = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onTakePhoto = ::launchCameraCapture,
            onListen = ::startSpeechRecognition,
            onSpeak = vm::speak,
            onSaveDrafts = vm::savePrescriptionDrafts,
            onSaveArchive = vm::savePrescriptionArchive,
            onToggleAutoVision = { vm.updateSettings { it.copy(autoVision = !it.autoVision) } },
            onClose = vm::closeModal,
        )
        is ActiveModal.VoiceReview -> VoiceReviewDialog(
            state = state,
            autoListen = modal.autoListen,
            medicineToolsOnly = false,
            onListen = ::startSpeechRecognition,
            onApplyActions = vm::applyVoiceActions,
            onDialSos = { vm.device.dialPhone("112") },
            onOpenMedicineTools = { vm.openModal(ActiveModal.MedicineVoiceTools) },
            onClose = vm::closeModal,
        )
        is ActiveModal.MedicineVoiceTools -> VoiceReviewDialog(
            state = state,
            autoListen = false,
            medicineToolsOnly = true,
            onListen = ::startSpeechRecognition,
            onApplyActions = vm::applyVoiceActions,
            onDialSos = { vm.device.dialPhone("112") },
            onOpenMedicineTools = {},
            onClose = vm::closeModal,
        )
        is ActiveModal.Planner -> PlannerDialog(
            state = state,
            initial = modal.initial?.takeIf { it.id.isNotBlank() || it.text.isNotBlank() },
            onListen = ::startSpeechRecognition,
            onSave = { id, text, whenStamp, cat ->
                vm.savePlan(id?.takeIf { it.isNotBlank() }, text, whenStamp, cat)
            },
            onClose = vm::closeModal,
        )
        is ActiveModal.Session -> WellnessSessionDialog(
            state = state,
            kind = modal.kind,
            onSpeak = vm::speak,
            onFinish = { vm.addSessionCompletion(modal.kind) },
            onClose = vm::closeModal,
        )
        is ActiveModal.Explain -> ExplanationDialog(
            state = state,
            medicine = modal.medicine,
            ocrService = vm.ocrService,
            onSpeak = vm::speak,
            onClose = vm::closeModal,
        )
        is ActiveModal.DoseDetail -> DoseDetailDialog(
            state = state,
            row = modal.row,
            onExplain = { vm.openModal(ActiveModal.Explain(modal.row.medicine)) },
            onMarkTaken = { vm.recordDose(modal.row, "taken") },
            onClose = vm::closeModal,
        )
        is ActiveModal.GeminiEndpointConfig -> GeminiEndpointDialog(
            currentEndpoint = state.geminiEndpoint,
            onSave = vm::saveGeminiEndpoint,
            onClose = vm::closeModal,
        )
        null -> Unit
    }

    // Full-screen Medicine Reminder Modal (highest priority)
    state.dueReminder?.let { reminder ->
        ReminderFullScreenDialog(
            state = state,
            reminder = reminder,
            onRespond = vm::respondToReminder,
            onListen = ::startSpeechRecognition,
            onSetVoiceMessage = vm::setVoiceStatus,
            onClose = vm::dismissReminder,
        )
    }
}
