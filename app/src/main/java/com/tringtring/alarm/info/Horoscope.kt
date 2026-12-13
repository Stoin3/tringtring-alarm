package com.tringtring.alarm.info

import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.Random

enum class ZodiacElement(val label: String, val colorTop: Long, val colorBottom: Long) {
    FIRE("Vuur", 0xFFFF9A5A, 0xFFE8456B),
    EARTH("Aarde", 0xFF9BD67A, 0xFF3E9A6E),
    AIR("Lucht", 0xFF8FD3FF, 0xFF6C7CFF),
    WATER("Water", 0xFF67E0D8, 0xFF2F6FD6),
}

/**
 * Westerse sterrenbeelden met Nederlandse namen. [startMonth]/[startDay] = eerste dag van het teken.
 * [glyphPath] is het symbool als SVG-padje op een 24x24 raster (lijntekening).
 */
enum class ZodiacSign(
    val dutchName: String,
    val startMonth: Int,
    val startDay: Int,
    val element: ZodiacElement,
    val glyphPath: String,
) {
    RAM("Ram", 3, 21, ZodiacElement.FIRE,
        "M12,21V10M12,10C12,5 9.5,3 6.8,3C4.6,3 3,4.6 3,6.8C3,8.8 4.4,10 6,10M12,10C12,5 14.5,3 17.2,3C19.4,3 21,4.6 21,6.8C21,8.8 19.6,10 18,10"),
    STIER("Stier", 4, 20, ZodiacElement.EARTH,
        "M3.5,3C4.5,7.5 7.5,9.5 12,9.5C16.5,9.5 19.5,7.5 20.5,3M12,9.5A5.8,5.8 0 1,0 12,21.1A5.8,5.8 0 1,0 12,9.5Z"),
    TWEELINGEN("Tweelingen", 5, 21, ZodiacElement.AIR,
        "M4,3.5C9,5.5 15,5.5 20,3.5M4,20.5C9,18.5 15,18.5 20,20.5M9,4.8V19.2M15,4.8V19.2"),
    KREEFT("Kreeft", 6, 21, ZodiacElement.WATER,
        "M7,6.2C11,2.8 17,3.3 21,7.2M7,6.2A2.8,2.8 0 1,0 7,11.8A2.8,2.8 0 1,0 7,6.2ZM17,17.8C13,21.2 7,20.7 3,16.8M17,12.2A2.8,2.8 0 1,0 17,17.8A2.8,2.8 0 1,0 17,12.2Z"),
    LEEUW("Leeuw", 7, 23, ZodiacElement.FIRE,
        "M8,11A3.6,3.6 0 1,0 8,18.2A3.6,3.6 0 1,0 8,11ZM11.6,14.6C11.6,10.5 9.2,8.8 9.2,6.4C9.2,4 11,2.6 13.2,2.6C15.6,2.6 17.2,4.2 17.2,6.6C17.2,10.2 14.2,13 14.2,17C14.2,19.6 15.8,21 17.8,21C19.4,21 20.4,20 21,19"),
    MAAGD("Maagd", 8, 23, ZodiacElement.EARTH,
        "M3,5.5C4.2,5.5 5,6.5 5,7.8V18M5,8.5C5,5.5 9,5.5 9,8.5V18M9,8.5C9,5.5 13,5.5 13,8.5V16.5C13,19 14.6,21 17.5,21M13,12.5C14.5,9.8 20,9.8 20,13.5C20,17.2 16.5,19.5 13.5,20.5"),
    WEEGSCHAAL("Weegschaal", 9, 23, ZodiacElement.AIR,
        "M3,20H21M3,16H8.5C6.6,14.6 6,12.8 6,11C6,7.7 8.7,5 12,5C15.3,5 18,7.7 18,11C18,12.8 17.4,14.6 15.5,16H21"),
    SCHORPIOEN("Schorpioen", 10, 23, ZodiacElement.WATER,
        "M2.5,5.5C3.7,5.5 4.5,6.5 4.5,7.8V18M4.5,8.5C4.5,5.5 8.5,5.5 8.5,8.5V18M8.5,8.5C8.5,5.5 12.5,5.5 12.5,8.5V17C12.5,19 14,20 16,20H20.5M18,17.5L20.8,20L18,22.5"),
    BOOGSCHUTTER("Boogschutter", 11, 22, ZodiacElement.FIRE,
        "M4,20L20,4M11.5,4H20V12.5M6.5,11L13,17.5"),
    STEENBOK("Steenbok", 12, 22, ZodiacElement.EARTH,
        "M3,5.5C4,5.5 4.8,6.2 5.2,7.2L8.2,16L11.2,5.5V15C11.2,19 13.2,21 16,21C18.6,21 20.6,19.2 20.6,16.8C20.6,14.4 18.8,12.8 16.6,12.8C14,12.8 12.2,15 11.2,18"),
    WATERMAN("Waterman", 1, 20, ZodiacElement.AIR,
        "M3,10L6,7L9,10L12,7L15,10L18,7L21,10M3,17L6,14L9,17L12,14L15,17L18,14L21,17"),
    VISSEN("Vissen", 2, 19, ZodiacElement.WATER,
        "M6,3C10.5,7 10.5,17 6,21M18,3C13.5,7 13.5,17 18,21M4.5,12H19.5");

    /** "21 mrt - 19 apr" */
    val rangeText: String
        get() {
            val next = entries[(ordinal + 1) % entries.size]
            val end = LocalDate.of(2001, next.startMonth, next.startDay).minusDays(1)
            return "$startDay ${MONTHS[startMonth - 1]} - ${end.dayOfMonth} ${MONTHS[end.monthValue - 1]}"
        }

    companion object {
        private val MONTHS = listOf("jan", "feb", "mrt", "apr", "mei", "jun", "jul", "aug", "sep", "okt", "nov", "dec")

        fun of(date: LocalDate): ZodiacSign {
            val md = date.monthValue * 100 + date.dayOfMonth
            return entries
                .sortedBy { it.startMonth * 100 + it.startDay }
                .lastOrNull { it.startMonth * 100 + it.startDay <= md }
                ?: STEENBOK // 1 t/m 19 januari
        }
    }
}

