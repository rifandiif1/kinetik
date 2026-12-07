package com.example.data.remote

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Base64
import com.example.BuildConfig
import com.example.data.model.AppUpdateInfo
import com.example.data.model.ArtifactItem
import com.example.data.model.ExtractedArtifactEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.RepoConnectionResult
import com.example.data.model.WorkflowRunItem
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipInputStream
import kotlin.math.min

class GitHubRepository {

    companion object {
        const val WORKFLOW_FILE = "render-video.yml"
        const val WORKFLOW_PATH = ".github/workflows/render-video.yml"
        const val RENDER_JOBS_BRANCH = "render-jobs"
        const val DEFAULT_UPDATE_OWNER = "rifandiif1"
        const val DEFAULT_UPDATE_REPO = "kinetik"
        const val UPDATE_RELEASE_TAG = "latest-apk"
        private const val MAX_BLOB_BYTES = 45L * 1024L * 1024L
        private const val MULTI_UPLOAD_THRESHOLD_BYTES = 3 * 1024 * 1024 // Split media > 3 MB for parallel upload
        private const val UPLOAD_CHUNK_BYTES = 2 * 1024 * 1024           // 2 MB per parallel upload part
        private const val UPLOAD_CONCURRENCY = 4                         // 4 parallel upload threads
        private const val DOWNLOAD_CONCURRENCY = 6                       // 6 parallel download threads
        private const val UPDATE_DOWNLOAD_CONCURRENCY = 8                // 8 parallel threads for fast APK update
    }

