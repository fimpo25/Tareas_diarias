package com.tareas.diarias.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Tipos de repetición de una tarea. */
object Repeat {
    const val ONCE = "ONCE"
    const val DAILY = "DAILY"
    const val WEEKLY = "WEEKLY"
    const val MONTHLY = "MONTHLY"
}

/**
 * Una tarea. Si [groupId] es null es privada de este teléfono; si no, se sincroniza con el grupo
 * y [assigneeId] indica a qué integrante está asignada.
 * Las fechas son días (LocalDate.toEpochDay) y los instantes milisegundos.
 */
@Entity(tableName = "tasks", indices = [Index("groupId"), Index("assigneeId")])
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val notes: String = "",
    val color: Int = 0,
    val assigneeId: String? = null,
    val groupId: String? = null,
    val repeat: String = Repeat.DAILY,
    val interval: Int = 1,
    /** Bits lunes=1, martes=2, miércoles=4 … domingo=64. */
    val weekDays: Int = 0,
    val monthDay: Int = 1,
    val startDate: Long,
    val endDate: Long? = null,
    /** Minutos desde las 00:00, o null si no tiene hora. */
    val timeMinutes: Int? = null,
    val remind: Boolean = false,
    val createdBy: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    val dirty: Boolean = false,
)

/** Registro de una tarea hecha (o desmarcada) en un día concreto. id = "<taskId>_<día>". */
@Entity(tableName = "completions", indices = [Index("taskId"), Index("date"), Index("groupId")])
data class CompletionEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val date: Long,
    val done: Boolean,
    val doneAt: Long = 0,
    /** Nombre de quien la marcó (puede ser otro integrante del grupo). */
    val doneBy: String = "",
    val groupId: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val dirty: Boolean = false,
) {
    companion object {
        fun idFor(taskId: String, date: Long) = "${taskId}_$date"
    }
}

/** Integrante de un grupo. Puede tener un teléfono vinculado o no (lo maneja otro). */
@Entity(tableName = "members", indices = [Index("groupId")])
data class MemberEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val name: String,
    val color: Int = 0,
    /** Id del teléfono que eligió ser este integrante, si hay. */
    val deviceId: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    val dirty: Boolean = false,
)

/** Tipos de lista. */
object ListKind {
    /** Cosas para tachar. */
    const val ITEMS = "items"
    /** Conceptos con importe, para dividir entre comensales. */
    const val EXPENSES = "expenses"
}

/** Una lista de cosas (compras, valija…). Si [groupId] no es null se comparte con el grupo. */
@Entity(tableName = "lists", indices = [Index("groupId")])
data class ListEntity(
    @PrimaryKey val id: String,
    val name: String,
    val color: Int = 0,
    @ColumnInfo(defaultValue = "'items'") val kind: String = ListKind.ITEMS,
    /** Cantidad de comensales (listas de gastos). */
    @ColumnInfo(defaultValue = "1") val people: Int = 1,
    val groupId: String? = null,
    val createdBy: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    val dirty: Boolean = false,
)

/** Un renglón de una lista. */
@Entity(tableName = "list_items", indices = [Index("listId"), Index("groupId")])
data class ListItemEntity(
    @PrimaryKey val id: String,
    val listId: String,
    val text: String,
    /** Importe (listas de gastos). */
    val amount: Double? = null,
    /** Quién pagó este gasto (listas de gastos); vacío = sin indicar. */
    @ColumnInfo(defaultValue = "''") val paidBy: String = "",
    val checked: Boolean = false,
    /** Orden dentro de la lista (más chico = más arriba). */
    val position: Long = System.currentTimeMillis(),
    /** Nombre de quien lo tachó. */
    val checkedBy: String = "",
    val groupId: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    val dirty: Boolean = false,
)
