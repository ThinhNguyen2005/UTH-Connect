package com.giathinh.uthconnect.core.util

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.security.GeneralSecurityException

class AppErrorReporterTest {
    @Test
    fun `runReporting rethrows CancellationException without calling onFailure`() {
        var failureCalled = false
        assertThrows(CancellationException::class.java) {
            AppErrorReporter.runReporting(
                tag = "TestTag",
                operation = "cancelledOp",
                onFailure = {
                    failureCalled = true
                    "fallback"
                },
            ) {
                throw CancellationException("cancelled")
            }
        }
        assertFalse(failureCalled)
    }

    @Test
    fun `runReporting catches expected runtime and io failures and invokes onFailure`() {
        val exceptions = listOf(
            IOException("network down"),
            SerializationException("bad json"),
            IllegalStateException("bad state"),
            IllegalArgumentException("bad arg"),
            GeneralSecurityException("keystore failure"),
        )
        exceptions.forEach { failure ->
            val result = AppErrorReporter.runReporting(
                tag = "TestTag",
                operation = "op",
                onFailure = { throwable -> "handled:${throwable::class.simpleName}" },
            ) {
                throw failure
            }
            assertEquals("handled:${failure::class.simpleName}", result)
        }
    }

    @Test
    fun `launchReporting catches IllegalStateException and invokes onFailure`() = runTest {
        var captured: Throwable? = null
        val job = launchReporting(
            tag = "TestTag",
            operation = "asyncOp",
            onFailure = { captured = it },
        ) {
            throw IllegalStateException("boom")
        }
        job.join()
        assertEquals("boom", captured?.message)
    }

    @Test
    fun `launchReporting does not invoke onFailure on CancellationException`() = runTest {
        var failureCalled = false
        val job = launchReporting(
            tag = "TestTag",
            operation = "cancelledAsyncOp",
            onFailure = { failureCalled = true },
        ) {
            throw CancellationException("cancelled")
        }
        job.join()
        assertFalse(failureCalled)
    }
}
