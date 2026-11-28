package com.ideacode.soundly

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppLocaleResourcesTest {
    @Test
    fun selectedChineseLocaleTakesPriorityOverEnglishSystemLocale() {
        val variants = listOf(
            Triple("zh-Hans-CN", "导入音频", "手机麦克风"),
            Triple("zh-Hant-HK", "導入音頻", "手機咪高峰"),
            Triple("zh-Hant-TW", "匯入音訊", "手機麥克風")
        )

        for ((tag, importLabel, microphoneLabel) in variants) {
            val context = localizedContext("$tag,en-US")
            assertEquals(importLabel, context.getString(R.string.import_title))
            assertEquals(microphoneLabel, context.getString(R.string.prepare_microphone))
        }
    }

    @Test
    fun englishFormatsCountsAndSdkNotificationActions() {
        val context = localizedContext("en-US,zh-Hans-CN")
        val resources = context.resources

        assertEquals("1 version", resources.getQuantityString(R.plurals.version_count, 1, 1))
        assertEquals("2 versions", resources.getQuantityString(R.plurals.version_count, 2, 2))
        assertEquals("0 markers", resources.getQuantityString(R.plurals.marker_count, 0, 0))
        assertEquals("1 marker", resources.getQuantityString(R.plurals.marker_count, 1, 1))
        assertEquals("Stop and save",
            context.getString(com.ideacode.soundly_sdk.R.string.soundly_recording_stop))
    }

    @Test
    fun unsupportedLocaleFallsBackToSimplifiedChinese() {
        assertEquals("导入音频", localizedContext("de-DE").getString(R.string.import_title))
    }

    private fun localizedContext(tags: String): Context {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val configuration = Configuration().apply { setLocales(LocaleList.forLanguageTags(tags)) }
        return context.createConfigurationContext(configuration)
    }
}
