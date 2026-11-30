package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "render_projects")
data class RenderProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val jobId: String,
    val songTitle: String,
    val artistName: String,
    val fileName: String,
    val fnName: String,
    val languageSkin: String,
    val mediaName: String,
    val mediaUri: String,
    val durationSec: Double,
    val startSec: Double,
    val lyricsJson: String,
    val cameraPreset: String,
    val darkFx: Float,
    val monitorFx: Float,
    val blurAmount: Float,
    val fps: Int,
    val status: String,
    val repoFullName: String,
    val updatedAt: Long = System.currentTimeMillis()
)
