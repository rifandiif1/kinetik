package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RenderProjectDao {
    @Query("SELECT * FROM render_projects ORDER BY updatedAt DESC")
    fun observeAllProjects(): Flow<List<RenderProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: RenderProjectEntity): Long

    @Query("DELETE FROM render_projects WHERE id = :id")
    suspend fun deleteById(id: Long)
}
