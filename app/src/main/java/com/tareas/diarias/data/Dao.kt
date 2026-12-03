package com.tareas.diarias.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import android.content.Context
import kotlinx.coroutines.flow.Flow

@Dao
interface TareasDao {
    // ---- Tareas
    @Query("SELECT * FROM tasks WHERE deleted = 0 ORDER BY CASE WHEN timeMinutes IS NULL THEN 1 ELSE 0 END, timeMinutes, title COLLATE NOCASE")
    fun tasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE deleted = 0")
    suspend fun tasksNow(): List<TaskEntity>

    @Query("SELECT * FROM tasks")
    suspend fun allTasksIncludingDeleted(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun task(id: String): TaskEntity?

    @Query("SELECT * FROM tasks WHERE id = :id")
    fun taskFlow(id: String): Flow<TaskEntity?>

    @Upsert
    suspend fun upsertTask(t: TaskEntity)

    @Query("SELECT * FROM tasks WHERE dirty = 1 AND groupId = :groupId")
    suspend fun dirtyTasks(groupId: String): List<TaskEntity>

    @Query("UPDATE tasks SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun cleanTask(id: String, updatedAt: Long)

    @Query("SELECT * FROM tasks WHERE assigneeId = :memberId AND deleted = 0")
    suspend fun tasksOf(memberId: String): List<TaskEntity>

    // ---- Cumplimientos
    @Query("SELECT * FROM completions WHERE date BETWEEN :from AND :to")
    fun completionsBetween(from: Long, to: Long): Flow<List<CompletionEntity>>

    @Query("SELECT * FROM completions WHERE id = :id")
    suspend fun completion(id: String): CompletionEntity?

    @Upsert
    suspend fun upsertCompletion(c: CompletionEntity)

    @Query("SELECT * FROM completions WHERE dirty = 1 AND groupId = :groupId")
    suspend fun dirtyCompletions(groupId: String): List<CompletionEntity>

    @Query("UPDATE completions SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun cleanCompletion(id: String, updatedAt: Long)

    // ---- Integrantes
    @Query("SELECT * FROM members WHERE groupId = :groupId AND deleted = 0 ORDER BY name COLLATE NOCASE")
    fun members(groupId: String): Flow<List<MemberEntity>>

    @Query("SELECT * FROM members WHERE id = :id")
    suspend fun member(id: String): MemberEntity?

    @Upsert
    suspend fun upsertMember(m: MemberEntity)

    @Query("SELECT * FROM members WHERE dirty = 1 AND groupId = :groupId")
    suspend fun dirtyMembers(groupId: String): List<MemberEntity>

    @Query("UPDATE members SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun cleanMember(id: String, updatedAt: Long)

    // ---- Salir de un grupo
    @Query("DELETE FROM tasks WHERE groupId = :groupId")
    suspend fun deleteGroupTasks(groupId: String)

    @Query("DELETE FROM completions WHERE groupId = :groupId")
    suspend fun deleteGroupCompletions(groupId: String)

    @Query("DELETE FROM members WHERE groupId = :groupId")
    suspend fun deleteGroupMembers(groupId: String)
}

@Database(
    entities = [TaskEntity::class, CompletionEntity::class, MemberEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): TareasDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "tareas.db").build()
    }
}
