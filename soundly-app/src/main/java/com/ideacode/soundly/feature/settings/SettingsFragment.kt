package com.ideacode.soundly.feature.settings

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.ideacode.soundly.R
import com.ideacode.soundly.app.SoundlyApplication
import com.ideacode.soundly.databinding.FragmentSettingsBinding

class SettingsFragment : Fragment(R.layout.fragment_settings) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val binding = FragmentSettingsBinding.bind(view)
        binding.settingsRecording.setOnClickListener { findNavController().navigate(R.id.recordingSettingsFragment) }
        binding.settingsOutput.setOnClickListener { findNavController().navigate(R.id.outputSettingsFragment) }
        binding.settingsStorage.setOnClickListener { findNavController().navigate(R.id.storageManagementFragment) }
        binding.settingsPrivacy.setOnClickListener { findNavController().navigate(R.id.privacyFragment) }
        binding.settingsHelp.setOnClickListener { findNavController().navigate(R.id.helpFeedbackFragment) }
        binding.settingsPro.setOnClickListener { findNavController().navigate(R.id.proFragment) }
        binding.settingsTheme.setOnClickListener { showThemePicker() }
        val selected = languages.getOrNull(selectedLanguage())
        binding.settingsLanguageValue.text = selected?.let { getString(it.label) }
            ?: AppCompatDelegate.getApplicationLocales()[0]?.displayName.orEmpty()
        binding.settingsLanguage.setOnClickListener { showLanguagePicker(binding.settingsLanguageValue) }
    }

    private fun selectedLanguage(): Int {
        val locale = AppCompatDelegate.getApplicationLocales()[0] ?: return 0
        val tag = when (val currentTag = locale.toLanguageTag()) {
            "zh-CN" -> "zh-Hans-CN"
            "zh-HK" -> "zh-Hant-HK"
            "zh-TW" -> "zh-Hant-TW"
            else -> currentTag
        }
        return languages.indexOfFirst { it.tag == tag }
    }

    private fun showLanguagePicker(value: TextView) {
        val labels = languages.map { getString(it.label) }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_language)
            .setSingleChoiceItems(labels, selectedLanguage()) { dialog, which ->
                dialog.dismiss()
                value.text = labels[which]
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(languages[which].tag))
            }
            .show()
    }

    private fun showThemePicker() {
        val preferences = (requireActivity().application as SoundlyApplication).appContainer.appPreferences
        val modes = intArrayOf(
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
            AppCompatDelegate.MODE_NIGHT_NO,
            AppCompatDelegate.MODE_NIGHT_YES
        )
        val labels = arrayOf(getString(R.string.theme_system), getString(R.string.theme_light), getString(R.string.theme_dark))
        val selected = modes.indexOf(preferences.nightMode).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_theme)
            .setSingleChoiceItems(labels, selected) { dialog, which ->
                preferences.nightMode = modes[which]
                AppCompatDelegate.setDefaultNightMode(modes[which])
                dialog.dismiss()
            }
            .show()
    }

    private data class Language(val tag: String, @StringRes val label: Int)

    private companion object {
        val languages = listOf(
            Language("", R.string.language_system),
            Language("zh-Hans-CN", R.string.language_zh_cn),
            Language("en-US", R.string.language_en_us),
            Language("zh-Hant-HK", R.string.language_zh_hk),
            Language("zh-Hant-TW", R.string.language_zh_tw)
        )
    }
}
