package com.glintschedule.app.importer

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PortalLink(
    val label: String,
    val url: String
)

@Serializable
data class SchoolEntry(
    val id: String,
    val name: String,
    val shortNames: List<String> = emptyList(),
    val pinyin: String = "",
    val province: String = "",
    val systemType: String = "auto",
    val portalUrl: String = "",
    val altUrls: List<PortalLink> = emptyList(),
    val desktopUa: Boolean = true,
    val notes: String = "",
    val providerJs: String? = null,
    val parserJs: String? = null,
    val timerJs: String? = null
) {
    val isGeneric: Boolean
        get() = id.startsWith("generic_")

    val hasCustomScript: Boolean
        get() = !parserJs.isNullOrBlank() || !providerJs.isNullOrBlank()
}

object SchoolRegistryParser {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun parseRegistryJson(raw: String): List<SchoolEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<SchoolEntry>>(raw.trim().removePrefix("\uFEFF"))
        }.getOrDefault(emptyList())
    }

    fun encodeRegistry(entries: List<SchoolEntry>): String = json.encodeToString(entries)

    fun search(entries: List<SchoolEntry>, query: String): List<SchoolEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return entries
        return entries.filter { entry ->
            entry.name.lowercase().contains(q) ||
                entry.pinyin.lowercase().contains(q) ||
                entry.province.lowercase().contains(q) ||
                entry.systemType.lowercase().contains(q) ||
                entry.notes.lowercase().contains(q) ||
                entry.shortNames.any { it.lowercase().contains(q) } ||
                entry.altUrls.any { it.label.lowercase().contains(q) || it.url.lowercase().contains(q) }
        }
    }
}

class SchoolRegistryStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("school_registry_prefs", Context.MODE_PRIVATE)

    fun loadBundled(): List<SchoolEntry> {
        return runCatching {
            appContext.assets.open("schools/school_registry.json")
                .bufferedReader()
                .use { it.readText() }
                .let { SchoolRegistryParser.parseRegistryJson(it) }
        }.getOrDefault(emptyList())
    }

    fun loadCustom(): List<SchoolEntry> {
        val raw = prefs.getString(KEY_CUSTOM_ENTRIES, null) ?: return emptyList()
        return SchoolRegistryParser.parseRegistryJson(raw)
    }

    fun saveCustomEntry(entry: SchoolEntry) {
        val updated = loadCustom().filterNot { it.id == entry.id } + entry
        prefs.edit().putString(KEY_CUSTOM_ENTRIES, SchoolRegistryParser.encodeRegistry(updated)).apply()
    }

    fun mergeRemoteEntries(remoteJson: String): Int {
        val parsed = SchoolRegistryParser.parseRegistryJson(remoteJson)
        if (parsed.isEmpty()) return 0
        val existing = loadCustom().associateBy { it.id }.toMutableMap()
        parsed.forEach { existing[it.id] = it }
        prefs.edit().putString(KEY_CUSTOM_ENTRIES, SchoolRegistryParser.encodeRegistry(existing.values.toList())).apply()
        return parsed.size
    }

    fun loadAllMerged(): List<SchoolEntry> {
        val custom = loadCustom()
        val bundled = loadBundled()
        val customIds = custom.map { it.id }.toSet()
        return custom + bundled.filterNot { it.id in customIds }
    }

    companion object {
        private const val KEY_CUSTOM_ENTRIES = "custom_school_entries_json"
    }
}
