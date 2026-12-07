package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.model.GitHubConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.githubPrefs: DataStore<Preferences> by preferencesDataStore(name = "github_settings")

class GitHubSettingsStore(private val context: Context) {
    private object Keys {
        val OWNER = stringPreferencesKey("gh_owner")
        val REPO = stringPreferencesKey("gh_repo")
        val BRANCH = stringPreferencesKey("gh_branch")
        val TOKEN = stringPreferencesKey("gh_token")
        val WATERMARK = stringPreferencesKey("watermark_text")
    }

    private fun cleanBuildValue(raw: String): String {
        val v = raw.trim()
        if (v.isBlank() || v.startsWith("YOUR_") || v.startsWith("MY_")) return ""
        return v
    }

    val bakedOwner: String = cleanBuildValue(BuildConfig.GITHUB_OWNER)
    val bakedRepo: String = cleanBuildValue(BuildConfig.GITHUB_REPO)
    val bakedBranch: String = cleanBuildValue(BuildConfig.GITHUB_BRANCH).ifBlank { "main" }
    val bakedToken: String = cleanBuildValue(BuildConfig.GITHUB_PAT)

    val hasBakedRepo: Boolean = bakedOwner.isNotBlank() && bakedRepo.isNotBlank()
    val hasBakedToken: Boolean = bakedToken.isNotBlank()

    val configFlow: Flow<GitHubConfig> = context.githubPrefs.data.map { prefs ->
        GitHubConfig(
            owner = prefs[Keys.OWNER].orEmpty().ifBlank { bakedOwner },
            repo = prefs[Keys.REPO].orEmpty().ifBlank { bakedRepo },
            branch = prefs[Keys.BRANCH].orEmpty().ifBlank { bakedBranch },
            token = prefs[Keys.TOKEN].orEmpty().ifBlank { bakedToken }
        )
    }

    val watermarkFlow: Flow<String?> = context.githubPrefs.data.map { prefs ->
        prefs[Keys.WATERMARK]
    }

    suspend fun saveWatermark(text: String) {
        context.githubPrefs.edit { prefs ->
            prefs[Keys.WATERMARK] = text
        }
    }

    suspend fun save(config: GitHubConfig) {
        context.githubPrefs.edit { prefs ->
            prefs[Keys.OWNER] = config.owner.trim()
            prefs[Keys.REPO] = config.repo.trim()
            prefs[Keys.BRANCH] = config.branch.trim().ifBlank { "main" }
            prefs[Keys.TOKEN] = config.token.trim()
        }
    }
}