data class DailyHoroscope(
    val sign: ZodiacSign,
    val date: LocalDate,
    /** Twee à drie korte zinnen. */
    val text: String,
    val luckyNumber: Int,
    /** Thema van de dag, bijv. "Liefde". */
    val theme: String,
)

/** Offline dagelijkse horoscoop: deterministisch uit teken + datum, opgebouwd uit zinnenpools. */
object Horoscope {

    fun parseBirthDate(iso: String?): LocalDate? = try {
        iso?.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it.trim()) }
    } catch (e: DateTimeParseException) {
        null
    }

    fun signFor(birthDateIso: String?): ZodiacSign? = parseBirthDate(birthDateIso)?.let { ZodiacSign.of(it) }

    fun daily(sign: ZodiacSign, date: LocalDate = LocalDate.now()): DailyHoroscope {
        // java.util.Random is gespecificeerd en dus overal gelijk: zelfde teken + dag = zelfde tekst.
        val rnd = Random(sign.ordinal * 1_000_003L + date.toEpochDay() * 7_919L + 12_345L)
        val opener = ELEMENT_OPENERS.getValue(sign.element).pick(rnd)
        val energy = ENERGY.pick(rnd)
        val themeIsLove = rnd.nextBoolean()
        val middle = if (themeIsLove) LOVE.pick(rnd) else WORK.pick(rnd)
        val advice = ADVICE.pick(rnd)
        val sentences = if (rnd.nextInt(3) == 0) listOf(opener, middle, advice) else listOf(energy, middle, advice)
        return DailyHoroscope(
            sign = sign,
            date = date,
            text = sentences.joinToString(" "),
            luckyNumber = 1 + rnd.nextInt(49),
            theme = if (themeIsLove) "Liefde" else "Werk",
        )
    }

    private fun List<String>.pick(rnd: Random): String = this[rnd.nextInt(size)]

    private val ELEMENT_OPENERS = mapOf(
        ZodiacElement.FIRE to listOf(
            "Je innerlijke vuur brandt vandaag extra fel.",
            "Er zit vonk in de lucht, en jij bent degene die hem aansteekt.",
            "Je enthousiasme werkt vandaag aanstekelijk op iedereen om je heen.",
        ),
        ZodiacElement.EARTH to listOf(
            "Je staat vandaag stevig met beide benen op de grond.",
            "Rust en geduld zijn vandaag je grootste kracht.",
            "Kleine, praktische stappen brengen je vandaag verrassend ver.",
        ),
        ZodiacElement.AIR to listOf(
            "Je hoofd zit vol frisse ideeën die graag naar buiten willen.",
            "Een goed gesprek geeft je vandaag vleugels.",
            "Je nieuwsgierigheid leidt je vandaag naar iets moois.",
        ),
        ZodiacElement.WATER to listOf(
            "Je intuïtie is vandaag scherper dan ooit: luister ernaar.",
            "Je gevoel wijst je vandaag feilloos de weg.",
            "Er stroomt vandaag een kalme, warme energie door je dag.",
        ),
    )

    private val ENERGY = listOf(
        "Je wordt wakker met meer energie dan je verwacht.",
        "De ochtend begint rustig, maar tegen de middag kom je helemaal op stoom.",
        "Een korte wandeling doet vandaag wonderen voor je humeur.",
        "Je hebt vandaag een zeldzaam goed gevoel voor timing.",
        "Iets wat gisteren lastig leek, voelt vandaag ineens licht.",
        "Je straalt vandaag een rust uit waar anderen naar toe trekken.",
        "Vandaag is een uitstekende dag om iets nieuws te beginnen.",
        "Je lichaam vraagt om beweging: geef er gehoor aan en je vliegt door de dag.",
        "Een glimlach van een onbekende zet vandaag de toon.",
        "Je creativiteit piekt in de loop van de ochtend.",
        "De sterren geven je vandaag een flinke dosis doorzettingsvermogen.",
        "Je voelt je vandaag opvallend helder en gefocust.",
    )

    private val LOVE = listOf(
        "In de liefde kan een klein gebaar vandaag een groot verschil maken.",
        "Iemand denkt vandaag vaker aan je dan je zou vermoeden.",
        "Een onverwacht berichtje zorgt voor vlinders.",
        "Neem de tijd voor de mensen die je dierbaar zijn; het wordt gewaardeerd.",
        "Een eerlijk gesprek brengt jou en een geliefde dichter bij elkaar.",
        "Je charme is vandaag moeilijk te weerstaan.",
        "Vriendschap staat vandaag centraal: bel die ene persoon eens op.",
        "Een gedeelde lach is vandaag meer waard dan duizend woorden.",
        "Durf vandaag te laten zien wat je voelt.",
        "Er hangt romantiek in de lucht, ook al zit die in kleine dingen.",
        "Een compliment dat je geeft komt dubbel bij je terug.",
        "Samen iets lekkers eten maakt de avond extra gezellig.",
    )

    private val WORK = listOf(
        "Op het werk valt een puzzelstukje eindelijk op zijn plek.",
        "Je harde werk wordt vandaag opgemerkt door de juiste mensen.",
        "Een slim idee van jou krijgt vandaag de ruimte die het verdient.",
        "Begin met de lastigste taak; daarna gaat alles vanzelf.",
        "Samenwerken levert vandaag meer op dan alles alleen willen doen.",
        "Een uitgestelde klus blijkt sneller klaar dan gedacht.",
        "Je overzicht helpt anderen vandaag uit de brand.",
        "Een nieuwe kans dient zich aan: kijk goed om je heen.",
        "Je doorzettingsvermogen betaalt zich vandaag uit.",
        "Een korte pauze op het juiste moment levert je de beste ingeving op.",
        "Je bent vandaag extra overtuigend: perfect voor een belangrijk gesprek.",
        "Orde op je bureau brengt orde in je hoofd.",
    )

    private val ADVICE = listOf(
        "Advies: drink een groot glas water en gun jezelf een rustig ontbijt.",
        "Advies: zeg vandaag eens vaker ja tegen iets nieuws.",
        "Advies: schrijf drie dingen op waar je dankbaar voor bent.",
        "Advies: zet je telefoon even weg en kijk naar buiten.",
        "Advies: vertrouw op je eerste ingeving.",
        "Advies: doe vandaag iets liefs voor jezelf.",
        "Advies: maak een plan, maar laat ruimte voor verrassingen.",
        "Advies: neem de trap en neem de tijd.",
        "Advies: een kort dutje is vandaag geen luxe maar slim.",
        "Advies: zet je favoriete muziek op en dans even door de kamer.",
        "Advies: stel die ene vraag die je al een tijdje bezighoudt.",
        "Advies: ga op tijd naar bed, morgen word je je dankbaar.",
        "Advies: geniet van de kleine dingen, ze zijn groter dan je denkt.",
        "Advies: maak vandaag ruimte voor een frisse neus buiten.",
    )
}
