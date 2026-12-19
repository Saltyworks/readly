package com.okezuka.reader.translate

import com.google.mlkit.nl.translate.TranslateLanguage

data class Language(val code: String, val name: String, val native: String = "") {
    val flag: String get() = Languages.flag(code)
    val onDeviceCode: String? get() = Languages.toMlKit(code)
}

/** Languages offered by Google Translate (codes as used by translate.googleapis.com). */
object Languages {
    private val raw = """
af Afrikaans|sq Albanian|am Amharic|ar Arabic|العربية|hy Armenian|as Assamese|ay Aymara|az Azerbaijani|Azərbaycan|bm Bambara|eu Basque|be Belarusian|bn Bengali|বাংলা|bho Bhojpuri|bs Bosnian|Bosanski|bg Bulgarian|Български|ca Catalan|Català|ceb Cebuano|ny Chichewa|zh-CN Chinese (Simplified)|简体中文|zh-TW Chinese (Traditional)|繁體中文|co Corsican|hr Croatian|Hrvatski|cs Czech|Čeština|da Danish|Dansk|dv Dhivehi|doi Dogri|nl Dutch|Nederlands|en English|English|eo Esperanto|et Estonian|Eesti|ee Ewe|tl Filipino|fi Finnish|Suomi|fr French|Français|fy Frisian|gl Galician|ka Georgian|ქართული|de German|Deutsch|el Greek|Ελληνικά|gn Guarani|gu Gujarati|ht Haitian Creole|ha Hausa|haw Hawaiian|iw Hebrew|עברית|hi Hindi|हिन्दी|hmn Hmong|hu Hungarian|Magyar|is Icelandic|ig Igbo|ilo Ilocano|id Indonesian|Bahasa Indonesia|ga Irish|it Italian|Italiano|ja Japanese|日本語|jw Javanese|kn Kannada|kk Kazakh|Қазақ|km Khmer|rw Kinyarwanda|gom Konkani|ko Korean|한국어|kri Krio|ku Kurdish (Kurmanji)|Kurdî|ckb Kurdish (Sorani)|ky Kyrgyz|lo Lao|la Latin|lv Latvian|ln Lingala|lt Lithuanian|lg Luganda|lb Luxembourgish|mk Macedonian|mai Maithili|mg Malagasy|ms Malay|Bahasa Melayu|ml Malayalam|mt Maltese|mi Maori|mr Marathi|mni-Mtei Meiteilon (Manipuri)|lus Mizo|mn Mongolian|my Myanmar (Burmese)|ne Nepali|no Norwegian|Norsk|or Odia (Oriya)|om Oromo|ps Pashto|fa Persian|فارسی|pl Polish|Polski|pt Portuguese|Português|pa Punjabi|qu Quechua|ro Romanian|Română|ru Russian|Русский|sm Samoan|sa Sanskrit|gd Scots Gaelic|nso Sepedi|sr Serbian|Српски|st Sesotho|sn Shona|sd Sindhi|si Sinhala|sk Slovak|Slovenčina|sl Slovenian|so Somali|es Spanish|Español|su Sundanese|sw Swahili|sv Swedish|Svenska|tg Tajik|ta Tamil|தமிழ்|tt Tatar|te Telugu|th Thai|ไทย|ti Tigrinya|ts Tsonga|tr Turkish|Türkçe|tk Turkmen|ak Twi|uk Ukrainian|Українська|ur Urdu|اردو|ug Uyghur|uz Uzbek|Oʻzbek|vi Vietnamese|Tiếng Việt|cy Welsh|xh Xhosa|yi Yiddish|yo Yoruba|zu Zulu|ab Abkhaz|ace Acehnese|ach Acholi|aa Afar|alz Alur|av Avar|awa Awadhi|ban Balinese|bal Baluchi|ba Bashkir|bbc Batak Toba|bem Bemba|bik Bikol|br Breton|bua Buryat|yue Cantonese|粵語|ch Chamorro|ce Chechen|cv Chuvash|crh Crimean Tatar|fa-AF Dari|dz Dzongkha|fo Faroese|fj Fijian|fon Fon|fr-CA French (Canada)|fur Friulian|ff Fulani|gaa Ga|hil Hiligaynon|iba Iban|iu Inuktut|jam Jamaican Patois|kac Jingpo|kl Kalaallisut|pam Kapampangan|kha Khasi|cgg Kiga|kg Kikongo|kv Komi|mad Madurese|mak Makassar|gv Manx|mh Marshallese|chm Meadow Mari|mfe Mauritian Creole|min Minang|mwr Marwadi|nr Ndebele (South)|new Nepalbhasa (Newari)|nus Nuer|oc Occitan|os Ossetian|pag Pangasinan|pap Papiamento|pt-PT Portuguese (Portugal)|kek Q'eqchi'|rom Romani|rn Rundi|se Sami (North)|sg Sango|sat Santali|crs Seychellois Creole|shn Shan|scn Sicilian|szl Silesian|sus Susu|ss Swati|ty Tahitian|ber-Latn Tamazight|tet Tetum|bo Tibetan|tiv Tiv|tpi Tok Pisin|to Tongan|tn Tswana|tcy Tulu|tum Tumbuka|tyv Tuvan|udm Udmurt|ve Venda|vec Venetian|war Waray|wo Wolof|sah Yakut|yua Yucatec Maya|zap Zapotec|nn Norwegian Nynorsk|ast Asturian|hak Hakka|lij Ligurian|lmo Lombard|ltg Latgalian|mni Manipuri|nhe Nahuatl (Eastern Huasteca)|sc Sardinian|ndc-ZW Ndau|cnh Hakha Chin|bts Batak Simalungun|btx Batak Karo|din Dinka|dov Dombe|dyu Dyula|chk Chuukese|ktu Kituba|trp Kokborok|mam Mam|hrx Hunsrik|zza Zaza|bew Betawi|ium Iu Mien|kr Kanuri|ndc Ndau|nqo NKo|pa-Arab Punjabi (Shahmukhi)|ber Tamazight (Tifinagh)|tah Tahitian (Faaa)|ann Obolo|bci Baoulé|bm-Nkoo Bambara (NKo)|kbd Kabardian|ks Kashmiri|kk-Arab Kazakh (Arabic)|lb-LU Luxembourgish (LU)|ms-Arab Malay (Jawi)|mni-Beng Manipuri (Bengali)|sa-Deva Sanskrit (Devanagari)|bik-PH Central Bikol|ilo-PH Ilocano (PH)|gom-Latn Konkani (Latin)|sat-Latn Santali (Latin)|ady Adyghe|kum Kumyk|lez Lezgi|lzh Classical Chinese|wuu Wu Chinese
"""
    val all: List<Language> by lazy {
        val tokens = raw.trim().split('|')
        val list = ArrayList<Language>()
        var i = 0
        while (i < tokens.size) {
            val t = tokens[i].trim()
            val sp = t.indexOf(' ')
            if (sp > 0 && t.substring(0, sp).matches(Regex("[a-z]{2,3}(-[A-Za-z]{2,4})?"))) {
                val code = t.substring(0, sp); val name = t.substring(sp + 1)
                // optional native name token follows when it isn't itself a "code Name" token
                val next = tokens.getOrNull(i + 1)?.trim()
                if (next != null && !next.matches(Regex("[a-z]{2,3}(-[A-Za-z]{2,4})? .+"))) { list.add(Language(code, name, next)); i += 2 }
                else { list.add(Language(code, name)); i += 1 }
            } else i++
        }
        list.distinctBy { it.code }.sortedBy { it.name }
    }

