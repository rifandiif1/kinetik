package com.example.domain

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object LocalZipExporter {

    private val skillKitMapping = listOf(
        "skill_kit/render-video.yml" to ".github/workflows/render-video.yml",
        "skill_kit/package.json" to "studio/package.json",
        "skill_kit/engine.js" to "studio/engine.js",
        "skill_kit/index.html" to "studio/index.html",
        "skill_kit/server.mjs" to "studio/server.mjs",
        "skill_kit/extract_audio_beats.mjs" to "studio/scripts/extract_audio_beats.mjs",
        "skill_kit/render_120fps.mjs" to "studio/scripts/render_120fps.mjs",
        "skill_kit/tiktok_prep.mjs" to "studio/scripts/tiktok_prep.mjs"
    )

    suspend fun exportBundle(
        context: Context,
        targetZipUri: Uri,
        jobId: String,
        slug: String,
        choreographyJs: String,
        jobJson: String,
        mediaUri: Uri?,
        mediaFileName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(targetZipUri)?.use { os ->
                ZipOutputStream(os).use { zos ->
                    // 1. Skill kit + GitHub Actions workflow
                    for ((assetPath, zipPath) in skillKitMapping) {
                        val bytes = context.assets.open(assetPath).use { it.readBytes() }
                        zos.putNextEntry(ZipEntry(zipPath))
                        zos.write(bytes)
                        zos.closeEntry()
                    }

                    // 2. Generated choreography.js
                    zos.putNextEntry(ZipEntry("jobs/$jobId/choreography.js"))
                    zos.write(choreographyJs.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()

                    // 3. Job metadata
                    zos.putNextEntry(ZipEntry("jobs/$jobId/job.json"))
                    zos.write(jobJson.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()

                    // 4. Uploaded audio/video media file
                    if (mediaUri != null) {
                        context.contentResolver.openInputStream(mediaUri)?.use { mediaIn ->
                            zos.putNextEntry(ZipEntry("jobs/$jobId/$mediaFileName"))
                            mediaIn.copyTo(zos)
                            zos.closeEntry()
                        }
                    }

                    // 5. Quick README
                    val readme = """
                        # KinetiCode GitHub Actions Render Kit

                        1. Push isi ZIP ini ke repository GitHub Anda.
                        2. Buka tab **Actions** -> **Render KinetiCode Video** -> **Run workflow**.
                        3. Isi parameter:
                           - `job_id`: `$jobId`
                           - `slug`: `$slug`
                           - `audio_file`: `$mediaFileName`
                        4. Setelah selesai, download artifact MP4 (TikTok HD 60fps & Master FHD) + QA contact sheet!
                    """.trimIndent()
                    zos.putNextEntry(ZipEntry("README.md"))
                    zos.write(readme.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
            } ?: error("Tidak bisa membuka tujuan file ZIP.")
            "Bundle ZIP berhasil diekspor ($slug)"
        }
    }
}
