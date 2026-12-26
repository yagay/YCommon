package com.yagay.common.androidx

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.yagay.common.sdk.config.YConfigStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class YAndroidXTest {
    @Test fun revisionsAndNamespaces() = runBlocking {
        val dir = Files.createTempDirectory("yc-datastore").toFile()
        val owner = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = PreferenceDataStoreFactory.create(scope = owner) { File(dir, "settings.preferences_pb") }
            val config = YDataStoreConfig(store, "first", mapOf("enabled" to false))
            val other = YDataStoreConfig(store, "second", mapOf("enabled" to false))
            assertEquals(0L, config.read().revision())
            assertEquals(YConfigStore.Result.COMMITTED, config.patch(0, mapOf("enabled" to true)))
            assertEquals(YConfigStore.Result.STALE, config.patch(0, mapOf("enabled" to false)))
            assertEquals(YConfigStore.Result.UNCHANGED, config.patch(1, mapOf("enabled" to true)))
            assertEquals(0L, other.read().revision())
            assertEquals(false, other.read().values().snapshot()["enabled"])
            assertEquals(YConfigStore.Result.COMMITTED, config.reset(1, listOf("enabled")))
        } finally { owner.coroutineContext[Job]?.cancelAndJoin(); dir.deleteRecursively() }
    }
    @Test fun testEventBusFlow() = runBlocking {
        val bus = com.yagay.common.sdk.events.YEventBus(16)
        val emitted = mutableListOf<com.yagay.common.sdk.events.YEventBus.Event>()
        val job = launch {
            bus.asFlow("test.topic").collect { emitted.add(it) }
        }
        delay(50)
        bus.publish("source", "test.topic", "CODE_1")
        delay(50)
        assertEquals(1, emitted.size)
        assertEquals("CODE_1", emitted[0].code())
        job.cancelAndJoin()
        bus.close()
    }
    @Test fun testConfigStoreFlow() = runBlocking {
        val dir = Files.createTempDirectory("yc-cfg").toFile()
        try {
            val store = YConfigStore(File(dir, "test.cfg"), mapOf("flag" to false))
            val flow = store.asFlow()
            val first = withTimeout(1000) { flow.first() }
            assertEquals(0L, first.revision())
            assertEquals(false, first.values().snapshot()["flag"])
        } finally { dir.deleteRecursively() }
    }
    @Test fun rejectsMissingRoomStep() {
        assertThrows(IllegalArgumentException::class.java) { YRoomMigrations.path(1,3,mapOf(1 to {})) }
        assertEquals(2, YRoomMigrations.path(1,3,mapOf(1 to {},2 to {})).size)
    }
}
