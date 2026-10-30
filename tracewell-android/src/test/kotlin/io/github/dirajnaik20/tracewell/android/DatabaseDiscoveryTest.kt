package io.github.dirajnaik20.tracewell.android

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DatabaseDiscoveryTest {
    private val sizes = mapOf(
        "app.db" to 4_000L, "app.db-wal" to 9_000_000L, "app.db-journal" to 500L,
        "app.db-shm" to 32_768L, "cache.db" to 1_000L,
    )

    @Test
    fun picksTheLargestRealDatabaseAndIgnoresSqliteSidecarFiles() {
        assertEquals("app.db", DatabaseDiscovery.pick(sizes.keys.toList()) { sizes.getValue(it) })
    }

    @Test
    fun returnsNullWhenThereIsNoDatabase() {
        assertNull(DatabaseDiscovery.pick(emptyList()) { 0 })
        assertNull(DatabaseDiscovery.pick(listOf("x.db-journal", "x.db-wal")) { 1 })
    }
}
