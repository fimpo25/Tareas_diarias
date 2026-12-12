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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tareas.diarias.data.ListEntity
import com.tareas.diarias.data.ListItemEntity
import com.tareas.diarias.data.formatMoney
import com.tareas.diarias.data.parseAmount
import com.tareas.diarias.ui.ConfirmDialog
import com.tareas.diarias.ui.TextInputDialog
import com.tareas.diarias.ui.rememberContainer
import com.tareas.diarias.ui.theme.paletteColor
import kotlinx.coroutines.launch

/** Lista de gastos: conceptos con importe, total y cuánto le toca a cada comensal. */
@Composable
fun ExpensesScreen(l: ListEntity, items: List<ListItemEntity>, onBack: () -> Unit) {
    val c = rememberContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val groupId by c.prefs.groupId.collectAsStateWithLifecycle()
    val color = paletteColor(l.color)

    var concept by rememberSaveable { mutableStateOf("") }
    var amountText by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var editingList by remember { mutableStateOf(false) }
    var editingPeople by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ListItemEntity?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val conceptFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }

    val total = items.sumOf { it.amount ?: 0.0 }
    val people = l.people.coerceAtLeast(1)
    val perPerson = total / people
    val amount = parseAmount(amountText)
    val canAdd = concept.isNotBlank() && amount != null

    fun add() {
        if (!canAdd) {
            // Si escribió varias líneas con importes ("Carne 25000"), se cargan todas juntas.
            if (concept.contains('\n')) {
                val text = concept
                concept = ""
                scope.launch { c.repo.addItems(l.id, text) }
            }
            return
        }
        val text = concept
        val a = amount
        concept = ""
        amountText = ""
        scope.launch { c.repo.addItems(l.id, text, a) }
        conceptFocus.requestFocus()
    }

    fun shareText() {
        val body = buildString {
            append(l.name).append('\n')
            items.forEach { append("• ").append(it.text).append(": ").append(formatMoney(it.amount ?: 0.0)).append('\n') }
            append('\n')
            append("Total: ").append(formatMoney(total)).append('\n')
            append("Comensales: ").append(people).append('\n')
            append("Por persona: ").append(formatMoney(perPerson))
        }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body)
        context.startActivity(Intent.createChooser(send, "Compartir gastos"))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(l.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (l.groupId != null) {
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
                        DropdownMenuItem(text = { Text("Editar") }, onClick = { menu = false; editingList = true })
                        DropdownMenuItem(text = { Text("Compartir como texto") }, onClick = { menu = false; shareText() })
                        DropdownMenuItem(
                            text = { Text("Borrar", color = MaterialTheme.colorScheme.error) },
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
                        value = concept,
                        onValueChange = { concept = it },
                        placeholder = { Text("Concepto") },
                        maxLines = 3,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(onNext = { amountFocus.requestFocus() }),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .focusRequester(conceptFocus),
                    )
                    Spacer(Modifier.width(6.dp))
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } },
                        placeholder = { Text("$") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { add() }),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(amountFocus),
                    )
                    Spacer(Modifier.width(6.dp))
                    FilledIconButton(onClick = { add() }, enabled = canAdd || concept.contains('\n')) {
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // ---------------------------------------------- Resumen
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Total", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(formatMoney(total), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Comensales", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            FilledTonalIconButton(
                                onClick = { scope.launch { c.repo.setPeople(l.id, people - 1) } },
                                enabled = people > 1,
                            ) { Icon(Icons.Default.Remove, "Uno menos") }
                            Text(
                                people.toString(),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp)
                                    .combinedClickable(onClick = { editingPeople = true }),
                            )
                            FilledTonalIconButton(onClick = { scope.launch { c.repo.setPeople(l.id, people + 1) } }) {
                                Icon(Icons.Default.Add, "Uno más")
                            }
                        }
                        HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Por persona",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                formatMoney(perPerson),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            if (items.isEmpty()) {
                item {
                    Text(
                        "Cargá abajo cada concepto con su importe (por ejemplo «Carne» y «45000»). " +
                            "También podés pegar varias líneas tipo «Carne 45.000» en el concepto.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }

            items(items, key = { it.id }) { item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .combinedClickable(onClick = { editingItem = item }, onLongClick = { editingItem = item })
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "•",
                        color = color,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                    Text(
                        item.text,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        item.amount?.let { formatMoney(it) } ?: "—",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(onClick = { scope.launch { c.repo.deleteItem(item.id) } }) {
                        Icon(
                            Icons.Default.Close, "Quitar",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ Diálogos
    editingItem?.let { item ->
        var text by remember(item.id) { mutableStateOf(item.text) }
        var amt by remember(item.id) {
            mutableStateOf(item.amount?.let { formatMoney(it).removePrefix("$ ") } ?: "")
        }
        val parsed = parseAmount(amt)
        AlertDialog(
            onDismissRequest = { editingItem = null },
            title = { Text("Editar gasto") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        text, { text = it },
                        label = { Text("Concepto") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                    OutlinedTextField(
                        amt, { amt = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } },
                        label = { Text("Importe") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        editingItem = null
                        scope.launch { c.repo.editItem(item.id, text, parsed) }
                    },
                    enabled = text.isNotBlank() && parsed != null,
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

    if (editingPeople) {
        TextInputDialog(
            title = "Comensales",
            initial = people.toString(),
            label = "Cantidad de personas",
            onDismiss = { editingPeople = false },
        ) { v ->
            editingPeople = false
            v.trim().toIntOrNull()?.let { n -> scope.launch { c.repo.setPeople(l.id, n) } }
        }
    }

    if (editingList) {
        ListDialog(
            title = "Editar",
            initialName = l.name,
            initialColor = l.color,
            canShare = groupId != null,
            initialShared = l.groupId != null,
            alreadyShared = l.groupId != null,
            onDismiss = { editingList = false },
        ) { name, col, shared, _ ->
            editingList = false
            scope.launch { c.repo.updateList(l.id, name, col, shared) }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Borrar",
            text = if (l.groupId != null) "Se borra «${l.name}» para todo el grupo." else "Se borra «${l.name}» con todos sus gastos.",
            confirm = "Borrar",
            onDismiss = { confirmDelete = false },
        ) {
            confirmDelete = false
            scope.launch {
                c.repo.deleteList(l.id)
                onBack()
            }
        }
    }
}
