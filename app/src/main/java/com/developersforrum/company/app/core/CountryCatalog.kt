package com.developersforrum.company.app.core

import java.util.Locale

data class CountryItem(
    val isoCode: String,
    val name: String,
    val dialCode: String,
    val flagEmoji: String,
    val minNationalLength: Int,
    val maxNationalLength: Int
)

object CountryCatalog {

    private val rawEntries: List<CountryItem> by lazy {
        listOf(
            entry("AF", "Afghanistan", "93", 9, 9),
            entry("AX", "Aland Islands", "358", 6, 10),
            entry("AL", "Albania", "355", 8, 9),
            entry("DZ", "Algeria", "213", 9, 9),
            entry("AS", "American Samoa", "1684", 7, 7),
            entry("AD", "Andorra", "376", 6, 9),
            entry("AO", "Angola", "244", 9, 9),
            entry("AI", "Anguilla", "1264", 7, 7),
            entry("AG", "Antigua and Barbuda", "1268", 7, 7),
            entry("AR", "Argentina", "54", 10, 11),
            entry("AM", "Armenia", "374", 8, 8),
            entry("AW", "Aruba", "297", 7, 7),
            entry("AU", "Australia", "61", 9, 9),
            entry("AT", "Austria", "43", 7, 13),
            entry("AZ", "Azerbaijan", "994", 9, 9),
            entry("BS", "Bahamas", "1242", 7, 7),
            entry("BH", "Bahrain", "973", 8, 8),
            entry("BD", "Bangladesh", "880", 10, 10),
            entry("BB", "Barbados", "1246", 7, 7),
            entry("BY", "Belarus", "375", 9, 9),
            entry("BE", "Belgium", "32", 8, 9),
            entry("BZ", "Belize", "501", 7, 7),
            entry("BJ", "Benin", "229", 8, 8),
            entry("BM", "Bermuda", "1441", 7, 7),
            entry("BT", "Bhutan", "975", 8, 8),
            entry("BO", "Bolivia", "591", 8, 8),
            entry("BQ", "Bonaire, Sint Eustatius and Saba", "599", 7, 7),
            entry("BA", "Bosnia and Herzegovina", "387", 8, 9),
            entry("BW", "Botswana", "267", 7, 8),
            entry("BR", "Brazil", "55", 10, 11),
            entry("IO", "British Indian Ocean Territory", "246", 7, 7),
            entry("VG", "British Virgin Islands", "1284", 7, 7),
            entry("BN", "Brunei", "673", 7, 7),
            entry("BG", "Bulgaria", "359", 8, 9),
            entry("BF", "Burkina Faso", "226", 8, 8),
            entry("BI", "Burundi", "257", 8, 8),
            entry("CV", "Cabo Verde", "238", 7, 7),
            entry("KH", "Cambodia", "855", 8, 9),
            entry("CM", "Cameroon", "237", 9, 9),
            entry("CA", "Canada", "1", 10, 10),
            entry("KY", "Cayman Islands", "1345", 7, 7),
            entry("CF", "Central African Republic", "236", 8, 8),
            entry("TD", "Chad", "235", 8, 8),
            entry("CL", "Chile", "56", 9, 9),
            entry("CN", "China", "86", 11, 11),
            entry("CX", "Christmas Island", "61", 9, 9),
            entry("CC", "Cocos Islands", "61", 9, 9),
            entry("CO", "Colombia", "57", 10, 10),
            entry("KM", "Comoros", "269", 7, 7),
            entry("CD", "Congo (DRC)", "243", 9, 9),
            entry("CG", "Congo (Republic)", "242", 9, 9),
            entry("CK", "Cook Islands", "682", 5, 5),
            entry("CR", "Costa Rica", "506", 8, 8),
            entry("CI", "Cote d'Ivoire", "225", 10, 10),
            entry("HR", "Croatia", "385", 8, 9),
            entry("CU", "Cuba", "53", 8, 8),
            entry("CW", "Curacao", "599", 7, 8),
            entry("CY", "Cyprus", "357", 8, 8),
            entry("CZ", "Czechia", "420", 9, 9),
            entry("DK", "Denmark", "45", 8, 8),
            entry("DJ", "Djibouti", "253", 8, 8),
            entry("DM", "Dominica", "1767", 7, 7),
            entry("DO", "Dominican Republic", "1", 10, 10),
            entry("EC", "Ecuador", "593", 9, 9),
            entry("EG", "Egypt", "20", 10, 10),
            entry("SV", "El Salvador", "503", 8, 8),
            entry("GQ", "Equatorial Guinea", "240", 9, 9),
            entry("ER", "Eritrea", "291", 7, 7),
            entry("EE", "Estonia", "372", 7, 8),
            entry("SZ", "Eswatini", "268", 8, 8),
            entry("ET", "Ethiopia", "251", 9, 9),
            entry("FK", "Falkland Islands", "500", 5, 5),
            entry("FO", "Faroe Islands", "298", 6, 6),
            entry("FJ", "Fiji", "679", 7, 7),
            entry("FI", "Finland", "358", 6, 10),
            entry("FR", "France", "33", 9, 9),
            entry("GF", "French Guiana", "594", 9, 9),
            entry("PF", "French Polynesia", "689", 6, 8),
            entry("GA", "Gabon", "241", 7, 8),
            entry("GM", "Gambia", "220", 7, 7),
            entry("GE", "Georgia", "995", 9, 9),
            entry("DE", "Germany", "49", 7, 12),
            entry("GH", "Ghana", "233", 9, 9),
            entry("GI", "Gibraltar", "350", 8, 8),
            entry("GR", "Greece", "30", 10, 10),
            entry("GL", "Greenland", "299", 6, 6),
            entry("GD", "Grenada", "1473", 7, 7),
            entry("GP", "Guadeloupe", "590", 9, 9),
            entry("GU", "Guam", "1671", 7, 7),
            entry("GT", "Guatemala", "502", 8, 8),
            entry("GG", "Guernsey", "44", 10, 10),
            entry("GN", "Guinea", "224", 9, 9),
            entry("GW", "Guinea-Bissau", "245", 7, 9),
            entry("GY", "Guyana", "592", 7, 7),
            entry("HT", "Haiti", "509", 8, 8),
            entry("HN", "Honduras", "504", 8, 8),
            entry("HK", "Hong Kong", "852", 8, 8),
            entry("HU", "Hungary", "36", 8, 9),
            entry("IS", "Iceland", "354", 7, 7),
            entry("IN", "India", "91", 10, 10),
            entry("ID", "Indonesia", "62", 9, 12),
            entry("IR", "Iran", "98", 10, 10),
            entry("IQ", "Iraq", "964", 10, 10),
            entry("IE", "Ireland", "353", 9, 9),
            entry("IM", "Isle of Man", "44", 10, 10),
            entry("IL", "Israel", "972", 9, 9),
            entry("IT", "Italy", "39", 9, 10),
            entry("JM", "Jamaica", "1876", 7, 7),
            entry("JP", "Japan", "81", 10, 10),
            entry("JE", "Jersey", "44", 10, 10),
            entry("JO", "Jordan", "962", 9, 9),
            entry("KZ", "Kazakhstan", "7", 10, 10),
            entry("KE", "Kenya", "254", 9, 9),
            entry("KI", "Kiribati", "686", 5, 8),
            entry("KW", "Kuwait", "965", 8, 8),
            entry("KG", "Kyrgyzstan", "996", 9, 9),
            entry("LA", "Laos", "856", 8, 10),
            entry("LV", "Latvia", "371", 8, 8),
            entry("LB", "Lebanon", "961", 7, 8),
            entry("LS", "Lesotho", "266", 8, 8),
            entry("LR", "Liberia", "231", 7, 8),
            entry("LY", "Libya", "218", 9, 10),
            entry("LI", "Liechtenstein", "423", 7, 9),
            entry("LT", "Lithuania", "370", 8, 8),
            entry("LU", "Luxembourg", "352", 6, 11),
            entry("MO", "Macao", "853", 8, 8),
            entry("MG", "Madagascar", "261", 9, 9),
            entry("MW", "Malawi", "265", 9, 9),
            entry("MY", "Malaysia", "60", 9, 10),
            entry("MV", "Maldives", "960", 7, 7),
            entry("ML", "Mali", "223", 8, 8),
            entry("MT", "Malta", "356", 8, 8),
            entry("MH", "Marshall Islands", "692", 7, 7),
            entry("MQ", "Martinique", "596", 9, 9),
            entry("MR", "Mauritania", "222", 8, 8),
            entry("MU", "Mauritius", "230", 8, 8),
            entry("YT", "Mayotte", "262", 9, 9),
            entry("MX", "Mexico", "52", 10, 10),
            entry("FM", "Micronesia", "691", 7, 7),
            entry("MD", "Moldova", "373", 8, 8),
            entry("MC", "Monaco", "377", 8, 9),
            entry("MN", "Mongolia", "976", 8, 8),
            entry("ME", "Montenegro", "382", 8, 8),
            entry("MS", "Montserrat", "1664", 7, 7),
            entry("MA", "Morocco", "212", 9, 9),
            entry("MZ", "Mozambique", "258", 9, 9),
            entry("MM", "Myanmar", "95", 8, 10),
            entry("NA", "Namibia", "264", 8, 9),
            entry("NR", "Nauru", "674", 7, 7),
            entry("NP", "Nepal", "977", 10, 10),
            entry("NL", "Netherlands", "31", 9, 9),
            entry("NC", "New Caledonia", "687", 6, 6),
            entry("NZ", "New Zealand", "64", 8, 10),
            entry("NI", "Nicaragua", "505", 8, 8),
            entry("NE", "Niger", "227", 8, 8),
            entry("NG", "Nigeria", "234", 7, 10),
            entry("NU", "Niue", "683", 4, 4),
            entry("NF", "Norfolk Island", "672", 6, 6),
            entry("KP", "North Korea", "850", 8, 10),
            entry("MK", "North Macedonia", "389", 8, 8),
            entry("MP", "Northern Mariana Islands", "1670", 7, 7),
            entry("NO", "Norway", "47", 8, 8),
            entry("OM", "Oman", "968", 8, 8),
            entry("PK", "Pakistan", "92", 10, 10),
            entry("PW", "Palau", "680", 7, 7),
            entry("PS", "Palestine", "970", 9, 9),
            entry("PA", "Panama", "507", 8, 8),
            entry("PG", "Papua New Guinea", "675", 7, 8),
            entry("PY", "Paraguay", "595", 9, 9),
            entry("PE", "Peru", "51", 9, 9),
            entry("PH", "Philippines", "63", 10, 10),
            entry("PL", "Poland", "48", 9, 9),
            entry("PT", "Portugal", "351", 9, 9),
            entry("PR", "Puerto Rico", "1", 10, 10),
            entry("QA", "Qatar", "974", 8, 8),
            entry("RE", "Reunion", "262", 9, 9),
            entry("RO", "Romania", "40", 9, 9),
            entry("RU", "Russia", "7", 10, 10),
            entry("RW", "Rwanda", "250", 9, 9),
            entry("BL", "Saint Barthelemy", "590", 9, 9),
            entry("SH", "Saint Helena", "290", 4, 4),
            entry("KN", "Saint Kitts and Nevis", "1869", 7, 7),
            entry("LC", "Saint Lucia", "1758", 7, 7),
            entry("MF", "Saint Martin", "590", 9, 9),
            entry("PM", "Saint Pierre and Miquelon", "508", 6, 6),
            entry("VC", "Saint Vincent and the Grenadines", "1784", 7, 7),
            entry("WS", "Samoa", "685", 5, 7),
            entry("SM", "San Marino", "378", 6, 10),
            entry("ST", "Sao Tome and Principe", "239", 7, 7),
            entry("SA", "Saudi Arabia", "966", 9, 9),
            entry("SN", "Senegal", "221", 9, 9),
            entry("RS", "Serbia", "381", 8, 9),
            entry("SC", "Seychelles", "248", 7, 7),
            entry("SL", "Sierra Leone", "232", 8, 8),
            entry("SG", "Singapore", "65", 8, 8),
            entry("SX", "Sint Maarten", "1721", 7, 7),
            entry("SK", "Slovakia", "421", 9, 9),
            entry("SI", "Slovenia", "386", 8, 8),
            entry("SB", "Solomon Islands", "677", 5, 7),
            entry("SO", "Somalia", "252", 7, 9),
            entry("ZA", "South Africa", "27", 9, 9),
            entry("KR", "South Korea", "82", 9, 10),
            entry("SS", "South Sudan", "211", 9, 9),
            entry("ES", "Spain", "34", 9, 9),
            entry("LK", "Sri Lanka", "94", 9, 9),
            entry("SD", "Sudan", "249", 9, 9),
            entry("SR", "Suriname", "597", 6, 7),
            entry("SJ", "Svalbard and Jan Mayen", "47", 8, 8),
            entry("SE", "Sweden", "46", 7, 10),
            entry("CH", "Switzerland", "41", 9, 9),
            entry("SY", "Syria", "963", 9, 9),
            entry("TW", "Taiwan", "886", 9, 9),
            entry("TJ", "Tajikistan", "992", 9, 9),
            entry("TZ", "Tanzania", "255", 9, 9),
            entry("TH", "Thailand", "66", 9, 9),
            entry("TL", "Timor-Leste", "670", 7, 8),
            entry("TG", "Togo", "228", 8, 8),
            entry("TK", "Tokelau", "690", 4, 4),
            entry("TO", "Tonga", "676", 5, 7),
            entry("TT", "Trinidad and Tobago", "1868", 7, 7),
            entry("TN", "Tunisia", "216", 8, 8),
            entry("TR", "Turkey", "90", 10, 10),
            entry("TM", "Turkmenistan", "993", 8, 8),
            entry("TC", "Turks and Caicos Islands", "1649", 7, 7),
            entry("TV", "Tuvalu", "688", 5, 6),
            entry("UG", "Uganda", "256", 9, 9),
            entry("UA", "Ukraine", "380", 9, 9),
            entry("AE", "United Arab Emirates", "971", 9, 9),
            entry("GB", "United Kingdom", "44", 10, 10),
            entry("US", "United States", "1", 10, 10),
            entry("UY", "Uruguay", "598", 8, 8),
            entry("UZ", "Uzbekistan", "998", 9, 9),
            entry("VU", "Vanuatu", "678", 5, 7),
            entry("VA", "Vatican City", "39", 6, 10),
            entry("VE", "Venezuela", "58", 10, 10),
            entry("VN", "Vietnam", "84", 9, 10),
            entry("VI", "U.S. Virgin Islands", "1340", 7, 7),
            entry("WF", "Wallis and Futuna", "681", 6, 6),
            entry("YE", "Yemen", "967", 9, 9),
            entry("ZM", "Zambia", "260", 9, 9),
            entry("ZW", "Zimbabwe", "263", 9, 9)
        )
    }

