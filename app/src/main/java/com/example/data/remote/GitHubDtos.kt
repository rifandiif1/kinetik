package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class RepoDto(
    @Json(name = "full_name") val fullName: String,
    @Json(name = "default_branch") val defaultBranch: String,
    @Json(name = "private") val isPrivate: Boolean
)

@JsonClass(generateAdapter = true)
data class ContentInfoDto(
    @Json(name = "sha") val sha: String,
    @Json(name = "path") val path: String
)

@JsonClass(generateAdapter = true)
data class GitRefDto(
    @Json(name = "ref") val ref: String,
    @Json(name = "object") val obj: GitObjectDto
)

@JsonClass(generateAdapter = true)
data class GitObjectDto(
    @Json(name = "sha") val sha: String,
    @Json(name = "type") val type: String
)

@JsonClass(generateAdapter = true)
data class GitCommitDetailDto(
    @Json(name = "sha") val sha: String,
    @Json(name = "tree") val tree: GitTreeShaDto
)

@JsonClass(generateAdapter = true)
data class GitTreeShaDto(
    @Json(name = "sha") val sha: String
)

@JsonClass(generateAdapter = true)
data class CreateBlobRequest(
    @Json(name = "content") val content: String,
    @Json(name = "encoding") val encoding: String = "base64"
)

@JsonClass(generateAdapter = true)
data class CreateBlobResponse(
    @Json(name = "sha") val sha: String
)

@JsonClass(generateAdapter = true)
data class TreeEntryRequest(
    @Json(name = "path") val path: String,
    @Json(name = "mode") val mode: String = "100644",
    @Json(name = "type") val type: String = "blob",
    @Json(name = "sha") val sha: String
)

@JsonClass(generateAdapter = true)
data class CreateTreeRequest(
    @Json(name = "base_tree") val baseTree: String,
    @Json(name = "tree") val tree: List<TreeEntryRequest>
)

@JsonClass(generateAdapter = true)
data class CreateTreeResponse(
    @Json(name = "sha") val sha: String
)

@JsonClass(generateAdapter = true)
data class CreateCommitRequest(
    @Json(name = "message") val message: String,
    @Json(name = "tree") val tree: String,
    @Json(name = "parents") val parents: List<String>
)

@JsonClass(generateAdapter = true)
data class CreateCommitResponse(
    @Json(name = "sha") val sha: String
)

@JsonClass(generateAdapter = true)
data class UpdateRefRequest(
    @Json(name = "sha") val sha: String,
    @Json(name = "force") val force: Boolean = false
)

@JsonClass(generateAdapter = true)
data class CreateRefRequest(
    @Json(name = "ref") val ref: String,
    @Json(name = "sha") val sha: String
)

@JsonClass(generateAdapter = true)
data class WorkflowDispatchRequest(
    @Json(name = "ref") val ref: String,
    @Json(name = "inputs") val inputs: Map<String, String>
)

@JsonClass(generateAdapter = true)
data class WorkflowRunsResponse(
    @Json(name = "total_count") val totalCount: Int = 0,
    @Json(name = "workflow_runs") val workflowRuns: List<WorkflowRunDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class WorkflowRunDto(
    @Json(name = "id") val id: Long,
    @Json(name = "name") val name: String?,
    @Json(name = "display_title") val displayTitle: String?,
    @Json(name = "status") val status: String?,
    @Json(name = "conclusion") val conclusion: String?,
    @Json(name = "created_at") val createdAt: String?,
    @Json(name = "html_url") val htmlUrl: String?,
    @Json(name = "run_number") val runNumber: Int = 0
)

@JsonClass(generateAdapter = true)
data class ArtifactsResponse(
    @Json(name = "total_count") val totalCount: Int = 0,
    @Json(name = "artifacts") val artifacts: List<ArtifactDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ArtifactDto(
    @Json(name = "id") val id: Long,
    @Json(name = "name") val name: String,
    @Json(name = "size_in_bytes") val sizeInBytes: Long,
    @Json(name = "archive_download_url") val archiveDownloadUrl: String,
    @Json(name = "expired") val expired: Boolean = false,
    @Json(name = "created_at") val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class ReleaseDto(
    @Json(name = "id") val id: Long,
    @Json(name = "tag_name") val tagName: String,
    @Json(name = "name") val name: String? = null,
    @Json(name = "body") val body: String? = null,
    @Json(name = "html_url") val htmlUrl: String = "",
    @Json(name = "assets") val assets: List<ReleaseAssetDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ReleaseAssetDto(
    @Json(name = "id") val id: Long,
    @Json(name = "name") val name: String,
    @Json(name = "size") val size: Long,
    @Json(name = "url") val apiUrl: String,
    @Json(name = "browser_download_url") val browserDownloadUrl: String = "",
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "updated_at") val updatedAt: String = ""
)

@JsonClass(generateAdapter = true)
data class AppVersionManifestDto(
    @Json(name = "versionCode") val versionCode: Int = 0,
    @Json(name = "versionName") val versionName: String = "",
    @Json(name = "runNumber") val runNumber: Int = 0,
    @Json(name = "commitSha") val commitSha: String = "",
    @Json(name = "buildType") val buildType: String = "debug",
    @Json(name = "apkName") val apkName: String = "",
    @Json(name = "apkSize") val apkSize: Long = 0L
)
