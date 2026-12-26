package dev.goutham.autoqr

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** [name] is in the language's own script. [english] helps whoever is setting the phone up for someone else. */
data class Language(val tag: String, val name: String, val english: String)

object Languages {
    /** By number of speakers in India (2011 census), with English last. */
    val all = listOf(
        Language("hi", "हिन्दी", "Hindi"),
        Language("bn", "বাংলা", "Bengali"),
        Language("mr", "मराठी", "Marathi"),
        Language("te", "తెలుగు", "Telugu"),
        Language("ta", "தமிழ்", "Tamil"),
        Language("gu", "ગુજરાતી", "Gujarati"),
        Language("ur", "اردو", "Urdu"),
        Language("kn", "ಕನ್ನಡ", "Kannada"),
        Language("or", "ଓଡ଼ିଆ", "Odia"),
        Language("ml", "മലയാളം", "Malayalam"),
        Language("pa", "ਪੰਜਾਬੀ", "Punjabi"),
        Language("en", "English", "English"),
    )

    /** The same context, speaking the language the driver picked. Before they pick, the phone's own. */
    fun wrap(base: Context): Context {
        val tag = QrStore(base).language ?: return base
        val config = Configuration(base.resources.configuration)
        config.setLocale(Locale.forLanguageTag(tag))
        return base.createConfigurationContext(config)
    }
}