    private val mccMap = mapOf(
        "621" to "NG", "639" to "KE", "620" to "GH", "655" to "ZA", "641" to "UG",
        "640" to "TZ", "635" to "RW", "636" to "ET", "602" to "EG", "604" to "MA",
        "310" to "US", "311" to "US", "312" to "US", "313" to "US", "316" to "US",
        "302" to "CA", "234" to "GB", "235" to "GB", "262" to "DE", "208" to "FR",
        "222" to "IT", "214" to "ES", "204" to "NL", "228" to "CH", "240" to "SE",
        "404" to "IN", "405" to "IN", "406" to "IN", "505" to "AU", "440" to "JP",
        "441" to "JP", "450" to "KR", "525" to "SG", "424" to "AE", "420" to "SA",
        "724" to "BR", "334" to "MX", "510" to "ID", "515" to "PH", "410" to "PK",
        "470" to "BD", "255" to "UA", "260" to "PL", "286" to "TR"
    )

    private val tzMap = mapOf(
        "Africa/Lagos" to "NG", "Africa/Nairobi" to "KE", "Africa/Accra" to "GH",
        "Africa/Johannesburg" to "ZA", "Africa/Kampala" to "UG", "Africa/Dar_es_Salaam" to "TZ",
        "Africa/Kigali" to "RW", "Africa/Addis_Ababa" to "ET", "Africa/Cairo" to "EG",
        "Africa/Casablanca" to "MA", "America/New_York" to "US", "America/Chicago" to "US",
        "America/Denver" to "US", "America/Los_Angeles" to "US", "America/Phoenix" to "US",
        "America/Toronto" to "CA", "America/Vancouver" to "CA", "America/Sao_Paulo" to "BR",
        "America/Mexico_City" to "MX", "Europe/London" to "GB", "Europe/Berlin" to "DE",
        "Europe/Paris" to "FR", "Europe/Rome" to "IT", "Europe/Madrid" to "ES",
        "Europe/Amsterdam" to "NL", "Europe/Zurich" to "CH", "Europe/Stockholm" to "SE",
        "Europe/Warsaw" to "PL", "Europe/Kiev" to "UA", "Europe/Kyiv" to "UA",
        "Europe/Istanbul" to "TR", "Asia/Kolkata" to "IN", "Asia/Calcutta" to "IN",
        "Asia/Tokyo" to "JP", "Asia/Seoul" to "KR", "Asia/Singapore" to "SG",
        "Asia/Dubai" to "AE", "Asia/Riyadh" to "SA", "Asia/Jakarta" to "ID",
        "Asia/Manila" to "PH", "Asia/Karachi" to "PK", "Asia/Dhaka" to "BD",
        "Australia/Sydney" to "AU", "Australia/Melbourne" to "AU", "Pacific/Auckland" to "NZ"
    )

