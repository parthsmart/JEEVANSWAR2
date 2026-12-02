package `in`.yaad.diary.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppLang(val code: String, val label: String, val localeTag: String) {
    HI("hi", "हिन्दी", "hi-IN"),
    EN("en", "English", "en-IN"),
    MR("mr", "मराठी", "mr-IN"),
    TA("ta", "தமிழ்", "ta-IN");

    companion object {
        fun fromCode(code: String): AppLang = entries.firstOrNull { it.code == code } ?: HI
    }
}

class L10n(val lang: AppLang) {
    fun t(hi: String, en: String, mr: String = "", ta: String = ""): String = when (lang) {
        AppLang.HI -> hi
        AppLang.EN -> en
        AppLang.MR -> mr.ifEmpty { en.ifEmpty { hi } }
        AppLang.TA -> ta.ifEmpty { en.ifEmpty { hi } }
    }

    val slots: List<String>
        get() = listOf(
            t("सुबह", "Morning", "सकाळ", "காலை"),
            t("दोपहर", "Afternoon", "दुपार", "மதியம்"),
            t("शाम", "Evening", "संध्याकाळ", "மாலை"),
            t("रात", "Night", "रात्र", "இரவு"),
        )

    fun food(code: String): String = when (code) {
        "after" -> t("खाने के बाद", "After food", "जेवणानंतर", "உணவுக்குப் பின்")
        "before" -> t("खाने से पहले", "Before food", "जेवणापूर्वी", "உணவுக்கு முன்")
        "with" -> t("खाने के साथ", "With food", "जेवणासोबत", "உணவுடன்")
        else -> ""
    }

    fun status(code: String): String = when (code) {
        "taken" -> t("ले ली", "Taken", "घेतली", "எடுத்தேன்")
        "pending" -> t("बाकी है", "Pending", "बाकी", "நிலுவை")
        "snoozed" -> t("बाद में", "Snoozed", "नंतर", "ஒத்திவைப்பு")
        "missed" -> t("छूट गई", "Missed", "चुकली", "தவறியது")
        "unknown" -> t("पुष्टि नहीं हुई", "No confirmation", "पुष्टी नाही", "உறுதி இல்லை")
        else -> code
    }

    val voiceExample: String
        get() = when (lang) {
            AppLang.HI -> "BP 130/85, pulse 78, सुबह चक्कर आया, दवा का रिफ़िल चाहिए, कल 10:00 डॉक्टर"
            AppLang.EN -> "BP 130/85, pulse 78, log symptom felt dizzy, refill medicine, doctor appointment tomorrow at 10:00"
            AppLang.MR -> "BP 130/85, pulse 78, सकाळी चक्कर आली, औषध रिफिल, उद्या 10:00 डॉक्टर"
            AppLang.TA -> "BP 130/85, pulse 78, தலைசுற்றல், மருந்து மீண்டும் வாங்க, நாளை 10:00 மருத்துவர்"
        }

    fun formatDate(millis: Long): String {
        val locale = Locale.forLanguageTag(lang.localeTag)
        val sdf = SimpleDateFormat("EEEE, d MMMM", locale)
        return sdf.format(Date(millis))
    }

    fun formatClock(millis: Long): String {
        val locale = Locale.forLanguageTag(lang.localeTag)
        val sdf = SimpleDateFormat("hh:mm a", locale)
        return sdf.format(Date(millis))
    }
}

const val DISCLAIMER_TEXT = "JeevanSwar is a reminder tool, not medical advice."
const val FINAL_DOCTOR_LINE = "Apne doctor se poochhein agar koi doubt ho."

val DEMO_PEOPLE = listOf(
    DemoListing("Meena", "Morning walks · Hindi"),
    DemoListing("Sunita", "Gardening · Marathi"),
)

val DEMO_GROUPS = listOf(
    DemoListing("Park walking group", "Morning · Outdoors"),
    DemoListing("Reading circle", "Afternoon · Indoors"),
)

val DEMO_PRESCRIPTION_ROWS = listOf(
    Triple("Calpol (250/5)", "4 mL", "Q6H × 3 d"),
    Triple("Delcon", "3 mL", "TDS × 5 d"),
    Triple("Levolin", "3 mL", "TDS × 5 d"),
    Triple("Meftal-P (100/5)", "3 mL", "SOS"),
)

val YOGA_STEPS = listOf(
    "बिना पहियों वाली मज़बूत कुर्सी पर बैठें। दोनों पैर ज़मीन पर रखें।" to
        "Sit on a stable chair without wheels. Rest both feet on the floor.",
    "कंधे ढीले छोड़ें। एड़ियाँ धीरे उठाएँ और वापस रखें।" to
        "Relax your shoulders. Slowly lift your heels and lower them.",
    "आराम से बैठें और सामान्य साँस लें।" to
        "Rest comfortably and breathe normally.",
)

val MEDITATION_STEPS = listOf(
    "आराम से बैठें। साँस जैसे आ रही है, बस ध्यान दें।" to
        "Sit comfortably. Notice your normal breathing.",
    "ध्यान भटके तो धीरे से फिर साँस पर ध्यान लाएँ।" to
        "When your mind wanders, gently return your attention to your breathing.",
    "आसपास की आवाज़ें सुनें। जब तैयार हों, अपना दिन जारी रखें।" to
        "Notice the sounds around you. Continue your day when you are ready.",
)
