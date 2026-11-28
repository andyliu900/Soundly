package com.ideacode.soundly.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class FeedbackDraftTest {
    @Test fun diagnosticsAreIncludedOnlyAfterOptIn() {
        val message = "问题描述"
        assertEquals(message, FeedbackDraft.body(message, false) {
            fail("Diagnostics should not be formatted without consent")
            ""
        })
        val diagnostics = "版本：1.0\nAndroid：13\n设备：Device"
        assertEquals("$message\n\n$diagnostics", FeedbackDraft.body(message, true) { diagnostics })
    }
}
