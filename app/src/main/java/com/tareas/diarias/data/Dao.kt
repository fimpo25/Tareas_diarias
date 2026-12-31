package com.tareas.diarias.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

    // ---- Listas
    @Query("SELECT * FROM lists WHERE deleted = 0 ORDER BY createdAt DESC")
    fun lists(): Flow<List<ListEntity>>

    @Query("SELECT * FROM lists WHERE id = :id")
    fun listFlow(id: String): Flow<ListEntity?>

    @Query("SELECT * FROM lists WHERE id = :id")
    suspend fun list(id: String): ListEntity?

    @Upsert
    suspend fun upsertList(l: ListEntity)

    @Query("SELECT * FROM lists WHERE dirty = 1 AND groupId = :groupId")
    suspend fun dirtyLists(groupId: String): List<ListEntity>

    @Query("UPDATE lists SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun cleanList(id: String, updatedAt: Long)

    @Query("SELECT * FROM list_items WHERE deleted = 0")
    fun allItems(): Flow<List<ListItemEntity>>

    @Query("SELECT * FROM list_items WHERE listId = :listId AND deleted = 0 ORDER BY position")
    fun items(listId: String): Flow<List<ListItemEntity>>

    @Query("SELECT * FROM list_items WHERE listId = :listId AND deleted = 0 ORDER BY position")
    suspend fun itemsNow(listId: String): List<ListItemEntity>

    @Query("SELECT * FROM list_items WHERE id = :id")
    suspend fun item(id: String): ListItemEntity?

    @Upsert
    suspend fun upsertItem(i: ListItemEntity)

    @Upsert
    suspend fun upsertItems(i: List<ListItemEntity>)

    @Query("SELECT * FROM list_items WHERE dirty = 1 AND groupId = :groupId")
    suspend fun dirtyItems(groupId: String): List<ListItemEntity>

    @Query("UPDATE list_items SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun cleanItem(id: String, updatedAt: Long)

    // ---- Salir de un grupo
    @Query("DELETE FROM tasks WHERE groupId = :groupId")
    suspend fun deleteGroupTasks(groupId: String)

    @Query("DELETE FROM completions WHERE groupId = :groupId")
    suspend fun deleteGroupCompletions(groupId: String)

    @Query("DELETE FROM members WHERE groupId = :groupId")
    suspend fun deleteGroupMembers(groupId: String)

    @Query("DELETE FROM lists WHERE groupId = :groupId")
    suspend fun deleteGroupLists(groupId: String)

    @Query("DELETE FROM list_items WHERE groupId = :groupId")
    suspend fun deleteGroupItems(groupId: String)
}

@Database(
    entities = [
        TaskEntity::class, CompletionEntity::class, MemberEntity::class,
        ListEntity::class, ListItemEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): TareasDao

    companion object {
        /** v2: listas. Conserva todas las tareas existentes. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `lists` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`color` INTEGER NOT NULL, `groupId` TEXT, `createdBy` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "`deleted` INTEGER NOT NULL, `dirty` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lists_groupId` ON `lists` (`groupId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `list_items` (`id` TEXT NOT NULL, `listId` TEXT NOT NULL, " +
                        "`text` TEXT NOT NULL, `checked` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
                        "`checkedBy` TEXT NOT NULL, `groupId` TEXT, `updatedAt` INTEGER NOT NULL, " +
                        "`deleted` INTEGER NOT NULL, `dirty` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_list_items_listId` ON `list_items` (`listId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_list_items_groupId` ON `list_items` (`groupId`)")
            }
        }

        /** v3: listas de gastos (tipo, comensales e importe). */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `lists` ADD COLUMN `kind` TEXT NOT NULL DEFAULT 'items'")
                db.execSQL("ALTER TABLE `lists` ADD COLUMN `people` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `list_items` ADD COLUMN `amount` REAL")
            }
        }

        /** v4: quién pagó cada gasto. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `list_items` ADD COLUMN `paidBy` TEXT NOT NULL DEFAULT ''")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "tareas.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}
