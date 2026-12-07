#include "devhub/devhub_countries.hpp"

#include <algorithm>
#include <cctype>
#include <unordered_map>

namespace devhub::countries {

namespace {

std::string to_upper(std::string s) {
    for (char& c : s) c = static_cast<char>(std::toupper(static_cast<unsigned char>(c)));
    return s;
}

std::string to_lower(std::string s) {
    for (char& c : s) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    return s;
}

struct RawCountry {
    const char* iso;
    const char* name;
    const char* dial;
    uint8_t min_len;
    uint8_t max_len;
};

constexpr RawCountry kRawCountries[] = {
    {"AF", "Afghanistan", "93", 9, 9},
    {"AX", "Aland Islands", "358", 6, 10},
    {"AL", "Albania", "355", 8, 9},
    {"DZ", "Algeria", "213", 9, 9},
    {"AS", "American Samoa", "1684", 7, 7},
    {"AD", "Andorra", "376", 6, 9},
    {"AO", "Angola", "244", 9, 9},
    {"AI", "Anguilla", "1264", 7, 7},
    {"AG", "Antigua and Barbuda", "1268", 7, 7},
    {"AR", "Argentina", "54", 10, 11},
    {"AM", "Armenia", "374", 8, 8},
    {"AW", "Aruba", "297", 7, 7},
    {"AU", "Australia", "61", 9, 9},
    {"AT", "Austria", "43", 7, 13},
    {"AZ", "Azerbaijan", "994", 9, 9},
    {"BS", "Bahamas", "1242", 7, 7},
    {"BH", "Bahrain", "973", 8, 8},
    {"BD", "Bangladesh", "880", 10, 10},
    {"BB", "Barbados", "1246", 7, 7},
    {"BY", "Belarus", "375", 9, 9},
    {"BE", "Belgium", "32", 8, 9},
    {"BZ", "Belize", "501", 7, 7},
    {"BJ", "Benin", "229", 8, 8},
    {"BM", "Bermuda", "1441", 7, 7},
    {"BT", "Bhutan", "975", 8, 8},
    {"BO", "Bolivia", "591", 8, 8},
    {"BQ", "Bonaire, Sint Eustatius and Saba", "599", 7, 7},
    {"BA", "Bosnia and Herzegovina", "387", 8, 9},
    {"BW", "Botswana", "267", 7, 8},
    {"BR", "Brazil", "55", 10, 11},
    {"IO", "British Indian Ocean Territory", "246", 7, 7},
    {"VG", "British Virgin Islands", "1284", 7, 7},
    {"BN", "Brunei", "673", 7, 7},
    {"BG", "Bulgaria", "359", 8, 9},
    {"BF", "Burkina Faso", "226", 8, 8},
    {"BI", "Burundi", "257", 8, 8},
    {"CV", "Cabo Verde", "238", 7, 7},
    {"KH", "Cambodia", "855", 8, 9},
    {"CM", "Cameroon", "237", 9, 9},
    {"CA", "Canada", "1", 10, 10},
    {"KY", "Cayman Islands", "1345", 7, 7},
    {"CF", "Central African Republic", "236", 8, 8},
    {"TD", "Chad", "235", 8, 8},
    {"CL", "Chile", "56", 9, 9},
    {"CN", "China", "86", 11, 11},
    {"CX", "Christmas Island", "61", 9, 9},
    {"CC", "Cocos Islands", "61", 9, 9},
    {"CO", "Colombia", "57", 10, 10},
    {"KM", "Comoros", "269", 7, 7},
    {"CD", "Congo (DRC)", "243", 9, 9},
    {"CG", "Congo (Republic)", "242", 9, 9},
    {"CK", "Cook Islands", "682", 5, 5},
    {"CR", "Costa Rica", "506", 8, 8},
    {"CI", "Cote d'Ivoire", "225", 10, 10},
    {"HR", "Croatia", "385", 8, 9},
    {"CU", "Cuba", "53", 8, 8},
    {"CW", "Curacao", "599", 7, 8},
    {"CY", "Cyprus", "357", 8, 8},
    {"CZ", "Czechia", "420", 9, 9},
    {"DK", "Denmark", "45", 8, 8},
    {"DJ", "Djibouti", "253", 8, 8},
    {"DM", "Dominica", "1767", 7, 7},
    {"DO", "Dominican Republic", "1", 10, 10},
    {"EC", "Ecuador", "593", 9, 9},
    {"EG", "Egypt", "20", 10, 10},
    {"SV", "El Salvador", "503", 8, 8},
    {"GQ", "Equatorial Guinea", "240", 9, 9},
    {"ER", "Eritrea", "291", 7, 7},
    {"EE", "Estonia", "372", 7, 8},
    {"SZ", "Eswatini", "268", 8, 8},
    {"ET", "Ethiopia", "251", 9, 9},
    {"FK", "Falkland Islands", "500", 5, 5},
    {"FO", "Faroe Islands", "298", 6, 6},
    {"FJ", "Fiji", "679", 7, 7},
    {"FI", "Finland", "358", 6, 10},
    {"FR", "France", "33", 9, 9},
    {"GF", "French Guiana", "594", 9, 9},
    {"PF", "French Polynesia", "689", 6, 8},
    {"GA", "Gabon", "241", 7, 8},
    {"GM", "Gambia", "220", 7, 7},
    {"GE", "Georgia", "995", 9, 9},
    {"DE", "Germany", "49", 7, 12},
    {"GH", "Ghana", "233", 9, 9},
    {"GI", "Gibraltar", "350", 8, 8},
    {"GR", "Greece", "30", 10, 10},
    {"GL", "Greenland", "299", 6, 6},
    {"GD", "Grenada", "1473", 7, 7},
    {"GP", "Guadeloupe", "590", 9, 9},
    {"GU", "Guam", "1671", 7, 7},
    {"GT", "Guatemala", "502", 8, 8},
    {"GG", "Guernsey", "44", 10, 10},
    {"GN", "Guinea", "224", 9, 9},
    {"GW", "Guinea-Bissau", "245", 7, 9},
    {"GY", "Guyana", "592", 7, 7},
    {"HT", "Haiti", "509", 8, 8},
    {"HN", "Honduras", "504", 8, 8},
    {"HK", "Hong Kong", "852", 8, 8},
    {"HU", "Hungary", "36", 8, 9},
    {"IS", "Iceland", "354", 7, 7},
    {"IN", "India", "91", 10, 10},
    {"ID", "Indonesia", "62", 9, 12},
    {"IR", "Iran", "98", 10, 10},
    {"IQ", "Iraq", "964", 10, 10},
    {"IE", "Ireland", "353", 9, 9},
    {"IM", "Isle of Man", "44", 10, 10},
    {"IL", "Israel", "972", 9, 9},
    {"IT", "Italy", "39", 9, 10},
    {"JM", "Jamaica", "1876", 7, 7},
    {"JP", "Japan", "81", 10, 10},
    {"JE", "Jersey", "44", 10, 10},
    {"JO", "Jordan", "962", 9, 9},
    {"KZ", "Kazakhstan", "7", 10, 10},
    {"KE", "Kenya", "254", 9, 9},
    {"KI", "Kiribati", "686", 5, 8},
    {"KW", "Kuwait", "965", 8, 8},
    {"KG", "Kyrgyzstan", "996", 9, 9},
    {"LA", "Laos", "856", 8, 10},
    {"LV", "Latvia", "371", 8, 8},
    {"LB", "Lebanon", "961", 7, 8},
    {"LS", "Lesotho", "266", 8, 8},
    {"LR", "Liberia", "231", 7, 8},
    {"LY", "Libya", "218", 9, 10},
    {"LI", "Liechtenstein", "423", 7, 9},
    {"LT", "Lithuania", "370", 8, 8},
    {"LU", "Luxembourg", "352", 6, 11},
    {"MO", "Macao", "853", 8, 8},
    {"MG", "Madagascar", "261", 9, 9},
    {"MW", "Malawi", "265", 9, 9},
    {"MY", "Malaysia", "60", 9, 10},
    {"MV", "Maldives", "960", 7, 7},
    {"ML", "Mali", "223", 8, 8},
    {"MT", "Malta", "356", 8, 8},
    {"MH", "Marshall Islands", "692", 7, 7},
    {"MQ", "Martinique", "596", 9, 9},
    {"MR", "Mauritania", "222", 8, 8},
    {"MU", "Mauritius", "230", 8, 8},
    {"YT", "Mayotte", "262", 9, 9},
    {"MX", "Mexico", "52", 10, 10},
    {"FM", "Micronesia", "691", 7, 7},
    {"MD", "Moldova", "373", 8, 8},
    {"MC", "Monaco", "377", 8, 9},
    {"MN", "Mongolia", "976", 8, 8},
    {"ME", "Montenegro", "382", 8, 8},
    {"MS", "Montserrat", "1664", 7, 7},
    {"MA", "Morocco", "212", 9, 9},
    {"MZ", "Mozambique", "258", 9, 9},
    {"MM", "Myanmar", "95", 8, 10},
    {"NA", "Namibia", "264", 8, 9},
    {"NR", "Nauru", "674", 7, 7},
    {"NP", "Nepal", "977", 10, 10},
    {"NL", "Netherlands", "31", 9, 9},
    {"NC", "New Caledonia", "687", 6, 6},
    {"NZ", "New Zealand", "64", 8, 10},
    {"NI", "Nicaragua", "505", 8, 8},
    {"NE", "Niger", "227", 8, 8},
    {"NG", "Nigeria", "234", 7, 10},
    {"NU", "Niue", "683", 4, 4},
    {"NF", "Norfolk Island", "672", 6, 6},
    {"KP", "North Korea", "850", 8, 10},
    {"MK", "North Macedonia", "389", 8, 8},
    {"MP", "Northern Mariana Islands", "1670", 7, 7},
    {"NO", "Norway", "47", 8, 8},
    {"OM", "Oman", "968", 8, 8},
    {"PK", "Pakistan", "92", 10, 10},
    {"PW", "Palau", "680", 7, 7},
    {"PS", "Palestine", "970", 9, 9},
    {"PA", "Panama", "507", 8, 8},
    {"PG", "Papua New Guinea", "675", 7, 8},
    {"PY", "Paraguay", "595", 9, 9},
    {"PE", "Peru", "51", 9, 9},
    {"PH", "Philippines", "63", 10, 10},
    {"PL", "Poland", "48", 9, 9},
    {"PT", "Portugal", "351", 9, 9},
    {"PR", "Puerto Rico", "1", 10, 10},
    {"QA", "Qatar", "974", 8, 8},
    {"RE", "Reunion", "262", 9, 9},
    {"RO", "Romania", "40", 9, 9},
    {"RU", "Russia", "7", 10, 10},
    {"RW", "Rwanda", "250", 9, 9},
    {"BL", "Saint Barthelemy", "590", 9, 9},
    {"SH", "Saint Helena", "290", 4, 4},
    {"KN", "Saint Kitts and Nevis", "1869", 7, 7},
    {"LC", "Saint Lucia", "1758", 7, 7},
    {"MF", "Saint Martin", "590", 9, 9},
    {"PM", "Saint Pierre and Miquelon", "508", 6, 6},
    {"VC", "Saint Vincent and the Grenadines", "1784", 7, 7},
    {"WS", "Samoa", "685", 5, 7},
    {"SM", "San Marino", "378", 6, 10},
    {"ST", "Sao Tome and Principe", "239", 7, 7},
    {"SA", "Saudi Arabia", "966", 9, 9},
    {"SN", "Senegal", "221", 9, 9},
    {"RS", "Serbia", "381", 8, 9},
    {"SC", "Seychelles", "248", 7, 7},
    {"SL", "Sierra Leone", "232", 8, 8},
    {"SG", "Singapore", "65", 8, 8},
    {"SX", "Sint Maarten", "1721", 7, 7},
    {"SK", "Slovakia", "421", 9, 9},
    {"SI", "Slovenia", "386", 8, 8},
    {"SB", "Solomon Islands", "677", 5, 7},
    {"SO", "Somalia", "252", 7, 9},
    {"ZA", "South Africa", "27", 9, 9},
    {"KR", "South Korea", "82", 9, 10},
    {"SS", "South Sudan", "211", 9, 9},
    {"ES", "Spain", "34", 9, 9},
    {"LK", "Sri Lanka", "94", 9, 9},
    {"SD", "Sudan", "249", 9, 9},
    {"SR", "Suriname", "597", 6, 7},
    {"SJ", "Svalbard and Jan Mayen", "47", 8, 8},
    {"SE", "Sweden", "46", 7, 10},
    {"CH", "Switzerland", "41", 9, 9},
    {"SY", "Syria", "963", 9, 9},
    {"TW", "Taiwan", "886", 9, 9},
    {"TJ", "Tajikistan", "992", 9, 9},
    {"TZ", "Tanzania", "255", 9, 9},
    {"TH", "Thailand", "66", 9, 9},
    {"TL", "Timor-Leste", "670", 7, 8},
    {"TG", "Togo", "228", 8, 8},
    {"TK", "Tokelau", "690", 4, 4},
    {"TO", "Tonga", "676", 5, 7},
    {"TT", "Trinidad and Tobago", "1868", 7, 7},
    {"TN", "Tunisia", "216", 8, 8},
    {"TR", "Turkey", "90", 10, 10},
    {"TM", "Turkmenistan", "993", 8, 8},
    {"TC", "Turks and Caicos Islands", "1649", 7, 7},
    {"TV", "Tuvalu", "688", 5, 6},
    {"UG", "Uganda", "256", 9, 9},
    {"UA", "Ukraine", "380", 9, 9},
    {"AE", "United Arab Emirates", "971", 9, 9},
    {"GB", "United Kingdom", "44", 10, 10},
    {"US", "United States", "1", 10, 10},
    {"UY", "Uruguay", "598", 8, 8},
    {"UZ", "Uzbekistan", "998", 9, 9},
    {"VU", "Vanuatu", "678", 5, 7},
    {"VA", "Vatican City", "39", 6, 10},
    {"VE", "Venezuela", "58", 10, 10},
    {"VN", "Vietnam", "84", 9, 10},
    {"VI", "U.S. Virgin Islands", "1340", 7, 7},
    {"WF", "Wallis and Futuna", "681", 6, 6},
    {"YE", "Yemen", "967", 9, 9},
    {"ZM", "Zambia", "260", 9, 9},
    {"ZW", "Zimbabwe", "263", 9, 9}
};

const std::unordered_map<std::string, std::string>& mcc_to_iso() {
    static const std::unordered_map<std::string, std::string> kMap = {
        {"621", "NG"}, {"639", "KE"}, {"620", "GH"}, {"655", "ZA"}, {"641", "UG"},
        {"640", "TZ"}, {"635", "RW"}, {"636", "ET"}, {"602", "EG"}, {"604", "MA"},
        {"310", "US"}, {"311", "US"}, {"312", "US"}, {"313", "US"}, {"316", "US"},
        {"302", "CA"}, {"234", "GB"}, {"235", "GB"}, {"262", "DE"}, {"208", "FR"},
        {"222", "IT"}, {"214", "ES"}, {"204", "NL"}, {"228", "CH"}, {"240", "SE"},
        {"404", "IN"}, {"405", "IN"}, {"406", "IN"}, {"505", "AU"}, {"440", "JP"},
        {"441", "JP"}, {"450", "KR"}, {"525", "SG"}, {"424", "AE"}, {"420", "SA"},
        {"724", "BR"}, {"334", "MX"}, {"510", "ID"}, {"515", "PH"}, {"410", "PK"},
        {"470", "BD"}, {"255", "UA"}, {"260", "PL"}, {"286", "TR"}
    };
    return kMap;
}

const std::unordered_map<std::string, std::string>& timezone_to_iso() {
    static const std::unordered_map<std::string, std::string> kMap = {
        {"Africa/Lagos", "NG"}, {"Africa/Nairobi", "KE"}, {"Africa/Accra", "GH"},
        {"Africa/Johannesburg", "ZA"}, {"Africa/Kampala", "UG"}, {"Africa/Dar_es_Salaam", "TZ"},
        {"Africa/Kigali", "RW"}, {"Africa/Addis_Ababa", "ET"}, {"Africa/Cairo", "EG"},
        {"Africa/Casablanca", "MA"}, {"America/New_York", "US"}, {"America/Chicago", "US"},
        {"America/Denver", "US"}, {"America/Los_Angeles", "US"}, {"America/Phoenix", "US"},
        {"America/Toronto", "CA"}, {"America/Vancouver", "CA"}, {"America/Sao_Paulo", "BR"},
        {"America/Mexico_City", "MX"}, {"Europe/London", "GB"}, {"Europe/Berlin", "DE"},
        {"Europe/Paris", "FR"}, {"Europe/Rome", "IT"}, {"Europe/Madrid", "ES"},
        {"Europe/Amsterdam", "NL"}, {"Europe/Zurich", "CH"}, {"Europe/Stockholm", "SE"},
        {"Europe/Warsaw", "PL"}, {"Europe/Kiev", "UA"}, {"Europe/Kyiv", "UA"},
        {"Europe/Istanbul", "TR"}, {"Asia/Kolkata", "IN"}, {"Asia/Calcutta", "IN"},
        {"Asia/Tokyo", "JP"}, {"Asia/Seoul", "KR"}, {"Asia/Singapore", "SG"},
        {"Asia/Dubai", "AE"}, {"Asia/Riyadh", "SA"}, {"Asia/Jakarta", "ID"},
        {"Asia/Manila", "PH"}, {"Asia/Karachi", "PK"}, {"Asia/Dhaka", "BD"},
        {"Australia/Sydney", "AU"}, {"Australia/Melbourne", "AU"}, {"Pacific/Auckland", "NZ"}
    };
    return kMap;
}

} // namespace

std::string iso_to_flag(const std::string& iso_code) {
    if (iso_code.size() != 2) return "";
    std::string upper = to_upper(iso_code);
    if (upper[0] < 'A' || upper[0] > 'Z' || upper[1] < 'A' || upper[1] > 'Z') return "";

    auto encode_regional = [](char ch) -> std::string {
        uint32_t cp = 0x1F1E6u + static_cast<uint32_t>(ch - 'A');
        std::string utf8;
        utf8.push_back(static_cast<char>(0xF0u | ((cp >> 18) & 0x07u)));
        utf8.push_back(static_cast<char>(0x80u | ((cp >> 12) & 0x3Fu)));
        utf8.push_back(static_cast<char>(0x80u | ((cp >> 6) & 0x3Fu)));
        utf8.push_back(static_cast<char>(0x80u | (cp & 0x3Fu)));
        return utf8;
    };

    return encode_regional(upper[0]) + encode_regional(upper[1]);
}

const std::vector<CountryRecord>& all_countries() {
    static const std::vector<CountryRecord> kList = []() {
        std::vector<CountryRecord> vec;
        vec.reserve(sizeof(kRawCountries) / sizeof(kRawCountries[0]));
        for (const auto& r : kRawCountries) {
            vec.push_back(CountryRecord{
                r.iso,
                r.name,
                r.dial,
                iso_to_flag(r.iso),
                r.min_len,
                r.max_len
            });
        }
        return vec;
    }();
    return kList;
}

std::vector<CountryRecord> search_countries(const std::string& query) {
    std::string q = to_lower(query);
    // Trim leading '+' for dial-code matching
    std::string q_digits;
    for (char c : query) {
        if (std::isdigit(static_cast<unsigned char>(c))) q_digits.push_back(c);
    }

    const auto& list = all_countries();
    if (q.empty()) return list;

    std::vector<CountryRecord> out;
    for (const auto& c : list) {
        std::string name_l = to_lower(c.name);
        std::string iso_l = to_lower(c.iso_code);
        bool match_name = name_l.find(q) != std::string::npos;
        bool match_iso = iso_l.find(q) != std::string::npos;
        bool match_dial = !q_digits.empty() && c.dial_code.rfind(q_digits, 0) == 0;
        if (match_name || match_iso || match_dial) {
            out.push_back(c);
        }
    }
    return out;
}

std::optional<CountryRecord> find_by_iso(const std::string& iso_code) {
    std::string target = to_upper(iso_code);
    for (const auto& c : all_countries()) {
        if (c.iso_code == target) return c;
    }
    return std::nullopt;
}

CountryRecord infer_country_from_signals(const DeviceSignalInput& signals) {
    // Signal priority: SIM country > Network carrier country > MCC > Timezone > Locale > Default NG
    if (signals.sim_country_iso.size() == 2) {
        if (auto c = find_by_iso(signals.sim_country_iso)) return *c;
    }
    if (signals.network_country_iso.size() == 2) {
        if (auto c = find_by_iso(signals.network_country_iso)) return *c;
    }
    if (signals.mcc.size() >= 3) {
        const auto& m = mcc_to_iso();
        auto it = m.find(signals.mcc.substr(0, 3));
        if (it != m.end()) {
            if (auto c = find_by_iso(it->second)) return *c;
        }
    }
    if (!signals.timezone_id.empty()) {
        const auto& tz = timezone_to_iso();
        auto it = tz.find(signals.timezone_id);
        if (it != tz.end()) {
            if (auto c = find_by_iso(it->second)) return *c;
        }
    }
    if (signals.locale_country_iso.size() == 2) {
        if (auto c = find_by_iso(signals.locale_country_iso)) return *c;
    }
    return find_by_iso("NG").value_or(all_countries().front());
}

} // namespace devhub::countries