    private val okHttp: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(Dispatcher().apply {
            maxRequests = 32
            maxRequestsPerHost = 12
        })
        .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val original = chain.request()
            val reqBuilder = original.newBuilder()
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "KinetiCode-Android-Studio")
            if (original.header("Accept") == null) {
                reqBuilder.header("Accept", "application/vnd.github+json")
            }
            chain.proceed(reqBuilder.build())
        }
        .build()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val api: GitHubApiService = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GitHubApiService::class.java)

    private fun authHeader(token: String) = "Bearer ${token.trim()}"

    suspend fun testConnection(config: GitHubConfig): Result<RepoConnectionResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.isComplete) { "Lengkapi Owner, Repository, dan Personal Access Token terlebih dahulu." }
            val auth = authHeader(config.token)
            val repoResp = api.getRepo(auth, config.owner.trim(), config.repo.trim())
            if (!repoResp.isSuccessful) {
                error("GitHub HTTP ${repoResp.code()}: ${parseErrorBody(repoResp.errorBody()?.string())}")
            }
            val repo = repoResp.body() ?: error("Respons repository kosong.")
            val wfResp = api.getContent(
                auth = auth,
                owner = config.owner.trim(),
                repo = config.repo.trim(),
                path = WORKFLOW_PATH,
                ref = config.branch.ifBlank { repo.defaultBranch }
            )
            RepoConnectionResult(
                fullName = repo.fullName,
                defaultBranch = repo.defaultBranch,
                isPrivate = repo.isPrivate,
                workflowInstalled = wfResp.isSuccessful
            )
        }
    }

    suspend fun installSkillKit(
        context: Context,
        config: GitHubConfig,
        onProgress: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.isComplete) { "Konfigurasi GitHub belum lengkap." }
            val filesToCommit = listOf(
                WORKFLOW_PATH to readAssetBytes(context, "skill_kit/render-video.yml"),
                "studio/package.json" to readAssetBytes(context, "skill_kit/package.json"),
                "studio/engine.js" to readAssetBytes(context, "skill_kit/engine.js"),
                "studio/index.html" to readAssetBytes(context, "skill_kit/index.html"),
                "studio/server.mjs" to readAssetBytes(context, "skill_kit/server.mjs"),
                "studio/scripts/extract_audio_beats.mjs" to readAssetBytes(context, "skill_kit/extract_audio_beats.mjs"),
                "studio/scripts/render_120fps.mjs" to readAssetBytes(context, "skill_kit/render_120fps.mjs"),
                "studio/scripts/tiktok_prep.mjs" to readAssetBytes(context, "skill_kit/tiktok_prep.mjs")
            )

            val commitSha = commitFilesAtomicallyParallel(
                config = config,
                files = filesToCommit,
                commitMessage = "chore(kineticode): install VS Code 3D typography engine & multi-part GitHub Actions workflow",
                onProgress = onProgress
            )
            "Skill & Workflow berhasil dipasang (${UPLOAD_CONCURRENCY}x parallel) di ${config.owner}/${config.repo} (${commitSha.take(7)})"
        }
    }

    suspend fun dispatchRenderJob(
        context: Context,
        config: GitHubConfig,
        jobId: String,
        slug: String,
        mediaUri: Uri,
        mediaFileName: String,
        choreographyJs: String,
        jobJson: String,
        startSec: Double,
        durationSec: Double,
        fps: Int,
        makeTiktokHd: Boolean,
        onProgress: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.isComplete) { "Silakan hubungkan repo GitHub di tab GitHub terlebih dahulu." }
            val auth = authHeader(config.token)
            val owner = config.owner.trim()
            val repo = config.repo.trim()
            val branch = config.branch.trim().ifBlank { "main" }

            onProgress("Memeriksa workflow render di repository...")
            val wfCheck = api.getContent(auth, owner, repo, WORKFLOW_PATH, branch)
            if (!wfCheck.isSuccessful) {
                onProgress("Workflow belum ada — memasang engine & workflow otomatis...")
                installSkillKit(context, config, onProgress).getOrThrow()
            }

            onProgress("Membaca file media ($mediaFileName)...")
            val mediaBytes = context.contentResolver.openInputStream(mediaUri)?.use { it.readBytes() }
                ?: error("Gagal membaca file audio/video yang dipilih.")
            if (mediaBytes.size > MAX_BLOB_BYTES) {
                error("Ukuran file (${mediaBytes.size / (1024 * 1024)} MB) melebihi batas aman upload langsung 45 MB. Potong klip atau gunakan audio MP3.")
            }

            val safeMediaName = mediaFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val files = mutableListOf<Pair<String, ByteArray>>()
            files.add("jobs/$jobId/choreography.js" to choreographyJs.toByteArray(Charsets.UTF_8))
            files.add("jobs/$jobId/job.json" to jobJson.toByteArray(Charsets.UTF_8))

            // Multi-part parallel split for media > 3 MB so 4 concurrent connections saturate mobile upload bandwidth!
            if (mediaBytes.size > MULTI_UPLOAD_THRESHOLD_BYTES) {
                var offset = 0
                var partIdx = 0
                while (offset < mediaBytes.size) {
                    val end = min(mediaBytes.size, offset + UPLOAD_CHUNK_BYTES)
                    val slice = mediaBytes.copyOfRange(offset, end)
                    val partName = String.format(Locale.US, "jobs/%s/parts/part_%03d", jobId, partIdx)
                    files.add(partName to slice)
                    offset = end
                    partIdx++
                }
            } else {
                files.add("jobs/$jobId/$safeMediaName" to mediaBytes)
            }

            val commitSha = commitFilesAtomicallyParallel(
                config = config,
                files = files,
                commitMessage = "feat(render): queue $slug ($jobId)",
                targetBranchOverride = RENDER_JOBS_BRANCH,
                onProgress = onProgress
            )

            onProgress("Memicu GitHub Actions workflow...")
            val inputs = mapOf(
                "job_id" to jobId,
                "slug" to slug,
                "audio_file" to safeMediaName,
                "start_sec" to String.format(Locale.US, "%.2f", startSec),
                "duration_sec" to String.format(Locale.US, "%.2f", durationSec),
                "fps" to fps.toString(),
                "make_tiktok_hd" to makeTiktokHd.toString()
            )
            val dispatchResp = api.dispatchWorkflow(
                auth = auth,
                owner = owner,
                repo = repo,
                workflowId = WORKFLOW_FILE,
                body = WorkflowDispatchRequest(ref = branch, inputs = inputs)
            )
            if (!dispatchResp.isSuccessful) {
                error("Gagal trigger workflow (HTTP ${dispatchResp.code()}): ${parseErrorBody(dispatchResp.errorBody()?.string())}. Pastikan PAT punya scope 'workflow'.")
            }

            "Render dimulai di GitHub Actions! Commit ${commitSha.take(7)} · Job $jobId"
        }
    }

    suspend fun fetchWorkflowRuns(config: GitHubConfig): Result<List<WorkflowRunItem>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.isComplete) { "Hubungkan GitHub dulu di tab GitHub." }
            val resp = api.getWorkflowRuns(
                auth = authHeader(config.token),
                owner = config.owner.trim(),
                repo = config.repo.trim(),
                workflowId = WORKFLOW_FILE
            )
            if (!resp.isSuccessful) {
                if (resp.code() == 404) return@runCatching emptyList()
                error("Gagal memuat runs (HTTP ${resp.code()}): ${parseErrorBody(resp.errorBody()?.string())}")
            }
            resp.body()?.workflowRuns.orEmpty().map { dto ->
                WorkflowRunItem(
                    id = dto.id,
                    name = dto.name ?: "Render KinetiCode Video",
                    displayTitle = dto.displayTitle ?: "Render #${dto.runNumber}",
                    status = dto.status ?: "queued",
                    conclusion = dto.conclusion,
                    createdAt = dto.createdAt ?: "",
                    htmlUrl = dto.htmlUrl ?: "https://github.com/${config.owner}/${config.repo}/actions",
                    runNumber = dto.runNumber
                )
            }
        }
    }

    suspend fun fetchRunArtifacts(config: GitHubConfig, runId: Long): Result<List<ArtifactItem>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.isComplete) { "Konfigurasi GitHub belum lengkap." }
            val auth = authHeader(config.token)
            val owner = config.owner.trim()
            val repo = config.repo.trim()
            val combined = mutableListOf<ArtifactItem>()

            // 1. Primary (Zero Artifact Quota): Check GitHub Release published for this run (`render-run-<runId>`)
            val relResp = runCatching {
                api.getReleaseByTag(auth, owner, repo, "render-run-$runId")
            }.getOrNull()
            if (relResp != null && relResp.isSuccessful) {
                val assets = relResp.body()?.assets.orEmpty()
                assets.sortedWith(
                    compareByDescending<ReleaseAssetDto> { it.name.endsWith(".mp4", ignoreCase = true) }
                        .thenByDescending { it.name.contains("TIKTOK", ignoreCase = true) }
                ).forEach { asset ->
                    combined.add(
                        ArtifactItem(
                            id = asset.id,
                            name = asset.name,
                            sizeInBytes = asset.size,
                            archiveDownloadUrl = asset.apiUrl.ifBlank { asset.browserDownloadUrl },
                            expired = false,
                            createdAt = asset.createdAt,
                            isDirectAsset = true
                        )
                    )
                }
            }

            // 2. Fallback (Legacy runs): Also check classic GitHub Actions Artifacts
            val artResp = runCatching {
                api.getRunArtifacts(auth, owner, repo, runId)
            }.getOrNull()
            if (artResp != null && artResp.isSuccessful) {
                artResp.body()?.artifacts.orEmpty().forEach { dto ->
                    combined.add(
                        ArtifactItem(
                            id = dto.id,
                            name = dto.name,
                            sizeInBytes = dto.sizeInBytes,
                            archiveDownloadUrl = dto.archiveDownloadUrl,
                            expired = dto.expired,
                            createdAt = dto.createdAt,
                            isDirectAsset = false
                        )
                    )
                }
            }

            combined
        }
    }

    suspend fun downloadArtifactToUri(
        context: Context,
        config: GitHubConfig,
        archiveDownloadUrl: String,
        targetUri: Uri,
        isDirectAsset: Boolean = false,
        onProgress: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = if (isDirectAsset) "bin" else "zip"
            val tempFile = File(context.cacheDir, "gh_dl_${System.currentTimeMillis()}.$ext")
            try {
                MultiConnectionTransfer.downloadFileParallel(
                    baseClient = okHttp,
                    url = archiveDownloadUrl,
                    authHeader = authHeader(config.token),
                    destFile = tempFile,
                    threadCount = DOWNLOAD_CONCURRENCY,
                    acceptHeader = if (isDirectAsset) "application/octet-stream" else null
                ) { pct, speedMBs, mode ->
                    onProgress("Download ($mode) $pct% · ${MultiConnectionTransfer.formatSpeed(speedMBs)}")
                }
                onProgress("Menyimpan file ke lokasi tujuan...")
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    tempFile.inputStream().use { it.copyTo(out, 64 * 1024) }
                } ?: error("Gagal menulis file tujuan.")
            } finally {
                tempFile.delete()
            }
            if (isDirectAsset) "File hasil render berhasil diunduh!" else "Artifact ZIP berhasil diunduh!"
        }
    }

    suspend fun downloadAndExtractArtifact(
        context: Context,
        config: GitHubConfig,
        artifactId: Long,
        archiveDownloadUrl: String,
        isDirectAsset: Boolean = false,
        assetFileName: String = "",
        onProgress: (String) -> Unit
    ): Result<List<ExtractedArtifactEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val targetDir = File(context.cacheDir, "gh_artifacts/$artifactId").apply {
                if (exists()) deleteRecursively()
                mkdirs()
            }
            val canonicalDir = targetDir.canonicalPath

            if (isDirectAsset) {
                val safeName = File(assetFileName.ifBlank { "kineticode_$artifactId.mp4" }).name
                    .ifBlank { "kineticode_$artifactId.mp4" }
                val outFile = File(targetDir, safeName)
                MultiConnectionTransfer.downloadFileParallel(
                    baseClient = okHttp,
                    url = archiveDownloadUrl,
                    authHeader = authHeader(config.token),
                    destFile = outFile,
                    threadCount = DOWNLOAD_CONCURRENCY,
                    acceptHeader = "application/octet-stream"
                ) { pct, speedMBs, mode ->
                    onProgress("Download ($mode) $pct% · ${MultiConnectionTransfer.formatSpeed(speedMBs)}")
                }
                val isMp4 = safeName.endsWith(".mp4", ignoreCase = true)
                return@runCatching listOf(
                    ExtractedArtifactEntry(
                        fileName = safeName,
                        sizeBytes = outFile.length(),
                        cachePath = outFile.absolutePath,
                        isVideo = isMp4
                    )
                )
            }

            val tempZip = File(targetDir, "artifact.zip")

            MultiConnectionTransfer.downloadFileParallel(
                baseClient = okHttp,
                url = archiveDownloadUrl,
                authHeader = authHeader(config.token),
                destFile = tempZip,
                threadCount = DOWNLOAD_CONCURRENCY
            ) { pct, speedMBs, mode ->
                onProgress("Download ($mode) $pct% · ${MultiConnectionTransfer.formatSpeed(speedMBs)}")
            }

            onProgress("Mengekstrak file MP4 hasil render...")
            val extracted = mutableListOf<ExtractedArtifactEntry>()
            ZipInputStream(tempZip.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val safeName = File(entry.name).name
                        if (safeName.isNotBlank()) {
                            val outFile = File(targetDir, safeName)
                            if (outFile.canonicalPath.startsWith(canonicalDir)) {
                                outFile.outputStream().use { zis.copyTo(it, 64 * 1024) }
                                val isMp4 = safeName.endsWith(".mp4", ignoreCase = true)
                                extracted.add(
                                    ExtractedArtifactEntry(
                                        fileName = safeName,
                                        sizeBytes = outFile.length(),
                                        cachePath = outFile.absolutePath,
                                        isVideo = isMp4
                                    )
                                )
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            tempZip.delete()

            extracted.sortedWith(
                compareByDescending<ExtractedArtifactEntry> { it.isVideo }
                    .thenByDescending { it.fileName.contains("TIKTOK", ignoreCase = true) }
            )
        }
    }

    suspend fun copyCachedFileToUri(
        context: Context,
        cachePath: String,
        targetUri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(cachePath)
            require(src.exists()) { "File video sementara tidak ditemukan. Ekstrak ulang artifact." }
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                src.inputStream().use { it.copyTo(out, 64 * 1024) }
            } ?: error("Gagal membuka lokasi simpan video.")
            "Video '${src.name}' berhasil disimpan ke perangkat!"
        }
    }

    suspend fun saveCachedVideoDirectlyToGallery(
        context: Context,
        entry: ExtractedArtifactEntry
    ): Result<Uri?> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(entry.cachePath)
            require(src.exists()) { "File video sementara tidak ditemukan." }
            MultiConnectionTransfer.saveVideoToMediaStore(context, src, entry.fileName)
        }
    }

    /**
     * Multi-thread parallel Git blob uploader (4 concurrent HTTP connections) + single atomic Git commit.
     * Supports committing render jobs to an isolated branch (e.g. `render-jobs`) so `main` stays clean.
     */
    private suspend fun commitFilesAtomicallyParallel(
        config: GitHubConfig,
        files: List<Pair<String, ByteArray>>,
        commitMessage: String,
        targetBranchOverride: String? = null,
        onProgress: (String) -> Unit
    ): String {
        val auth = authHeader(config.token)
        val owner = config.owner.trim()
        val repo = config.repo.trim()
        val baseBranch = config.branch.trim().ifBlank { "main" }
        val targetBranch = targetBranchOverride?.trim()?.ifBlank { baseBranch } ?: baseBranch

        onProgress("Membaca HEAD branch '$targetBranch'...")
        val headCommitSha = run {
            val refResp = api.getBranchRef(auth, owner, repo, targetBranch)
            if (refResp.isSuccessful) {
                refResp.body()?.obj?.sha ?: error("SHA commit HEAD tidak valid.")
            } else if (targetBranch != baseBranch) {
                onProgress("Membuat branch khusus '$targetBranch' agar '$baseBranch' tetap bersih...")
                val baseRefResp = api.getBranchRef(auth, owner, repo, baseBranch)
                if (!baseRefResp.isSuccessful) {
                    error("Branch '$baseBranch' tidak ditemukan (HTTP ${baseRefResp.code()}). Pastikan repository tidak kosong.")
                }
                val baseSha = baseRefResp.body()?.obj?.sha ?: error("SHA commit HEAD '$baseBranch' tidak valid.")
                val createResp = api.createRef(
                    auth = auth,
                    owner = owner,
                    repo = repo,
                    body = CreateRefRequest(ref = "refs/heads/$targetBranch", sha = baseSha)
                )
                if (createResp.isSuccessful) {
                    createResp.body()?.obj?.sha ?: baseSha
                } else {
                    val retryResp = api.getBranchRef(auth, owner, repo, targetBranch)
                    if (retryResp.isSuccessful) {
                        retryResp.body()?.obj?.sha ?: baseSha
                    } else {
                        error("Gagal membuat branch '$targetBranch' (HTTP ${createResp.code()}): ${parseErrorBody(createResp.errorBody()?.string())}")
                    }
                }
            } else {
                error("Branch '$targetBranch' tidak ditemukan (HTTP ${refResp.code()}). Pastikan repository tidak kosong (buat minimal 1 README commit).")
            }
        }

        val commitResp = api.getCommit(auth, owner, repo, headCommitSha)
        if (!commitResp.isSuccessful) {
            error("Gagal membaca commit HEAD (HTTP ${commitResp.code()}).")
        }
        val baseTreeSha = commitResp.body()?.tree?.sha ?: error("Tree SHA tidak valid.")

        val totalBytes = files.sumOf { it.second.size.toLong() }.coerceAtLeast(1L)
        val uploadedBytes = AtomicLong(0L)
        val doneCount = AtomicInteger(0)
        val startNs = System.nanoTime()
        val semaphore = Semaphore(UPLOAD_CONCURRENCY)

        onProgress("Upload ${UPLOAD_CONCURRENCY}x Multi-Thread (${files.size} bagian)...")

        val treeEntries = coroutineScope {
            files.map { (path, bytes) ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        val blobResp = api.createBlob(auth, owner, repo, CreateBlobRequest(content = base64, encoding = "base64"))
                        if (!blobResp.isSuccessful) {
                            error("Gagal upload $path (HTTP ${blobResp.code()}): ${parseErrorBody(blobResp.errorBody()?.string())}")
                        }
                        val blobSha = blobResp.body()?.sha ?: error("Blob SHA kosong untuk $path")
                        val done = doneCount.incrementAndGet()
                        val bytesDone = uploadedBytes.addAndGet(bytes.size.toLong())
                        val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                        val speedMBs = (bytesDone / (1024.0 * 1024.0)) / elapsedSec
                        val pct = ((bytesDone * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        onProgress("Upload (${UPLOAD_CONCURRENCY}x Multi-Thread) $pct% · $done/${files.size} · ${MultiConnectionTransfer.formatSpeed(speedMBs)}")
                        TreeEntryRequest(path = path, sha = blobSha)
                    }
                }
            }.awaitAll()
        }

        onProgress("Menyusun Git tree & commit atomik...")
        val treeResp = api.createTree(auth, owner, repo, CreateTreeRequest(baseTree = baseTreeSha, tree = treeEntries))
        if (!treeResp.isSuccessful) {
            error("Gagal membuat Git tree (HTTP ${treeResp.code()}): ${parseErrorBody(treeResp.errorBody()?.string())}")
        }
        val newTreeSha = treeResp.body()?.sha ?: error("New tree SHA kosong.")

        val newCommitResp = api.createCommit(
            auth, owner, repo,
            CreateCommitRequest(
                message = commitMessage,
                tree = newTreeSha,
                parents = listOf(headCommitSha)
            )
        )
        if (!newCommitResp.isSuccessful) {
            error("Gagal membuat commit (HTTP ${newCommitResp.code()}): ${parseErrorBody(newCommitResp.errorBody()?.string())}")
        }
        val newCommitSha = newCommitResp.body()?.sha ?: error("New commit SHA kosong.")

        onProgress("Memperbarui branch '$targetBranch'...")
        val updateResp = api.updateBranchRef(auth, owner, repo, targetBranch, UpdateRefRequest(sha = newCommitSha))
        if (!updateResp.isSuccessful) {
            error("Gagal update branch '$targetBranch' (HTTP ${updateResp.code()}): ${parseErrorBody(updateResp.errorBody()?.string())}")
        }
        return newCommitSha
    }

    suspend fun checkForAppUpdate(config: GitHubConfig): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val owner = config.owner.trim().ifBlank { DEFAULT_UPDATE_OWNER }
            val repo = config.repo.trim().ifBlank { DEFAULT_UPDATE_REPO }
            val auth = config.token.trim().takeIf { it.isNotBlank() }?.let { authHeader(it) }

            val relResp = api.getReleaseByTag(auth, owner, repo, UPDATE_RELEASE_TAG)
            if (!relResp.isSuccessful) {
                val code = relResp.code()
                val msg = when {
                    code == 404 && auth == null ->
                        "Repo $owner/$repo bersifat private atau release '$UPDATE_RELEASE_TAG' belum tersedia. Tempel GitHub PAT (scope repo) di tab GitHub lalu coba lagi."
                    code == 404 ->
                        "Release '$UPDATE_RELEASE_TAG' tidak ditemukan di $owner/$repo (HTTP 404). Pastikan build APK di GitHub Actions sudah selesai."
                    code == 401 || code == 403 ->
                        "GitHub PAT tidak valid atau tidak punya izin baca release di $owner/$repo (HTTP $code)."
                    else ->
                        "Gagal memeriksa update dari $owner/$repo (HTTP $code)."
                }
                error(msg)
            }
            val release = relResp.body() ?: error("Data release GitHub kosong.")
            val assets = release.assets

            // Prefer version.json asset written by build-apk.yml
            val manifestAsset = assets.firstOrNull { it.name.equals("version.json", ignoreCase = true) }
            val manifest = if (manifestAsset != null) {
                fetchVersionManifest(manifestAsset, auth)
            } else null

            val preferredApkName = if (BuildConfig.BUILD_TYPE == "release") "KinetiCode-release.apk" else "KinetiCode-debug.apk"
            val apkAsset = assets.firstOrNull { it.name.equals(preferredApkName, ignoreCase = true) }
                ?: assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                ?: error("File APK belum tersedia di Release '$UPDATE_RELEASE_TAG'.")

            val notes = release.body.orEmpty()
            val fallbackRun = Regex("Run #(\\d+)").find(notes)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val fallbackSha = Regex("commit `([a-fA-F0-9]{6,12})`").find(notes)?.groupValues?.getOrNull(1).orEmpty()

            val remoteCode = manifest?.versionCode?.takeIf { it > 0 }
                ?: if (fallbackRun > 0) fallbackRun + 100 else 0
            val remoteName = manifest?.versionName?.takeIf { it.isNotBlank() }
                ?: if (fallbackRun > 0) "1.0.$fallbackRun" else "Latest"
            val remoteSha = manifest?.commitSha?.takeIf { it.isNotBlank() } ?: fallbackSha

            val hasUpdate = when {
                remoteCode > BuildConfig.VERSION_CODE -> true
                remoteCode == BuildConfig.VERSION_CODE &&
                    remoteSha.isNotBlank() &&
                    BuildConfig.APP_GIT_SHA != "local" &&
                    !remoteSha.equals(BuildConfig.APP_GIT_SHA, ignoreCase = true) -> true
                else -> false
            }

            val useApiUrl = auth != null && apkAsset.apiUrl.isNotBlank()
            val dlUrl = if (useApiUrl) apkAsset.apiUrl else apkAsset.browserDownloadUrl.ifBlank { apkAsset.apiUrl }

            AppUpdateInfo(
                hasUpdate = hasUpdate,
                currentVersionName = BuildConfig.VERSION_NAME,
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentCommitSha = BuildConfig.APP_GIT_SHA,
                latestVersionName = remoteName,
                latestVersionCode = remoteCode,
                latestCommitSha = remoteSha,
                apkName = apkAsset.name,
                apkSizeBytes = apkAsset.size,
                downloadUrl = dlUrl,
                isApiAssetUrl = useApiUrl,
                releaseNotes = notes,
                htmlUrl = release.htmlUrl.ifBlank { "https://github.com/$owner/$repo/releases/tag/$UPDATE_RELEASE_TAG" }
            )
        }
    }

    private fun fetchVersionManifest(asset: ReleaseAssetDto, auth: String?): AppVersionManifestDto? {
        return runCatching {
            val useApi = auth != null && asset.apiUrl.isNotBlank()
            val url = if (useApi) asset.apiUrl else asset.browserDownloadUrl.ifBlank { asset.apiUrl }
            val req = Request.Builder()
                .url(url)
                .apply {
                    if (useApi && auth != null) {
                        header("Authorization", auth)
                        header("Accept", "application/octet-stream")
                    }
                }
                .get()
                .build()
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) return@runCatching null
                moshi.adapter(AppVersionManifestDto::class.java).fromJson(raw)
            }
        }.getOrNull()
    }

    suspend fun downloadAppUpdateApk(
        context: Context,
        config: GitHubConfig,
        updateInfo: AppUpdateInfo,
        onProgress: (percent: Int, speedText: String, progressLabel: String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "apk_updates").apply {
                if (exists()) {
                    listFiles()?.forEach { it.delete() }
                } else {
                    mkdirs()
                }
            }
            val safeName = File(updateInfo.apkName.ifBlank { "KinetiCode-update.apk" }).name
            val destFile = File(updatesDir, safeName)
            val auth = if (updateInfo.isApiAssetUrl) {
                config.token.trim().takeIf { it.isNotBlank() }?.let { authHeader(it) }
            } else null

            MultiConnectionTransfer.downloadFileParallelDetailed(
                baseClient = okHttp,
                url = updateInfo.downloadUrl,
                authHeader = auth,
                destFile = destFile,
                threadCount = UPDATE_DOWNLOAD_CONCURRENCY,
                acceptHeader = if (updateInfo.isApiAssetUrl) "application/octet-stream" else null
            ) { pct, speedMBs, mode, doneBytes, totalBytes ->
                val doneMb = String.format(Locale.US, "%.1f", doneBytes / (1024.0 * 1024.0))
                val totalRef = if (totalBytes > 0) totalBytes else updateInfo.apkSizeBytes
                val totalMb = String.format(Locale.US, "%.1f", totalRef / (1024.0 * 1024.0))
                val speed = MultiConnectionTransfer.formatSpeed(speedMBs)
                onProgress(pct, speed, "$doneMb / $totalMb MB · $mode · $speed")
            }

            if (!destFile.exists() || destFile.length() < 100_000L) {
                error("File APK hasil unduhan tidak lengkap atau rusak.")
            }
            if (updateInfo.apkSizeBytes > 0 && destFile.length() != updateInfo.apkSizeBytes) {
                error("Ukuran APK tidak cocok (${destFile.length()} vs ${updateInfo.apkSizeBytes} bytes). Silakan coba unduh ulang.")
            }

            // Verify packageName matches so Android doesn't fail with a package conflict
            val pm = context.packageManager
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(destFile.absolutePath, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(destFile.absolutePath, 0)
            } ?: error("APK tidak valid atau korup.")

            if (pkgInfo.packageName != context.packageName) {
                error("Package ID APK (${pkgInfo.packageName}) tidak cocok dengan aplikasi ini (${context.packageName}).")
            }

            destFile
        }
    }

    private fun readAssetBytes(context: Context, assetPath: String): ByteArray {
        return context.assets.open(assetPath).use { it.readBytes() }
    }

    private fun parseErrorBody(raw: String?): String {
        if (raw.isNullOrBlank()) return "Unknown error"
        return runCatching {
            val obj = org.json.JSONObject(raw)
            obj.optString("message").ifBlank { raw.take(140) }
        }.getOrDefault(raw.take(140))
    }
}