    fun all(): List<CountryItem> = rawEntries

    fun findByIso(iso: String): CountryItem? {
        val target = iso.trim().uppercase(Locale.US)
        return rawEntries.firstOrNull { it.isoCode == target }
    }

    fun search(query: String): List<CountryItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return rawEntries
        val qLower = trimmed.lowercase(Locale.US)
        val qDigits = trimmed.filter { it.isDigit() }
        return rawEntries.filter { item ->
            item.name.lowercase(Locale.US).contains(qLower) ||
                item.isoCode.lowercase(Locale.US).contains(qLower) ||
                (qDigits.isNotEmpty() && item.dialCode.startsWith(qDigits))
        }
    }

    fun inferIsoFromSignals(
        networkIso: String,
        simIso: String,
        localeIso: String,
        timezoneId: String,
        mcc: String
    ): String {
        if (simIso.length == 2 && findByIso(simIso) != null) return simIso.uppercase(Locale.US)
        if (networkIso.length == 2 && findByIso(networkIso) != null) return networkIso.uppercase(Locale.US)
        if (mcc.length >= 3) {
            mccMap[mcc.substring(0, 3)]?.let { return it }
        }
        tzMap[timezoneId]?.let { return it }
        if (localeIso.length == 2 && findByIso(localeIso) != null) return localeIso.uppercase(Locale.US)
        return "NG"
    }

    private fun entry(
        iso: String,
        name: String,
        dial: String,
        minLen: Int,
        maxLen: Int
    ): CountryItem {
        return CountryItem(
            isoCode = iso,
            name = name,
            dialCode = dial,
            flagEmoji = isoToFlag(iso),
            minNationalLength = minLen,
            maxNationalLength = maxLen
        )
    }

    private fun isoToFlag(iso: String): String {
        val upper = iso.uppercase(Locale.US)
        if (upper.length != 2) return ""
        val first = Character.toChars(0x1F1E6 + (upper[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (upper[1] - 'A'))
        return String(first) + String(second)
    }
}
