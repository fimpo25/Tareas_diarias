package com.tareas.diarias.ui.lists

import android.content.Intent
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tareas.diarias.data.ListItemEntity
import com.tareas.diarias.data.ListKind
import com.tareas.diarias.ui.ConfirmDialog
import com.tareas.diarias.ui.rememberContainer
import com.tareas.diarias.ui.theme.paletteColor
import kotlinx.coroutines.launch

@Composable
fun ListDetailScreen(listId: String, onBack: () -> Unit) {
    val c = rememberContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val list by remember(listId) { c.repo.listFlow(listId) }.collectAsStateWithLifecycle(null)
    val items by remember(listId) { c.repo.items(listId) }.collectAsStateWithLifecycle(emptyList())
    val groupId by c.prefs.groupId.collectAsStateWithLifecycle()

    var input by rememberSaveable { mutableStateOf("") }
    var showChecked by rememberSaveable { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var editingList by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ListItemEntity?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    // Si la borraron (acá o desde otro teléfono), volver.
    LaunchedEffect(list?.deleted) { if (list?.deleted == true) onBack() }

    val l = list
    if (l != null && l.kind == ListKind.EXPENSES) {
        ExpensesScreen(l, items, onBack)
        return
    }
    val color = paletteColor(l?.color ?: 0)
    val pending = items.filter { !it.checked }
    val checked = items.filter { it.checked }

    fun add() {
        val text = input
        if (text.isBlank()) return
        input = ""
        scope.launch { c.repo.addItems(listId, text) }
    }

    fun shareText() {
        val name = l?.name ?: return
        val body = buildString {
            append(name).append('\n')
            pending.forEach { append("☐ ").append(it.text).append('\n') }
            checked.forEach { append("☑ ").append(it.text).append('\n') }
        }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body.trim())
        context.startActivity(Intent.createChooser(send, "Compartir lista"))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(l?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (l?.groupId != null) {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Default.Group, "Compartida", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
                },
                actions = {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Más") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Editar lista") }, onClick = { menu = false; editingList = true })
                        DropdownMenuItem(
                            text = { Text("Desmarcar todo") },
                            enabled = checked.isNotEmpty(),
                            onClick = { menu = false; scope.launch { c.repo.uncheckAll(listId) } },
                        )
                        DropdownMenuItem(
                            text = { Text("Borrar tachados") },
                            enabled = checked.isNotEmpty(),
                            onClick = { menu = false; scope.launch { c.repo.clearChecked(listId) } },
                        )
                        DropdownMenuItem(text = { Text("Compartir como texto") }, onClick = { menu = false; shareText() })
                        DropdownMenuItem(
                            text = { Text("Borrar lista", color = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; confirmDelete = true },
                        )
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("Agregar…") },
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { add() }),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focus),
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledIconButton(onClick = { add(); focus.requestFocus() }, enabled = input.isNotBlank()) {
                        Icon(Icons.AutoMirrored.Filled.Send, "Agregar")
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            if (items.isEmpty()) {
                item {
                    Text(
                        "Escribí abajo y tocá ➤ para agregar. Si pegás varias líneas, se agrega una por renglón.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
            items(pending, key = { it.id }) { item ->
                ItemRow(
                    item, color, showBy = false,
                    onToggle = { scope.launch { c.repo.toggleItem(item.id) } },
                    onEdit = { editingItem = item },
                    onDelete = { scope.launch { c.repo.deleteItem(item.id) } },
                )
            }
            if (checked.isNotEmpty()) {
                item(key = "hdr") {
                    Column {
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .combinedClickable(onClick = { showChecked = !showChecked })
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(if (showChecked) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Tachados (${checked.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { scope.launch { c.repo.clearChecked(listId) } }) { Text("Borrar") }
                        }
                    }
                }
                if (showChecked) {
                    items(checked, key = { it.id }) { item ->
                        ItemRow(
                            item, color, showBy = l?.groupId != null,
                            onToggle = { scope.launch { c.repo.toggleItem(item.id) } },
                            onEdit = { editingItem = item },
                            onDelete = { scope.launch { c.repo.deleteItem(item.id) } },
                        )
                    }
                }
            }
        }
    }

    if (editingList && l != null) {
        ListDialog(
            title = "Editar lista",
            initialName = l.name,
            initialColor = l.color,
            canShare = groupId != null,
            initialShared = l.groupId != null,
            alreadyShared = l.groupId != null,
            onDismiss = { editingList = false },
        ) { name, col, shared, _ ->
            editingList = false
            scope.launch { c.repo.updateList(listId, name, col, shared) }
        }
    }

    editingItem?.let { item ->
        var text by remember(item.id) { mutableStateOf(item.text) }
        AlertDialog(
            onDismissRequest = { editingItem = null },
            title = { Text("Editar") },
            text = {
                OutlinedTextField(
                    text, { text = it },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        editingItem = null
                        scope.launch { c.repo.editItem(item.id, text) }
                    },
                    enabled = text.isNotBlank(),
                ) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = {
                    editingItem = null
                    scope.launch { c.repo.deleteItem(item.id) }
                }) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
            },
        )
    }

    if (confirmDelete && l != null) {
        ConfirmDialog(
            title = "Borrar lista",
            text = if (l.groupId != null) "Se borra «${l.name}» para todo el grupo." else "Se borra «${l.name}» con todo su contenido.",
            confirm = "Borrar",
            onDismiss = { confirmDelete = false },
        ) {
            confirmDelete = false
            scope.launch {
                c.repo.deleteList(listId)
                onBack()
            }
        }
    }
}

@Composable
private fun ItemRow(
    item: ListItemEntity,
    color: androidx.compose.ui.graphics.Color,
    showBy: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onToggle, onLongClick = onEdit)
            .padding(start = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = item.checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(checkedColor = color, uncheckedColor = color),
        )
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(
                item.text,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                color = if (item.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (showBy && item.checkedBy.isNotBlank()) {
                Text(
                    "por ${item.checkedBy}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Default.Close, "Quitar",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
