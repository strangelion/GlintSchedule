package com.pureschedule.app.importer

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
    fun bundledRegistryIsValidHasUniqueIdsAnd50PlusEntries() {
        val entries = loadActualRegistry()
        assertTrue("Expected at least 50 entries, got ${entries.size}", entries.size >= 50)
        val ids = entries.map { it.id }
        assertEquals("Duplicate school IDs found", ids.size, ids.toSet().size)
        assertTrue(entries.all { it.name.isNotBlank() && it.systemType.isNotBlank() })
    }

    @Test
    fun searchMatchesNameShortNamePinyinAndSystemType() {
        val entries = loadActualRegistry()
        val hbu = entries.firstOrNull { it.id == "hbu" }
        val hbuVpn = entries.firstOrNull { it.id == "hbu_vpn" }
        val hbuCas = entries.firstOrNull { it.id == "hbu_cas" }
        assertEquals("http://zhjw.hbu.cn/", hbu?.portalUrl)
        assertEquals("https://v.hbu.cn/", hbuVpn?.portalUrl)
        assertEquals("https://cas.hbu.edu.cn/", hbuCas?.portalUrl)
        assertTrue(SchoolRegistryParser.search(entries, "河北大学").size >= 3)
        assertTrue(SchoolRegistryParser.search(entries, "hbu").any { it.id == "hbu_vpn" })
        assertTrue(SchoolRegistryParser.search(entries, "清华").any { it.id == "thu" })
        assertTrue(SchoolRegistryParser.search(entries, "正方").size >= 5)
    }
}
