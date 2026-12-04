package com.example.myqiblaprayer.domain

import java.util.Locale

data class ResolvedAuthority(
    val method: CalculationMethod,
    val label: String,
)

object AuthorityResolver {
    fun resolve(
        countryCode: String?,
        countryName: String?,
        latitude: Double,
        longitude: Double,
        overrideMethodId: Int = CalculationMethod.AUTOMATIC,
    ): ResolvedAuthority {
        if (overrideMethodId >= 0) {
            val method = CalculationMethod.fromId(overrideMethodId) ?: CalculationMethod.MWL
            return ResolvedAuthority(method, method.displayName)
        }
        return automatic(countryCode, countryName, latitude, longitude)
    }

    fun automatic(
        countryCode: String?,
        countryName: String?,
        latitude: Double,
        longitude: Double,
    ): ResolvedAuthority {
        val code = countryCode?.trim()?.uppercase(Locale.US)?.takeIf { it.length == 2 }
        if (code != null) {
            SPECIAL[code]?.let { return it }
            return ResolvedAuthority(
                CalculationMethod.MWL,
                labelWithPlace(CalculationMethod.MWL.displayName, countryName),
            )
        }
        val method = fromCoordinates(latitude, longitude)
        return ResolvedAuthority(method, method.displayName)
    }

    private fun fromCoordinates(latitude: Double, longitude: Double): CalculationMethod {
        if (latitude in 1.15..1.48 && longitude in 103.6..104.1) return CalculationMethod.MUIS
        if (latitude in 4.0..5.2 && longitude in 114.0..115.5) return CalculationMethod.MUIS
        if (latitude in 0.85..7.4 && longitude in 99.6..119.3) return CalculationMethod.JAKIM
        if (latitude in -11.0..6.2 && longitude in 95.0..141.0) return CalculationMethod.KEMENAG
        if (latitude in 22.5..26.5 && longitude in 51.0..56.5) return CalculationMethod.GULF
        if (latitude in 16.0..32.2 && longitude in 34.5..55.7) return CalculationMethod.MAKKAH
        if (latitude in 35.8..42.2 && longitude in 26.0..44.8) return CalculationMethod.DIYANET
        if (latitude in 14.0..83.0 && longitude in -168.0..-52.0) return CalculationMethod.ISNA
        return CalculationMethod.MWL
    }

    private fun labelWithPlace(methodLabel: String, countryName: String?): String {
        val place = countryName?.trim().orEmpty()
        if (place.isEmpty()) return methodLabel
        return "$methodLabel ($place)"
    }

    private val SPECIAL: Map<String, ResolvedAuthority> = mapOf(
        "SG" to ResolvedAuthority(CalculationMethod.MUIS, "MUIS (Singapore)"),
        "MY" to ResolvedAuthority(CalculationMethod.JAKIM, "JAKIM (Malaysia)"),
        "ID" to ResolvedAuthority(CalculationMethod.KEMENAG, "Kemenag (Indonesia)"),
        "BN" to ResolvedAuthority(CalculationMethod.MUIS, "MUIS (Brunei)"),
        "AE" to ResolvedAuthority(CalculationMethod.GULF, "Gulf / Dubai (UAE)"),
        "BH" to ResolvedAuthority(CalculationMethod.GULF, "Gulf / Dubai (Bahrain)"),
        "OM" to ResolvedAuthority(CalculationMethod.GULF, "Gulf / Dubai (Oman)"),
        "SA" to ResolvedAuthority(CalculationMethod.MAKKAH, "Umm al-Qura (Makkah)"),
        "YE" to ResolvedAuthority(CalculationMethod.MAKKAH, "Umm al-Qura (Makkah)"),
        "QA" to ResolvedAuthority(CalculationMethod.QATAR, "Qatar"),
        "KW" to ResolvedAuthority(CalculationMethod.KUWAIT, "Kuwait"),
        "JO" to ResolvedAuthority(CalculationMethod.JORDAN, "Jordan (Awqaf)"),
        "EG" to ResolvedAuthority(CalculationMethod.EGYPT, "Egyptian General Authority"),
        "SD" to ResolvedAuthority(CalculationMethod.EGYPT, "Egyptian General Authority"),
        "LY" to ResolvedAuthority(CalculationMethod.EGYPT, "Egyptian General Authority"),
        "DZ" to ResolvedAuthority(CalculationMethod.ALGERIA, "Algeria"),
        "TN" to ResolvedAuthority(CalculationMethod.TUNISIA, "Tunisia"),
        "MA" to ResolvedAuthority(CalculationMethod.MOROCCO, "Morocco"),
        "TR" to ResolvedAuthority(CalculationMethod.DIYANET, "Diyanet (Turkey)"),
        "FR" to ResolvedAuthority(CalculationMethod.FRANCE, "UOIF (France)"),
        "RU" to ResolvedAuthority(CalculationMethod.RUSSIA, "Spiritual Administration of Russia"),
        "IR" to ResolvedAuthority(CalculationMethod.TEHRAN, "University of Tehran"),
        "US" to ResolvedAuthority(CalculationMethod.ISNA, "ISNA (North America)"),
        "CA" to ResolvedAuthority(CalculationMethod.ISNA, "ISNA (North America)"),
        "MX" to ResolvedAuthority(CalculationMethod.ISNA, "ISNA (North America)"),
        "PK" to ResolvedAuthority(CalculationMethod.KARACHI, "University of Karachi"),
        "IN" to ResolvedAuthority(CalculationMethod.KARACHI, "University of Karachi"),
        "BD" to ResolvedAuthority(CalculationMethod.KARACHI, "University of Karachi"),
        "AF" to ResolvedAuthority(CalculationMethod.KARACHI, "University of Karachi"),
        "LK" to ResolvedAuthority(CalculationMethod.KARACHI, "University of Karachi"),
        "NP" to ResolvedAuthority(CalculationMethod.KARACHI, "University of Karachi"),
        "JP" to ResolvedAuthority(CalculationMethod.MWL, "Muslim World League (Japan)"),
        "KR" to ResolvedAuthority(CalculationMethod.MWL, "Muslim World League (South Korea)"),
        "CN" to ResolvedAuthority(CalculationMethod.MWL, "Muslim World League (China)"),
        "TW" to ResolvedAuthority(CalculationMethod.MWL, "Muslim World League (Taiwan)"),
        "HK" to ResolvedAuthority(CalculationMethod.MWL, "Muslim World League (Hong Kong)"),
        "TH" to ResolvedAuthority(CalculationMethod.MWL, "Muslim World League (Thailand)"),
        "VN" to ResolvedAuthority(CalculationMethod.MWL, "Muslim World League (Vietnam)"),
        "PH" to ResolvedAuthority(CalculationMethod.MWL, "Muslim World League (Philippines)"),
        "AU" to ResolvedAuthority(CalculationMethod.MWL, "Muslim World League (Australia)"),
        "NZ" to ResolvedAuthority(CalculationMethod.MWL, "Muslim World League (New Zealand)"),
        "GB" to ResolvedAuthority(CalculationMethod.MWL, "Muslim World League (United Kingdom)"),
        "UK" to ResolvedAuthority(CalculationMethod.MWL, "Muslim World League (United Kingdom)"),
        "IE" to ResolvedAuthority(CalculationMethod.MWL, "Muslim World League (Ireland)"),
    )
}
