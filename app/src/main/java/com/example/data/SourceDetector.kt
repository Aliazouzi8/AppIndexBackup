package com.example.data

data class DetectionRule(
    val pattern: Regex,
    val source: String,
    val urlGenerator: ((String) -> String)?,
    val note: String
)

data class SourceDetectionResult(
    val source: String,
    val url: String?,
    val note: String
)

object SourceDetector {
    fun playUrl(pkg: String) = "https://play.google.com/store/apps/details?id=$pkg"
    fun fdroidUrl(pkg: String) = "https://f-droid.org/packages/$pkg/"

    val rules = listOf(
        DetectionRule(Regex("^android$"), "النظام", null, "نواة أندرويد"),
        DetectionRule(Regex("^com\\.android\\."), "النظام", null, "مكونات نظام أندرويد"),
        DetectionRule(Regex("^com\\.samsung\\."), "Samsung", null, "تطبيق نظام سامسونج"),
        DetectionRule(Regex("^com\\.google\\.android"), "Google", null, "خدمة نظام من جوجل"),
        DetectionRule(Regex("^com\\.aistudio\\."), "محلي", null, "تطبيق محلي"),
        DetectionRule(Regex("^com\\.aliazouzi\\."), "محلي", null, "تطبيق محلي"),
        DetectionRule(Regex("^com\\.foxdebug\\."), "GitHub / F-Droid", { "https://github.com/foxdebug/acode" }, "Acode مفتوح المصدر"),
        DetectionRule(Regex("^com\\.termux$"), "F-Droid", { fdroidUrl(it) }, "Termux على F-Droid"),
        DetectionRule(Regex("^org\\.f-droid\\."), "F-Droid", { fdroidUrl(it) }, "تطبيق F-Droid"),
        DetectionRule(Regex("^org\\.wikipedia"), "F-Droid", { fdroidUrl(it) }, "Wikipedia على F-Droid"),
        DetectionRule(Regex("^org\\.videolan"), "F-Droid", { fdroidUrl(it) }, "VLC على F-Droid"),
        DetectionRule(Regex("^com\\.brave\\."), "Google Play", { playUrl(it) }, "Brave على Google Play"),
        DetectionRule(Regex("^org\\.mozilla\\."), "Google Play", { playUrl(it) }, "Mozilla على Google Play"),
        DetectionRule(Regex("^com\\.whatsapp$"), "Google Play", { playUrl(it) }, "واتساب"),
        DetectionRule(Regex("^org\\.telegram\\."), "Google Play", { playUrl(it) }, "تيليجرام"),
        DetectionRule(Regex("^com\\.facebook\\."), "Google Play", { playUrl(it) }, "فيسبوك"),
        DetectionRule(Regex("^com\\.instagram\\."), "Google Play", { playUrl(it) }, "إنستجرام"),
        DetectionRule(Regex("^com\\.google\\."), "Google Play", { playUrl(it) }, "تطبيق جوجل"),
        DetectionRule(Regex("^com\\.spotify\\."), "Google Play", { playUrl(it) }, "Spotify"),
        DetectionRule(Regex("^com\\.discord$"), "Google Play", { playUrl(it) }, "Discord")
    )

    fun detectSource(pkg: String): SourceDetectionResult {
        for (rule in rules) {
            if (rule.pattern.containsMatchIn(pkg)) {
                return SourceDetectionResult(rule.source, rule.urlGenerator?.invoke(pkg), rule.note)
            }
        }
        return SourceDetectionResult("Google Play", playUrl(pkg), "افتراضي")
    }
}
