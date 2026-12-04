package com.example.myqiblaprayer.domain

/**
 * AlAdhan calculation methods. [school] is 0 for Shafi'i Asr and 1 for Hanafi Asr.
 * Gulf / Dubai uses method 8, which is the regional Gulf standard the API exposes for the UAE.
 */
enum class CalculationMethod(
    val id: Int,
    val displayName: String,
    val school: Int = 0,
) {
    KARACHI(1, "University of Karachi", school = 1),
    ISNA(2, "ISNA (North America)"),
    MWL(3, "Muslim World League"),
    MAKKAH(4, "Umm al-Qura (Makkah)"),
    EGYPT(5, "Egyptian General Authority"),
    TEHRAN(7, "University of Tehran"),
    GULF(8, "Gulf / Dubai"),
    KUWAIT(9, "Kuwait"),
    QATAR(10, "Qatar"),
    MUIS(11, "MUIS (Singapore)"),
    FRANCE(12, "UOIF (France)"),
    DIYANET(13, "Diyanet (Turkey)"),
    RUSSIA(14, "Spiritual Administration of Russia"),
    MOONSIGHTING(15, "Moonsighting Committee"),
    JAKIM(17, "JAKIM (Malaysia)"),
    TUNISIA(18, "Tunisia"),
    ALGERIA(19, "Algeria"),
    KEMENAG(20, "Kemenag (Indonesia)"),
    MOROCCO(21, "Morocco"),
    JORDAN(23, "Jordan (Awqaf)"),
    ;

    companion object {
        const val AUTOMATIC = -1

        val pickerOrder: List<CalculationMethod> = listOf(
            MUIS,
            JAKIM,
            KEMENAG,
            MWL,
            ISNA,
            MAKKAH,
            GULF,
            EGYPT,
            KARACHI,
            DIYANET,
            KUWAIT,
            QATAR,
            FRANCE,
            MOONSIGHTING,
            RUSSIA,
            TEHRAN,
            TUNISIA,
            ALGERIA,
            MOROCCO,
            JORDAN,
        )

        fun fromId(id: Int): CalculationMethod? = entries.firstOrNull { it.id == id }
    }
}
