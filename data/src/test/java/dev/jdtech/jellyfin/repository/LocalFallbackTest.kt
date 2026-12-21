package dev.jdtech.jellyfin.repository

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class LocalFallbackTest {
    @Test
    fun remoteItemIsPreferredWhenAvailable() = runBlocking {
        val result =
            getRemoteOrLocal(
                remote = { "remote" },
                local = { "local" },
            )

        assertEquals("remote", result)
    }

    @Test
    fun localItemIsUsedWhenRemoteThrows() = runBlocking {
        val result =
            getRemoteOrLocal(
                remote = { throw IllegalStateException("not found on server") },
                local = { "local" },
            )

        assertEquals("local", result)
    }

    @Test
    fun localItemIsUsedWhenRemoteReturnsNull() = runBlocking {
        val result =
            getRemoteOrLocal(
                remote = { null },
                local = { "local" },
            )

        assertEquals("local", result)
    }

    @Test
    fun originalRemoteErrorIsRethrownWhenNoLocalItemExists() = runBlocking {
        val remoteError = IllegalStateException("not found on server")

        val thrown = runCatching {
            getRemoteOrLocal(
                remote = { throw remoteError },
                local = { null },
            )
        }
            .exceptionOrNull()

        assertSame(remoteError, thrown)
    }

    @Test
    fun remoteListIsPreferredWhenNotEmpty() = runBlocking {
        val result =
            getRemoteOrLocalList(
                remote = { listOf("remote") },
                local = { listOf("local") },
            )

        assertEquals(listOf("remote"), result)
    }

    @Test
    fun localListIsUsedWhenRemoteThrows() = runBlocking {
        val result =
            getRemoteOrLocalList(
                remote = { throw IllegalStateException("not found on server") },
                local = { listOf("local") },
            )

        assertEquals(listOf("local"), result)
    }

    @Test
    fun localListIsUsedWhenRemoteIsEmpty() = runBlocking {
        val result =
            getRemoteOrLocalList(
                remote = { emptyList() },
                local = { listOf("local") },
            )

        assertEquals(listOf("local"), result)
    }

    @Test
    fun remoteEmptyListIsReturnedWhenNoLocalListExists() = runBlocking {
        val result =
            getRemoteOrLocalList<String>(
                remote = { emptyList() },
                local = { emptyList() },
            )

        assertEquals(emptyList<String>(), result)
    }

    @Test
    fun originalRemoteErrorIsRethrownWhenListHasNoLocalFallback() = runBlocking {
        val remoteError = IllegalStateException("not found on server")

        val thrown = runCatching {
            getRemoteOrLocalList<String>(
                remote = { throw remoteError },
                local = { emptyList() },
            )
        }
            .exceptionOrNull()

        assertSame(remoteError, thrown)
    }
}
