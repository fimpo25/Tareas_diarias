package com.tareas.diarias.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tareas.diarias.AppContainer
import com.tareas.diarias.container
import com.tareas.diarias.data.MemberEntity
import kotlinx.coroutines.flow.flowOf

@Composable
fun rememberContainer(): AppContainer {
    val context = LocalContext.current
    return remember { context.container }
}

/** Integrantes del grupo actual (vacío si no hay grupo). */
@Composable
fun rememberMembers(c: AppContainer): List<MemberEntity> {
    val groupId by c.prefs.groupId.collectAsStateWithLifecycle()
    val members by remember(groupId) {
        groupId?.let { c.repo.members(it) } ?: flowOf(emptyList())
    }.collectAsStateWithLifecycle(emptyList())
    return members
}
