package `in`.yaad.diary.model

import kotlinx.serialization.Serializable
import java.util.UUID

fun newUid(): String = UUID.randomUUID().toString()

@Serializable
data class Medicine(
    val id: String = newUid(),
    val name: String = "",
    val dose: String = "",
    val stock: Int? = null,
    val food: String = "",
    val purpose: String = "",
    val days: Int? = null,
    val start: String = "",
    val timesPerDay: Int = 0,
    val sample: Boolean = false,
)

@Serializable
data class Schedule(
    val medicineId: String,
    val time: String,
)

@Serializable
data class DoseEvent(
    val status: String = "pending", // pending, taken, snoozed, missed, unknown
    val at: Long = 0L,
    val until: Long? = null,
    val sample: Boolean = false,
)

@Serializable
data class WellnessNote(
    val id: String = newUid(),
    val date: String = "",
    val text: String = "",
)

@Serializable
data class DiarySettings(
    val lang: String = "hi",
    val contact: String = "",
    val voice: Boolean = true,
    val mode: String = "elder", // elder, family
    val disclaimerSeen: Boolean = false,
    val autoVision: Boolean = false,
    val doctorName: String = "",
    val doctorPhone: String = "",
    val bookingURL: String = "",
    val pauseMovement: Boolean = false,
    val interests: String = "",
    val blockedProfiles: List<String> = emptyList(),
)

@Serializable
data class VitalEntry(
    val id: String = newUid(),
    val bp: String = "",
    val pulse: String = "",
    val date: String = "",
    val at: Long = 0L,
)

@Serializable
data class TextEntry(
    val id: String = newUid(),
    val text: String = "",
    val date: String = "",
    val at: Long = 0L,
)

@Serializable
data class PlanEntry(
    val id: String = newUid(),
    val text: String = "",
    val whenStamp: String = "", // YYYY-MM-DDTHH:mm
    val category: String = "task", // task, appointment, activity
    val done: Boolean = false,
    val cancelled: Boolean = false,
    val notified: Boolean = false,
    val date: String = "",
    val at: Long = 0L,
)

@Serializable
data class HelpRequest(
    val id: String = newUid(),
    val text: String = "",
    val category: String = "help", // help, refill
    val accepted: Boolean = false,
    val done: Boolean = false,
    val date: String = "",
    val at: Long = 0L,
)

@Serializable
data class ConnectionEntry(
    val id: String = newUid(),
    val name: String = "",
    val category: String = "person", // group, person
    val status: String = "requested", // requested, accepted
    val date: String = "",
    val at: Long = 0L,
)

@Serializable
data class PrescriptionMedLine(
    val name: String = "",
    val dose: String = "",
    val directions: String = "",
)

@Serializable
data class PrescriptionRecord(
    val id: String = newUid(),
    val written: String = "",
    val medicines: List<PrescriptionMedLine> = emptyList(),
    val source: String = "",
    val date: String = "",
    val at: Long = 0L,
)

@Serializable
data class LifeData(
    val vitals: List<VitalEntry> = emptyList(),
    val wellness: List<TextEntry> = emptyList(),
    val symptoms: List<TextEntry> = emptyList(),
    val plan: List<PlanEntry> = emptyList(),
    val sessions: List<TextEntry> = emptyList(),
    val connections: List<ConnectionEntry> = emptyList(),
    val help: List<HelpRequest> = emptyList(),
    val prescriptions: List<PrescriptionRecord> = emptyList(),
)

@Serializable
data class DiaryDb(
    val version: Int = 1,
    val medicines: List<Medicine> = emptyList(),
    val schedules: List<Schedule> = emptyList(),
    val events: Map<String, DoseEvent> = emptyMap(),
    val notes: List<WellnessNote> = emptyList(),
    val settings: DiarySettings = DiarySettings(),
    val life: LifeData = LifeData(),
)

data class DoseRow(
    val id: String,
    val medicine: Medicine,
    val time: String,
    val date: String,
    val at: Long,
    val event: DoseEvent,
) {
    val targetMillis: Long get() = event.until ?: at
    val isActive: Boolean get() = event.status == "pending" || event.status == "snoozed"
}

data class MedicineDraft(
    val id: String = newUid(),
    val name: String = "",
    val dose: String = "",
    val timesPerDay: String = "",
    val times: List<String> = emptyList(),
    val food: String = "",
    val days: String = "",
    val purpose: String = "",
    val stock: String = "",
    val directions: String = "",
    val start: String = "",
)

data class VoiceAction(
    val id: String = newUid(),
    val type: String, // vitals, symptoms, wellness, help, plan, sos, companion, stock, taken, skip, snooze, note
    val text: String = "",
    val bp: String = "",
    val pulse: String = "",
    val category: String = "",
    val whenStamp: String = "",
    val moving: Boolean = false,
    val targetPlanId: String = "",
    val medicineId: String = "",
    val time: String = "",
)

data class DemoListing(
    val name: String,
    val detail: String,
)
