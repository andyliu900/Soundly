package com.ideacode.soundly.feature.settings

/** Only an explicit opt-in adds diagnostics to the draft. */
internal object FeedbackDraft {
    fun body(message: String, includeDiagnostics: Boolean, diagnostics: () -> String): String =
        if (includeDiagnostics) "$message\n\n${diagnostics()}" else message
}
