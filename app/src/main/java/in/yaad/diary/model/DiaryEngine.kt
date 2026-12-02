package `in`.yaad.diary.model

import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DiaryEngine {
    val slotKeys = listOf("morning", "afternoon", "evening", "night")
    val defaultTimes = listOf("08:00", "13:00", "18:00", "21:00")

    fun dayString(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(millis))
    }

    fun localStamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US)
        return sdf.format(Date(millis))
    }

    fun formatWhenDisplay(stampOrMillis: String): String {
        val millis = parseStamp(stampOrMillis) ?: return stampOrMillis
        return formatMillisMedium(millis)
    }

    fun formatMillisMedium(millis: Long): String {
        val sdf = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun parseStamp(stamp: String): Long? {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US)
            sdf.isLenient = false
            sdf.parse(stamp)?.time
        } catch (_: Exception) {
            null
        }
    }

    fun dueMillis(date: String, time: String): Long {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            sdf.parse("${date}T${time}:00")?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    fun groupIndex(time: String): Int {
        val h = time.substringBefore(":").toIntOrNull() ?: 8
        return when {
            h < 5 -> 3
            h < 12 -> 0
            h < 16 -> 1
            h < 20 -> 2
            else -> 3
        }
    }

    fun formatTime12h(time: String): String {
        val parts = time.split(":")
        if (parts.size < 2) return time
        val h = parts[0].toIntOrNull() ?: return time
        val m = parts[1].toIntOrNull() ?: return time
        val period = if (h < 12) "AM" else "PM"
        val hour12 = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return "%d:%02d %s".format(Locale.US, hour12, m, period)
    }

    fun eventKey(date: String, medId: String, time: String): String = "$date|$medId|$time"

    fun seed(now: Long = System.currentTimeMillis()): DiaryDb {
        val today = dayString(now)
        val meds = listOf(
            Medicine("m1", "Amlodipine", "5 mg", 15, "after", "", null, today, 1, sample = true),
            Medicine("m2", "Metformin", "500 mg", 12, "after", "", null, today, 1, sample = true),
            Medicine("m3", "Atorvastatin", "10 mg", 3, "after", "", null, today, 1, sample = true),
        )
        val schedules = listOf(
            Schedule("m1", "08:00"),
            Schedule("m2", "13:00"),
            Schedule("m3", "21:00"),
        )
        val events = mapOf(
            eventKey(today, "m1", "08:00") to DoseEvent(
                status = "taken",
                at = dueMillis(today, "08:00"),
                sample = true,
            )
        )
        return DiaryDb(
            version = 1,
            medicines = meds,
            schedules = schedules,
            events = events,
            notes = emptyList(),
            settings = DiarySettings(lang = "hi", contact = "", voice = true, mode = "elder"),
            life = LifeData(),
        )
    }

    fun rows(db: DiaryDb, date: String): List<DoseRow> {
        val dateMs = parseDay(date) ?: 0L
        return db.schedules.mapNotNull { sched ->
            val med = db.medicines.find { it.id == sched.medicineId } ?: return@mapNotNull null
            if (date < med.start) return@mapNotNull null
            val startMs = parseDay(med.start) ?: 0L
            if (med.days != null && (dateMs - startMs) / 86_400_000L >= med.days) {
                return@mapNotNull null
            }
            val id = eventKey(date, med.id, sched.time)
            DoseRow(
                id = id,
                medicine = med,
                time = sched.time,
                date = date,
                at = dueMillis(date, sched.time),
                event = db.events[id] ?: DoseEvent(status = "pending"),
            )
        }.sortedBy { it.at }
    }

    private fun parseDay(date: String): Long? {
        return try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)?.time
        } catch (_: Exception) {
            null
        }
    }

    fun record(db: DiaryDb, row: DoseRow, status: String, now: Long): DiaryDb {
        val prev = db.events[row.id]?.status
        if (prev == "taken" ||
            (prev == "missed" && status != "taken") ||
            (prev == "unknown" && status != "taken")
        ) return db
        val prevUntil = db.events[row.id]?.until
        if (status == "unknown" && prevUntil != null && prevUntil > now - 1_800_000L) return db
        if (db.schedules.none { it.medicineId == row.medicine.id && it.time == row.time }) return db

        val updatedEvents = db.events.toMutableMap()
        updatedEvents[row.id] = DoseEvent(
            status = status,
            at = now,
            until = if (status == "snoozed") now + 600_000L else null,
        )
        val updatedMeds = db.medicines.map { med ->
            if (med.id == row.medicine.id && status == "taken" && med.stock != null) {
                med.copy(stock = (med.stock - 1).coerceAtLeast(0))
            } else med
        }
        return db.copy(events = updatedEvents, medicines = updatedMeds)
    }

    fun normalizeTime(raw: String): String? {
        val idx = slotKeys.indexOf(raw.lowercase(Locale.US))
        if (idx >= 0) return defaultTimes[idx]
        return if (Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(raw)) raw else null
    }

    fun saveDrafts(db: DiaryDb, drafts: List<MedicineDraft>, date: String): DiaryDb {
        val ids = drafts.map { it.id }.toSet()
        val keptMeds = db.medicines.filterNot { it.id in ids }
        val newMeds = drafts.map { d ->
            Medicine(
                id = d.id,
                name = d.name.trim(),
                dose = d.dose.trim(),
                stock = d.stock.trim().toIntOrNull(),
                food = d.food,
                purpose = d.purpose.trim(),
                days = d.days.trim().toIntOrNull(),
                start = d.start.ifEmpty { date },
                timesPerDay = d.times.size,
                sample = false,
            )
        }
        val keptSchedules = db.schedules.filterNot { it.medicineId in ids }
        val newSchedules = drafts.flatMap { d ->
            d.times.distinct().map { tm -> Schedule(d.id, tm) }
        }
        return db.copy(
            medicines = keptMeds + newMeds,
            schedules = keptSchedules + newSchedules,
        )
    }

    fun validVital(bp: String, pulse: String): Boolean {
        val digits = { v: String -> Regex("^\\d{1,3}$").matches(v) && (v.toIntOrNull() ?: 0) > 0 }
        val bpTrim = bp.trim()
        val pTrim = pulse.trim()
        if (bpTrim.isEmpty() && pTrim.isEmpty()) return false
        val bpOk = bpTrim.isEmpty() || (bpTrim.split("/").let { it.size == 2 && it.all { part -> digits(part.trim()) } })
        val pulseOk = pTrim.isEmpty() || digits(pTrim)
        return bpOk && pulseOk
    }

    fun validPlan(text: String, whenStamp: String): Boolean {
        if (text.trim().isEmpty()) return false
        if (!Regex("^\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d$").matches(whenStamp)) return false
        return parseStamp(whenStamp) != null
    }

    fun planOverlap(db: DiaryDb, planId: String?, text: String, whenStamp: String): String {
        if (!validPlan(text, whenStamp)) return ""
        val other = db.life.plan.find {
            it.id != planId && !it.done && !it.cancelled && it.whenStamp == whenStamp
        }
        if (other != null) return other.text
        val parts = whenStamp.split("T")
        if (parts.size != 2) return ""
        return rows(db, parts[0]).find { it.time == parts[1] }?.medicine?.name.orEmpty()
    }

    private fun normalizeIndicDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '०'..'९' -> sb.append(('0'.code + (ch.code - '०'.code)).toChar())
                in '௦'..'௯' -> sb.append(('0'.code + (ch.code - '௦'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun fallbackActions(text: String, db: DiaryDb, date: String): List<VoiceAction> {
        val all = rows(db, date)
        val parts = normalizeIndicDigits(text).lowercase(Locale.ROOT)
            .split(Regex("[,।;]|\\band\\b|\\baur\\b| और "))
        val actions = mutableListOf<VoiceAction>()
        var lastMedId = ""

        val cues = listOf(
            Regex("subah|morning|सुबह|सकाळ|காலை"),
            Regex("dopahar|afternoon|दोपहर|दुपार|மதியம்"),
            Regex("shaam|evening|शाम|संध्या|மாலை"),
            Regex("raat|night|रात|रात्र|இரவு"),
        )
        val numWords = listOf(
            "zero|शून्य", "one|ek|एक", "two|do|दो", "three|teen|तीन",
            "four|chaar|char|चार", "five|paanch|पाँच", "six|chhe|छह",
            "seven|saat|सात", "eight|aath|आठ", "nine|nau|नौ", "ten|das|दस",
        )

        for (raw in parts) {
            val p = raw.trim()
            if (p.isEmpty()) continue
            var candidates = all.filter { p.contains(it.medicine.name.lowercase(Locale.ROOT)) }
            val slot = cues.indexOfFirst { it.containsMatchIn(p) }
            if (candidates.isEmpty() && slot >= 0) {
                candidates = all.filter { groupIndex(it.time) == slot }
            }
            val single = if (candidates.size == 1) candidates[0] else null
            val medicineId = single?.medicine?.id ?: if (candidates.isNotEmpty()) "" else lastMedId
            if (medicineId.isNotEmpty()) lastMedId = medicineId
            val time = single?.time.orEmpty()

            val negative = Regex("nahi|nahin|नहीं|नही|not |didn.t|नाही|இல்லை").containsMatchIn(p)
            if (!negative && Regex("le li|lee li|ले ली|ले लीं|ली है|took|taken|घेतली|எடுத்தேன்").containsMatchIn(p)) {
                actions.add(VoiceAction(type = "taken", medicineId = medicineId, time = time))
            }
            if (Regex("baad mein|बाद में|snooze|नंतर|பிறகு").containsMatchIn(p)) {
                actions.add(VoiceAction(type = "snooze", medicineId = medicineId, time = time))
            }
            if (!negative && Regex("skip|छोड़|वगळ|தவிர்").containsMatchIn(p)) {
                actions.add(VoiceAction(type = "skip", medicineId = medicineId, time = time))
            }
            if (Regex("bach|बची|बाकी|left|remain|शिल्लक|மீத").containsMatchIn(p)) {
                var n = Regex("\\d+").find(p)?.value
                if (n == null) {
                    val idx = numWords.indexOfFirst { rx ->
                        Regex("(?:^|\\s)(?:$rx)(?:\\s|$)").containsMatchIn(p)
                    }
                    n = if (idx < 0) "" else idx.toString()
                }
                actions.add(VoiceAction(type = "stock", medicineId = medicineId, time = time, text = n))
            }
            if (Regex("kamzori|कमजोरी|कमज़ोरी|weak|feeling|दर्द|pain|अशक्त|சோர்வு").containsMatchIn(p)) {
                actions.add(VoiceAction(type = "note", medicineId = medicineId, time = time, text = p))
            }
        }
        return actions
    }

    fun voiceProposals(input: String, db: DiaryDb, date: String): List<VoiceAction> {
        val words = normalizeIndicDigits(input)
        var vitalBp = ""
        var vitalPulse = ""
        val actions = mutableListOf<VoiceAction>()

        val chunks = words.split(Regex("[,;।\\n]|\\s+(?:and|और|आणि|மற்றும்)\\s+", RegexOption.IGNORE_CASE))
        for (raw in chunks) {
            val text = raw.trim()
            if (text.isEmpty()) continue
            val bpMatch = Regex("\\b(\\d{1,3})\\s*(?:/|over|बटा|बटे)\\s*(\\d{1,3})\\b", RegexOption.IGNORE_CASE).find(text)
            val pulseMatch = Regex("(?:pulse|heart rate|पल्स|नाड़ी|नाडी|துடிப்பு)\\D{0,15}(\\d{1,3})", RegexOption.IGNORE_CASE).find(text)
            if (bpMatch != null) vitalBp = "${bpMatch.groupValues[1]}/${bpMatch.groupValues[2]}"
            if (pulseMatch != null) vitalPulse = pulseMatch.groupValues[1]

            when {
                Regex("\\bsos\\b|call emergency|ambulance|एम्बुलेंस|आपातकाल|ஆம்புலன்ஸ்", RegexOption.IGNORE_CASE).containsMatchIn(text) -> {
                    actions.add(VoiceAction(type = "sos", text = text))
                }
                Regex("running low|almost out|running out|refill|दवा.*(?:खत्म|ख़त्म)|रिफ[़ि]|रिफिल|மீண்டும் வாங்க|गोलि.*मंग", RegexOption.IGNORE_CASE).containsMatchIn(text) -> {
                    actions.add(VoiceAction(type = "help", text = text, category = "refill"))
                }
                Regex("ask.*(?:family|son|daughter)|need help|मदद चाहिए|मदत हवी|உதவி வேண்டும்", RegexOption.IGNORE_CASE).containsMatchIn(text) -> {
                    actions.add(VoiceAction(type = "help", text = text, category = "help"))
                }
                Regex("companion|walking partner|साथी|किसी.*साथ.*(?:पार्क|चल|टहल)|walk with someone|நடைத் துணை", RegexOption.IGNORE_CASE).containsMatchIn(text) -> {
                    actions.add(VoiceAction(type = "companion", text = text))
                }
                Regex("remind|plan|appointment|doctor|reschedule|डॉक्टर|याद दिला|मुलाकात|மருத்துவர்|நினைவூட்ட", RegexOption.IGNORE_CASE).containsMatchIn(text) &&
                    !Regex("share|report|रिपोर्ट", RegexOption.IGNORE_CASE).containsMatchIn(text) -> {
                    val explicit = Regex("\\b(?:[01]?\\d|2[0-3]):[0-5]\\d\\b").find(text)?.value
                    val shortHour = Regex("\\b(1[0-2]|[1-9])\\s*(?=am\\b|pm\\b|बजे)", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)
                    val clock = explicit ?: shortHour
                    var time = ""
                    if (clock != null) {
                        val pieces = clock.split(":")
                        var hour = pieces[0].toIntOrNull() ?: 0
                        val min = pieces.getOrElse(1) { "00" }
                        if (hour <= 12 && Regex("pm\\b|शाम|रात|दोपहर", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
                            hour = (hour % 12) + 12
                        }
                        if (hour == 12 && Regex("am\\b|सुबह", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
                            hour = 0
                        }
                        time = "%02d:%s".format(Locale.US, hour, min)
                    }
                    val targetDate = if (Regex("tomorrow|कल|उद्या|நாளை", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
                        val cal = Calendar.getInstance()
                        parseDay(date)?.let { cal.timeInMillis = it }
                        cal.add(Calendar.DAY_OF_MONTH, 1)
                        dayString(cal.timeInMillis)
                    } else date
                    val moving = Regex("reschedule|move my|बदल|खिसका", RegexOption.IGNORE_CASE).containsMatchIn(text)
                    val cat = if (Regex("doctor|appointment|डॉक्टर|மருத்துவர்", RegexOption.IGNORE_CASE).containsMatchIn(text)) "appointment" else "task"
                    actions.add(
                        VoiceAction(
                            type = "plan",
                            text = text,
                            whenStamp = if (time.isNotEmpty()) "${targetDate}T$time" else "",
                            category = cat,
                            moving = moving,
                        )
                    )
                }
                Regex("kamzori|symptom|dizz|pain|weak|felt|चक्कर|दर्द|कमज़ोरी|कमजोरी|தலைசுற்றல்|வலி", RegexOption.IGNORE_CASE).containsMatchIn(text) -> {
                    actions.add(VoiceAction(type = "symptoms", text = text))
                }
                Regex("wellness|check.in|feeling|तबीयत|आरोग्य|நலம்", RegexOption.IGNORE_CASE).containsMatchIn(text) -> {
                    actions.add(VoiceAction(type = "wellness", text = text))
                }
            }
        }
        if (vitalBp.isNotEmpty() || vitalPulse.isNotEmpty()) {
            actions.add(0, VoiceAction(type = "vitals", bp = vitalBp, pulse = vitalPulse))
        }
        for (a in fallbackActions(words, db, date)) {
            if (a.type == "note") continue
            actions.add(a)
        }
        return actions
    }

    fun applyVoice(db: DiaryDb, actions: List<VoiceAction>, date: String, now: Long): DiaryDb {
        var current = db
        for (a in actions.filter { it.type != "stock" }) {
            when (a.type) {
                "sos", "companion" -> continue
                "plan" -> {
                    if (a.moving) {
                        val existing = current.life.plan.find { it.id == a.targetPlanId && !it.done && !it.cancelled }
                        if (existing != null) {
                            val updated = current.life.plan.map {
                                if (it.id == existing.id) it.copy(whenStamp = a.whenStamp, notified = false) else it
                            }
                            current = current.copy(life = current.life.copy(plan = updated))
                        }
                    } else {
                        val entry = PlanEntry(
                            text = a.text.trim(),
                            whenStamp = a.whenStamp,
                            category = a.category.ifEmpty { "task" },
                            date = date,
                            at = now,
                        )
                        current = current.copy(life = current.life.copy(plan = current.life.plan + entry))
                    }
                }
                "taken", "skip", "snooze" -> {
                    val row = rows(current, date).find { it.medicine.id == a.medicineId && it.time == a.time }
                    if (row != null) {
                        val status = when (a.type) {
                            "taken" -> "taken"
                            "skip" -> "missed"
                            else -> "snoozed"
                        }
                        current = record(current, row, status, now)
                    }
                }
                "vitals" -> {
                    val entry = VitalEntry(bp = a.bp.trim(), pulse = a.pulse.trim(), date = date, at = now)
                    current = current.copy(life = current.life.copy(vitals = current.life.vitals + entry))
                }
                "symptoms" -> {
                    val entry = TextEntry(text = a.text.trim(), date = date, at = now)
                    current = current.copy(life = current.life.copy(symptoms = current.life.symptoms + entry))
                }
                "wellness" -> {
                    val entry = TextEntry(text = a.text.trim(), date = date, at = now)
                    current = current.copy(life = current.life.copy(wellness = current.life.wellness + entry))
                }
                "help" -> {
                    val entry = HelpRequest(
                        text = a.text.trim(),
                        category = a.category.ifEmpty { "help" },
                        date = date,
                        at = now,
                    )
                    current = current.copy(life = current.life.copy(help = current.life.help + entry))
                }
                "note" -> {
                    val entry = WellnessNote(date = date, text = a.text.trim())
                    current = current.copy(notes = current.notes + entry)
                }
            }
        }
        for (a in actions.filter { it.type == "stock" }) {
            val count = a.text.trim().toIntOrNull() ?: continue
            current = current.copy(
                medicines = current.medicines.map { med ->
                    if (med.id == a.medicineId) med.copy(stock = count) else med
                }
            )
        }
        return current
    }

    fun localDrafts(text: String, date: String): List<MedicineDraft> {
        val result = mutableListOf<MedicineDraft>()
        val normalized = normalizeIndicDigits(Normalizer.normalize(text, Normalizer.Form.NFKC))
        val blocks = mutableListOf<String>()
        val continuationRx = Regex(
            "^(?:take\\b|before\\b|after\\b|for \\d|at \\d|\\d{1,2}:\\d\\d|\\d+(?:[.]\\d+)?\\s*(?:tablets?|capsules?|days?|गोली|दिन|மாத்திரை)|खाने |जेवण|सुबह|रात|உணவு)",
            setOf(RegexOption.IGNORE_CASE)
        )
        for (line in normalized.split(Regex("[\\n;]")).map { it.trim() }.filter { it.isNotEmpty() }) {
            if (blocks.isNotEmpty() && continuationRx.containsMatchIn(line)) {
                blocks[blocks.lastIndex] = blocks.last() + " " + line
            } else {
                blocks.add(line)
            }
        }
        val medLineRx = Regex(
            "^(?:(?:tab(?:let)?|cap(?:sule)?)\\.?\\s+)?([\\p{L}][\\p{L}\\p{M}\\d .()-]{0,60}?)\\s*(\\d+(?:\\.\\d+)?\\s*(?:mg|mcg|µg|मि\\.?ग्रा\\.?|மி\\.கி\\.|ml|gm|g))(?=\\s|[,;.]|$)(.*)$",
            setOf(RegexOption.IGNORE_CASE)
        )
        val skipRx = Regex("doctor|hospital|patient|clinic|avoid|hold|stop|discontinue|बंद|नहीं", RegexOption.IGNORE_CASE)
        val complexRx = Regex("\\b(?:if|prn|then|except|alternate|half|as needed|to)\\b|[½¼¾/]|\\d\\s*[-–]\\s*\\d|अगर|ज़रूरत|आधी", RegexOption.IGNORE_CASE)
        val doseRx = Regex("(?:^|[\\s,])(\\d+(?:\\.\\d+)?\\s*(?:tablets?|capsules?|गोली|गोलियाँ|गोळ्या|மாத்திரை))(?=$|[\\s,.])", RegexOption.IGNORE_CASE)
        val timeRx = Regex("\\b([01]?\\d|2[0-3])(?::([0-5]\\d)\\s*([ap]\\.?m\\.?)?|\\s*([ap]\\.?m\\.?))", RegexOption.IGNORE_CASE)
        val daysRx = Regex("(?:^|\\s)(\\d+)\\s*(?:days?\\b|दिन|दिवस|நாட்கள்)", RegexOption.IGNORE_CASE)

        for (raw in blocks) {
            val line = raw.trim().replace(Regex("^[•\\-]\\s+|^\\d+[.)]\\s+"), "")
            val match = medLineRx.find(line) ?: continue
            if (skipRx.containsMatchIn(line)) continue
            val name = match.groupValues[1].trim()
            val strength = match.groupValues[2].trim()
            val instructions = match.groupValues[3]
            var dose = ""
            var times = emptyList<String>()
            var days = ""
            var food = ""
            if (!complexRx.containsMatchIn(instructions)) {
                val doses = doseRx.findAll(instructions).toList()
                if (doses.size == 1) dose = doses[0].groupValues[1]
                times = timeRx.findAll(instructions).mapNotNull { m ->
                    val hourStr = m.groupValues[1]
                    val minute = m.groupValues[2].ifEmpty { "00" }
                    val period = m.groupValues[3].ifEmpty { m.groupValues[4] }
                    val h = hourStr.toIntOrNull() ?: return@mapNotNull null
                    if (period.isNotEmpty() && (h < 1 || h > 12)) return@mapNotNull null
                    if (period.isEmpty() && hourStr.length != 2) return@mapNotNull null
                    val parsed = if (period.isNotEmpty()) {
                        (h % 12) + if (period.lowercase(Locale.US).startsWith("p")) 12 else 0
                    } else h
                    "%02d:%s".format(Locale.US, parsed, minute)
                }.distinct().toList()
                days = daysRx.find(instructions)?.groupValues?.get(1).orEmpty()
                val before = Regex("before (?:food|meals?)|खाने से पहले|जेवणापूर्वी|உணவுக்கு முன்", RegexOption.IGNORE_CASE).containsMatchIn(instructions)
                val after = Regex("after (?:food|meals?)|खाने के बाद|जेवणानंतर|உணவுக்குப் பின்", RegexOption.IGNORE_CASE).containsMatchIn(instructions)
                if (before != after) food = if (before) "before" else "after"
            }
            result.add(
                MedicineDraft(
                    name = "$name $strength",
                    dose = dose,
                    times = times,
                    timesPerDay = if (times.isNotEmpty()) times.size.toString() else "",
                    food = food,
                    days = days,
                    directions = line,
                    start = date,
                )
            )
        }
        return result
    }

    fun liquidDrafts(text: String, date: String): List<MedicineDraft> {
        return text.lines().mapNotNull { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.length > 140 || !Regex("[A-Za-z\\u0900-\\u097f]").containsMatchIn(line)) {
                return@mapNotNull null
            }
            if (!Regex("(?:syr(?:up)?|syp|\\bm[lL]\\b|\\d\\s*m[lLiI]\\b|\\bTDS\\b|\\bSOS\\b|\\bQ\\s*\\d+\\s*H\\b)", RegexOption.IGNORE_CASE).containsMatchIn(line)) {
                return@mapNotNull null
            }
            val volume = Regex("(?:^|\\s)(\\d+(?:\\.\\d+)?)\\s*m[lL]\\b", RegexOption.IGNORE_CASE).find(line)
            val markerIdx = Regex("\\b(?:m[lL]|TDS|SOS|Q\\s*\\d+\\s*H)\\b", RegexOption.IGNORE_CASE).find(line)?.range?.first
            val cutAt = volume?.range?.first ?: markerIdx ?: line.length
            val rawName = line.substring(0, cutAt).trim().replace(Regex("^(?:syrup|syp|syr)\\.?\\s+", RegexOption.IGNORE_CASE), "")
            MedicineDraft(
                name = rawName,
                dose = volume?.let { "${it.groupValues[1]} mL" }.orEmpty(),
                directions = line,
                start = date,
            )
        }
    }

    fun sampleInfo(med: Medicine, l10n: L10n): Pair<String, String>? {
        return when (med.name.trim().lowercase(Locale.US)) {
            "amlodipine" -> l10n.t(
                "यह दवा आम तौर पर बढ़े हुए ब्लड प्रेशर के लिए दी जाती है।",
                "Often used for high blood pressure.",
                "हे औषध सामान्यतः उच्च रक्तदाबासाठी दिले जाते.",
                "பொதுவாக உயர் இரத்த அழுத்தத்திற்குப் பயன்படுகிறது.",
            ) to l10n.t(
                "पैरों या टखनों में सूजन हो सकती है।",
                "Feet or ankles may swell.",
                "पायांना किंवा घोट्यांना सूज येऊ शकते.",
                "பாதம் அல்லது கணுக்காலில் வீக்கம் வரலாம்.",
            )
            "metformin" -> l10n.t(
                "यह दवा टाइप 2 डायबिटीज़ में शुगर नियंत्रित करने के लिए दी जाती है।",
                "Often used to manage blood sugar in type 2 diabetes.",
                "टाइप २ मधुमेहात साखर नियंत्रित करण्यासाठी वापरतात.",
                "வகை 2 நீரிழிவில் சர்க்கரை அளவைக் கட்டுப்படுத்தப் பயன்படுகிறது.",
            ) to l10n.t(
                "पेट खराब या दस्त हो सकते हैं।",
                "Stomach upset or diarrhea can occur.",
                "पोट बिघडणे किंवा जुलाब होऊ शकतात.",
                "வயிற்றுக் கோளாறு அல்லது வயிற்றுப்போக்கு ஏற்படலாம்.",
            )
            "atorvastatin" -> l10n.t(
                "यह दवा आम तौर पर कोलेस्ट्रॉल घटाने के लिए दी जाती है।",
                "Often used to lower cholesterol.",
                "कोलेस्टेरॉल कमी करण्यासाठी वापरतात.",
                "கொழுப்பின் அளவைக் குறைக்கப் பயன்படுகிறது.",
            ) to l10n.t(
                "दस्त हो सकते हैं।",
                "Diarrhea can occur.",
                "जुलाब होऊ शकतात.",
                "வயிற்றுப்போக்கு ஏற்படலாம்.",
            )
            else -> null
        }
    }
}
