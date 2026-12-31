package com.exo.stream.data

import android.content.Context
import android.content.SharedPreferences
import com.exo.stream.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * SharedPreferences-backed app settings synced with StateFlows so UI updates instantaneously.
 */
class AppPreferences(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private val _selectedQuality = MutableStateFlow(loadQuality())
    val selectedQuality: StateFlow<VideoQuality> = _selectedQuality.asStateFlow()

    private val _dataSaverEnabled = MutableStateFlow(prefs.getBoolean(KEY_DATA_SAVER, false))
    val dataSaverEnabled: StateFlow<Boolean> = _dataSaverEnabled.asStateFlow()

    private val _backgroundAudioEnabled = MutableStateFlow(prefs.getBoolean(KEY_BG_AUDIO, true))
    val backgroundAudioEnabled: StateFlow<Boolean> = _backgroundAudioEnabled.asStateFlow()

    private val _autoPipEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_PIP, true))
    val autoPipEnabled: StateFlow<Boolean> = _autoPipEnabled.asStateFlow()

    private val _aspectMode = MutableStateFlow(loadAspectMode())
    val aspectMode: StateFlow<VideoAspectMode> = _aspectMode.asStateFlow()

    private val _adBlockEnabled = MutableStateFlow(prefs.getBoolean(KEY_AD_BLOCK, true))
    val adBlockEnabled: StateFlow<Boolean> = _adBlockEnabled.asStateFlow()

    private val _updateRepo = MutableStateFlow(
        prefs.getString(KEY_UPDATE_REPO, BuildConfig.DEFAULT_UPDATE_REPO).orEmpty()
    )
    val updateRepo: StateFlow<String> = _updateRepo.asStateFlow()

    private val _autoCheckUpdates = MutableStateFlow(prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true))
    val autoCheckUpdates: StateFlow<Boolean> = _autoCheckUpdates.asStateFlow()

    private val _updateGithubToken = MutableStateFlow(prefs.getString(KEY_UPDATE_TOKEN, "").orEmpty())
    val updateGithubToken: StateFlow<String> = _updateGithubToken.asStateFlow()

    private val _googleAccount = MutableStateFlow(loadGoogleAccount())
    val googleAccount: StateFlow<GoogleAccountProfile?> = _googleAccount.asStateFlow()

    private val _webClientId = MutableStateFlow(
        prefs.getString(KEY_WEB_CLIENT_ID, BuildConfig.GOOGLE_WEB_CLIENT_ID).orEmpty()
    )
    val webClientId: StateFlow<String> = _webClientId.asStateFlow()

    fun setQuality(quality: VideoQuality) {
        prefs.edit().putString(KEY_QUALITY, quality.name).apply()
        _selectedQuality.value = quality
    }

    fun setDataSaverEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DATA_SAVER, enabled).apply()
        _dataSaverEnabled.value = enabled
    }

    fun setBackgroundAudioEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BG_AUDIO, enabled).apply()
        _backgroundAudioEnabled.value = enabled
    }

    fun setAutoPipEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_PIP, enabled).apply()
        _autoPipEnabled.value = enabled
    }

    fun setAspectMode(mode: VideoAspectMode) {
        prefs.edit().putString(KEY_ASPECT_MODE, mode.name).apply()
        _aspectMode.value = mode
    }

    fun setAdBlockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AD_BLOCK, enabled).apply()
        _adBlockEnabled.value = enabled
    }

    fun setUpdateRepo(repo: String) {
        val clean = repo.trim().removePrefix("https://github.com/").trim('/')
        prefs.edit().putString(KEY_UPDATE_REPO, clean).apply()
        _updateRepo.value = clean
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATES, enabled).apply()
        _autoCheckUpdates.value = enabled
    }

    fun setUpdateGithubToken(token: String) {
        val clean = token.trim()
        prefs.edit().putString(KEY_UPDATE_TOKEN, clean).apply()
        _updateGithubToken.value = clean
    }

    fun setWebClientId(clientId: String) {
        val clean = clientId.trim()
        prefs.edit().putString(KEY_WEB_CLIENT_ID, clean).apply()
        _webClientId.value = clean
    }

    fun saveGoogleAccount(profile: GoogleAccountProfile?) {
        val editor = prefs.edit()
        if (profile == null) {
            editor.remove(KEY_GOOGLE_EMAIL)
                .remove(KEY_GOOGLE_NAME)
                .remove(KEY_GOOGLE_PHOTO)
                .remove(KEY_GOOGLE_VIA_WEB)
        } else {
            editor.putString(KEY_GOOGLE_EMAIL, profile.email)
                .putString(KEY_GOOGLE_NAME, profile.displayName)
                .putString(KEY_GOOGLE_PHOTO, profile.photoUrl)
                .putBoolean(KEY_GOOGLE_VIA_WEB, profile.signedInViaWebView)
        }
        editor.apply()
        _googleAccount.value = profile
    }

    private fun loadQuality(): VideoQuality {
        val raw = prefs.getString(KEY_QUALITY, VideoQuality.AUTO.name)
        return runCatching { VideoQuality.valueOf(raw ?: VideoQuality.AUTO.name) }
            .getOrDefault(VideoQuality.AUTO)
    }

    private fun loadAspectMode(): VideoAspectMode {
        val raw = prefs.getString(KEY_ASPECT_MODE, VideoAspectMode.FIT.name)
        return runCatching { VideoAspectMode.valueOf(raw ?: VideoAspectMode.FIT.name) }
            .getOrDefault(VideoAspectMode.FIT)
    }

    private fun loadGoogleAccount(): GoogleAccountProfile? {
        val email = prefs.getString(KEY_GOOGLE_EMAIL, null) ?: return null
        val name = prefs.getString(KEY_GOOGLE_NAME, email).orEmpty()
        return GoogleAccountProfile(
            email = email,
            displayName = name,
            photoUrl = prefs.getString(KEY_GOOGLE_PHOTO, null),
            signedInViaWebView = prefs.getBoolean(KEY_GOOGLE_VIA_WEB, false)
        )
    }

    companion object {
        private const val PREF_NAME = "exo_stream_prefs"
        private const val KEY_QUALITY = "video_quality"
        private const val KEY_DATA_SAVER = "data_saver"
        private const val KEY_BG_AUDIO = "background_audio"
        private const val KEY_AUTO_PIP = "auto_pip"
        private const val KEY_ASPECT_MODE = "aspect_mode"
        private const val KEY_AD_BLOCK = "ad_block"
        private const val KEY_UPDATE_REPO = "update_repo"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_UPDATE_TOKEN = "update_github_token"
        private const val KEY_WEB_CLIENT_ID = "google_web_client_id"
        private const val KEY_GOOGLE_EMAIL = "google_email"
        private const val KEY_GOOGLE_NAME = "google_name"
        private const val KEY_GOOGLE_PHOTO = "google_photo"
        private const val KEY_GOOGLE_VIA_WEB = "google_via_web"
    }
}
