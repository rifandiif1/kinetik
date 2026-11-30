package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
    }

    val configFlow: Flow<GitHubConfig> = context.githubPrefs.data.map { prefs ->
        GitHubConfig(
            owner = prefs[Keys.OWNER].orEmpty(),
            repo = prefs[Keys.REPO].orEmpty(),
            branch = prefs[Keys.BRANCH].orEmpty().ifBlank { "main" },
            token = prefs[Keys.TOKEN].orEmpty()
        )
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