    val popular = listOf("en", "tr", "hr", "bs", "es", "de", "fr", "it", "pt", "ru", "ar", "ja", "ko", "zh-CN", "nl", "pl", "uk", "fa", "hi")

    fun byCode(code: String): Language =
        all.firstOrNull { it.code.equals(code, true) } ?: all.firstOrNull { it.code.equals(toGoogle(code), true) } ?: Language(code, code.uppercase())

    fun name(code: String) = if (code.isBlank()) "Auto-detect" else byCode(code).name

    /** ML Kit / BCP-47 -> Google Translate code */
    fun toGoogle(code: String): String = when (code.lowercase()) {
        "he" -> "iw"; "zh", "zh-hans" -> "zh-CN"; "zh-hant" -> "zh-TW"; "fil" -> "tl"; "jv" -> "jw"; "nb" -> "no"
        else -> code
    }

    /** Google Translate code -> ML Kit on-device code, or null if no offline model exists. */
    fun toMlKit(code: String): String? {
        val c = when (code) { "iw" -> "he"; "zh-CN", "zh-TW", "yue" -> "zh"; "no", "nn" -> "no"; "pt-PT" -> "pt"; "fr-CA" -> "fr"; else -> code.substringBefore('-') }
        return TranslateLanguage.fromLanguageTag(c)
    }

    fun flag(code: String): String {
        val cc = when (code.substringBefore('-').lowercase()) {
            "en" -> "GB"; "tr" -> "TR"; "es" -> "ES"; "de" -> "DE"; "fr" -> "FR"; "it" -> "IT"; "pt" -> if (code == "pt-PT") "PT" else "BR"
            "ru" -> "RU"; "ar" -> "SA"; "ja" -> "JP"; "ko" -> "KR"; "zh" -> if (code == "zh-TW") "TW" else "CN"; "nl" -> "NL"; "pl" -> "PL"
            "uk" -> "UA"; "fa" -> "IR"; "hi" -> "IN"; "ur" -> "PK"; "sv" -> "SE"; "no", "nn" -> "NO"; "da" -> "DK"; "fi" -> "FI"
            "el" -> "GR"; "cs" -> "CZ"; "sk" -> "SK"; "hu" -> "HU"; "ro" -> "RO"; "bg" -> "BG"; "sr" -> "RS"; "hr" -> "HR"
            "iw", "he" -> "IL"; "id" -> "ID"; "ms" -> "MY"; "th" -> "TH"; "vi" -> "VN"; "az" -> "AZ"; "ka" -> "GE"; "hy" -> "AM"
            "kk" -> "KZ"; "uz" -> "UZ"; "bn" -> "BD"; "tl" -> "PH"; "sw" -> "KE"; "et" -> "EE"; "lv" -> "LV"; "lt" -> "LT"
            "sl" -> "SI"; "is" -> "IS"; "ga" -> "IE"; "cy" -> "GB"; "mk" -> "MK"; "sq" -> "AL"; "bs" -> "BA"; "be" -> "BY"
            "mn" -> "MN"; "ne" -> "NP"; "si" -> "LK"; "km" -> "KH"; "lo" -> "LA"; "my" -> "MM"; "af" -> "ZA"; "am" -> "ET"
            "ky" -> "KG"; "tg" -> "TJ"; "tk" -> "TM"; "ps" -> "AF"; "mt" -> "MT"; "lb" -> "LU"; "ca" -> "AD"; "so" -> "SO"
            else -> return "🌐"
        }
        return cc.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
    }
}
