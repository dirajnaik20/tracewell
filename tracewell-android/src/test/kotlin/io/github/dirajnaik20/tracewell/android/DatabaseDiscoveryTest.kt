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

    @Test
    fun skipsDatabasesThatLibrariesCreate() {
        val names = listOf("dcb", "androidx.work.workdb", "chucker.db", "google_app_measurement.db", "com.google.android.datatransport.events")
        val sizes = mapOf(
            "dcb" to 20_000L, "androidx.work.workdb" to 900_000L, "chucker.db" to 5_000_000L,
            "google_app_measurement.db" to 300_000L, "com.google.android.datatransport.events" to 80_000L,
        )
        assertEquals("dcb", DatabaseDiscovery.pick(names) { sizes.getValue(it) })
    }

    @Test
    fun fallsBackToALibraryDatabaseWhenItIsTheOnlyOne() {
        assertEquals("chucker.db", DatabaseDiscovery.pick(listOf("chucker.db")) { 1 })
    }

    @Test
    fun anAppDatabaseWithAnOrdinaryNameIsNotMistakenForALibrary() {
        assertEquals(false, DatabaseDiscovery.isLibraryDatabase("orders.db"))
        assertEquals(false, DatabaseDiscovery.isLibraryDatabase("dcb"))
        assertEquals(true, DatabaseDiscovery.isLibraryDatabase("androidx.work.workdb"))
    }
}
