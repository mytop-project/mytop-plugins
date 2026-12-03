package dev.droidtop.pluginhost

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The ids a signed manifest carries; renaming one would make every installed plugin unreadable. */
class PluginKindAndCapabilityTest {
    @Test
    fun `kind ids are the strings manifests carry`() {
        assertEquals(
            listOf("native_bundle", "python", "flutter_embed", "app_interface"),
            PluginKind.entries.map { it.id },
        )
    }

    @Test
    fun `capability ids are the closed set manifests are checked against`() {
        assertEquals(
            listOf("acquire_content", "metadata_source", "library_action", "status_tile", "settings_rows", "app_status"),
            PluginCapability.entries.map { it.id },
        )
    }

    @Test
    fun `fromId trims, ignores case and answers null for an unknown id`() {
        assertEquals(PluginKind.PYTHON, PluginKind.fromId("  Python "))
        assertEquals(PluginCapability.STATUS_TILE, PluginCapability.fromId("STATUS_TILE"))
        assertNull(PluginKind.fromId("lua"))
        assertNull(PluginCapability.fromId("root"))
    }
}
