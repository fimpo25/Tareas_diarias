package com.tareas.diarias.data

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.UUID

/** Datos del proyecto Firebase que hace de servidor para sincronizar. */
data class FirebaseConfig(val projectId: String, val appId: String, val apiKey: String) {
    companion object {
        /** Lee el contenido de un google-services.json. */
        fun fromGoogleServicesJson(text: String): FirebaseConfig {
            val json = JSONObject(text.trim())
            val projectId = json.getJSONObject("project_info").getString("project_id")
            val clients = json.getJSONArray("client")
            require(clients.length() > 0) { "El archivo no tiene ninguna app Android" }
            // Preferir el cliente registrado para este paquete, si está.
            var client = clients.getJSONObject(0)
            for (i in 0 until clients.length()) {
                val c = clients.getJSONObject(i)
                val pkg = c.optJSONObject("client_info")?.optJSONObject("android_client_info")
                    ?.optString("package_name")
                if (pkg == "com.tareas.diarias") client = c
            }
            val appId = client.getJSONObject("client_info").getString("mobilesdk_app_id")
            val apiKey = client.getJSONArray("api_key").getJSONObject(0).getString("current_key")
            return FirebaseConfig(projectId, appId, apiKey)
        }
    }
}

/** Código para vincular otro teléfono: servidor + grupo. Se comparte como QR o texto. */
data class LinkCode(val config: FirebaseConfig, val groupId: String, val groupName: String) {
    fun encode(): String {
        val json = JSONObject()
            .put("v", 1)
            .put("p", config.projectId)
            .put("a", config.appId)
            .put("k", config.apiKey)
            .put("g", groupId)
            .put("n", groupName)
        val b64 = Base64.encodeToString(
            json.toString().toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        return PREFIX + b64
    }

    companion object {
        const val PREFIX = "TAREAS1:"

        fun decode(raw: String): LinkCode {
            val text = raw.trim()
            val start = text.indexOf(PREFIX)
            require(start >= 0) { "No es un código de Tareas Diarias" }
            val b64 = text.substring(start + PREFIX.length).takeWhile { !it.isWhitespace() }
            val json = JSONObject(String(Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8))
            return LinkCode(
                FirebaseConfig(json.getString("p"), json.getString("a"), json.getString("k")),
                json.getString("g"),
                json.optString("n", "Grupo"),
            )
        }
    }
}

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("tareas", Context.MODE_PRIVATE)

    val deviceId: String = sp.getString("deviceId", null) ?: UUID.randomUUID().toString().also {
        sp.edit().putString("deviceId", it).apply()
    }

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<FirebaseConfig?> = _config.asStateFlow()

    private val _groupId = MutableStateFlow(sp.getString("groupId", null))
    val groupId: StateFlow<String?> = _groupId.asStateFlow()

    private val _groupName = MutableStateFlow(sp.getString("groupName", "") ?: "")
    val groupName: StateFlow<String> = _groupName.asStateFlow()

    private val _myMemberId = MutableStateFlow(sp.getString("myMemberId", null))
    val myMemberId: StateFlow<String?> = _myMemberId.asStateFlow()

    /** Nombre que uso cuando no estoy en un grupo (para "hecha por"). */
    var myName: String
        get() = sp.getString("myName", "") ?: ""
        set(v) = sp.edit().putString("myName", v).apply()

    /** El nombre del grupo cambió acá y falta subirlo. */
    var metaDirty: Boolean
        get() = sp.getBoolean("metaDirty", false)
        set(v) = sp.edit().putBoolean("metaDirty", v).apply()

    var askedNotifications: Boolean
        get() = sp.getBoolean("askedNotif", false)
        set(v) = sp.edit().putBoolean("askedNotif", v).apply()

    private fun readConfig(): FirebaseConfig? {
        val p = sp.getString("fb_project", null) ?: return null
        val a = sp.getString("fb_app", null) ?: return null
        val k = sp.getString("fb_key", null) ?: return null
        return FirebaseConfig(p, a, k)
    }

    fun setConfig(c: FirebaseConfig?) {
        sp.edit().apply {
            if (c == null) {
                remove("fb_project"); remove("fb_app"); remove("fb_key")
            } else {
                putString("fb_project", c.projectId); putString("fb_app", c.appId); putString("fb_key", c.apiKey)
            }
        }.apply()
        _config.value = c
    }

    fun setGroup(id: String?, name: String) {
        sp.edit().putString("groupId", id).putString("groupName", name).apply()
        _groupName.value = name
        _groupId.value = id
    }

    fun setGroupName(name: String) {
        sp.edit().putString("groupName", name).apply()
        _groupName.value = name
    }

    fun setMyMemberId(id: String?) {
        sp.edit().putString("myMemberId", id).apply()
        _myMemberId.value = id
    }
}
