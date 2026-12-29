package com.glintschedule.app.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SchoolRegistryTest {

    private fun loadActualRegistry(): List<SchoolEntry> {
        val candidates = listOf(
            File("src/main/assets/schools/school_registry.json"),
            File("app/src/main/assets/schools/school_registry.json")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate school_registry.json from ${File(".").absolutePath}")
        return SchoolRegistryParser.parseRegistryJson(file.readText(Charsets.UTF_8))
    }

    @Test
    fun bundledRegistryIsValidHasUniqueIdsNamesAnd200PlusEntries() {
        val entries = loadActualRegistry()
        assertTrue("Expected at least 200 entries, got ${entries.size}", entries.size >= 200)
        val ids = entries.map { it.id }
        assertEquals("Duplicate school IDs found", ids.size, ids.toSet().size)
        val names = entries.map { it.name }
        assertEquals("Duplicate school names found", names.size, names.toSet().size)
        assertTrue(entries.all { it.name.isNotBlank() && it.systemType.isNotBlank() })
    }

    @Test
    fun hbuIsSingleEntryWithMultiplePortalEntrances() {
        val entries = loadActualRegistry()
        val hbuMatches = SchoolRegistryParser.search(entries, "河北大学").filter { it.name == "河北大学" }
        assertEquals("Expected exactly 1 Hebei University entry", 1, hbuMatches.size)
        val hbu = hbuMatches.first()
        assertTrue("Expected at least 3 altUrls for HBU", hbu.altUrls.size >= 3)
        val urls = hbu.altUrls.map { it.url }
        assertTrue(urls.contains("https://v.hbu.cn/"))
        assertTrue(urls.contains("http://zhjw.hbu.cn/"))
        assertTrue(urls.contains("https://cas.hbu.edu.cn/"))
    }

    @Test
    fun searchMatchesNameShortNamePinyinProvinceAndSystemType() {
        val entries = loadActualRegistry()
        assertTrue(SchoolRegistryParser.search(entries, "hbu").any { it.id == "hbu" })
        assertTrue(SchoolRegistryParser.search(entries, "清华").any { it.id == "thu" })
        assertTrue(SchoolRegistryParser.search(entries, "河北").size >= 10)
        assertTrue(SchoolRegistryParser.search(entries, "浙江").size >= 8)
        assertTrue(SchoolRegistryParser.search(entries, "广东").size >= 10)
        assertTrue(SchoolRegistryParser.search(entries, "正方").size >= 30)
    }
}
