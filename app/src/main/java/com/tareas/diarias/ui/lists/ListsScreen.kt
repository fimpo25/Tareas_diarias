package com.tareas.diarias.ui.lists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tareas.diarias.data.ListEntity
import com.tareas.diarias.data.ListItemEntity
import com.tareas.diarias.data.ListKind
import com.tareas.diarias.data.formatMoney
import androidx.compose.material3.FilterChip
import com.tareas.diarias.ui.ColorPicker
import com.tareas.diarias.ui.EmptyState
import com.tareas.diarias.ui.rememberContainer
import com.tareas.diarias.ui.theme.paletteColor
import kotlinx.coroutines.launch

@Composable
fun ListsScreen(onOpenList: (String) -> Unit) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val lists by remember { c.repo.lists() }.collectAsStateWithLifecycle(emptyList())
    val items by remember { c.repo.allItems() }.collectAsStateWithLifecycle(emptyList())
    val groupId by c.prefs.groupId.collectAsStateWithLifecycle()
    val byList = items.groupBy { it.listId }
    var creating by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Listas") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Nueva lista") },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (lists.isEmpty()) {
                item {
                    EmptyState(
                        "Todavía no hay listas",
                        "Armá listas de compras, de la valija, de regalos… y tachá a medida que avanzás.",
                    ) {
                        Button(onClick = { creating = true }) { Text("Crear lista") }
                    }
                }
            }
            items(lists, key = { it.id }) { l ->
                ListCard(l, byList[l.id].orEmpty()) { onOpenList(l.id) }
            }
        }
    }

    if (creating) {
        ListDialog(
            title = "Nueva lista",
            initialName = "",
            initialColor = lists.size,
            canShare = groupId != null,
            initialShared = false,
            chooseKind = true,
            onDismiss = { creating = false },
        ) { name, color, shared, kind ->
            creating = false
            scope.launch {
                val id = c.repo.createList(name, color, shared, kind)
                onOpenList(id)
            }
        }
    }
}

@Composable
private fun ListCard(l: ListEntity, items: List<ListItemEntity>, onClick: () -> Unit) {
    val done = items.count { it.checked }
    val total = items.size
    val color = paletteColor(l.color)
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Box(
                Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .background(color),
            )
            Column(Modifier.padding(16.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        l.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (l.groupId != null) {
                        Icon(
                            Icons.Default.Group, "Compartida con el grupo",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (l.kind == ListKind.EXPENSES) {
                    val sum = items.sumOf { it.amount ?: 0.0 }
                    val people = l.people.coerceAtLeast(1)
                    Text(
                        "Total ${formatMoney(sum)} · ${people} ${if (people == 1) "persona" else "personas"}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "${formatMoney(sum / people)} por persona",
                        style = MaterialTheme.typography.titleSmall,
                        color = color,
                        fontWeight = FontWeight.Bold,
                    )
                } else {
                val pending = items.filter { !it.checked }.sortedBy { it.position }
                Text(
                    when {
                        total == 0 -> "Vacía"
                        done == total -> "Todo tachado ($total)"
                        else -> "Faltan ${total - done} de $total"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (pending.isNotEmpty()) {
                    Text(
                        pending.take(4).joinToString(" · ") { it.text } + if (pending.size > 4) " …" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (total > 0) {
                    LinearProgressIndicator(
                        progress = { done.toFloat() / total },
                        color = color,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                    )
                }
                }
            }
        }
    }
}

@Composable
fun ListDialog(
    title: String,
    initialName: String,
    initialColor: Int,
    canShare: Boolean,
    initialShared: Boolean,
    alreadyShared: Boolean = false,
    chooseKind: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (name: String, color: Int, shared: Boolean, kind: String) -> Unit,
) {
    var kind by remember { mutableStateOf(ListKind.ITEMS) }
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableIntStateOf(Math.floorMod(initialColor, 10)) }
    var shared by remember { mutableStateOf(initialShared) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (chooseKind) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = kind == ListKind.ITEMS,
                            onClick = { kind = ListKind.ITEMS },
                            label = { Text("Lista de cosas") },
                        )
                        FilterChip(
                            selected = kind == ListKind.EXPENSES,
                            onClick = { kind = ListKind.EXPENSES },
                            label = { Text("Gastos a dividir") },
                        )
                    }
                }
                OutlinedTextField(
                    name, { name = it },
                    label = { Text("Nombre") },
                    placeholder = { Text(if (kind == ListKind.EXPENSES) "Ej.: Asado del sábado" else "Ej.: Supermercado") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                ColorPicker(color) { color = it }
                if (canShare && !alreadyShared) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Compartir con el grupo", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Todos la ven y pueden agregar o tachar.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(checked = shared, onCheckedChange = { shared = it })
                    }
                } else if (alreadyShared) {
                    Text(
                        "Compartida con el grupo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, color, shared, kind) }, enabled = name.isNotBlank()) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
