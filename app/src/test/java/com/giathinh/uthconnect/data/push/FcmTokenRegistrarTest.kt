package com.giathinh.uthconnect.data.push

import android.app.Application
import com.giathinh.uthconnect.data.repository.SecureSessionStore
import com.giathinh.uthconnect.data.repository.SupabaseRestClient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], manifest = Config.NONE, application = Application::class)
class FcmTokenRegistrarTest {

    @Test
    fun `retryRegistrationFromWorker completes without crashing when Firebase is uninitialized`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val registrar = FcmTokenRegistrar(
            context = context,
            client = SupabaseRestClient(),
            secureSessionStore = SecureSessionStore(context),
            isFirebaseAvailable = { false },
        )

        val result = registrar.retryRegistrationFromWorker("user-1")

        assertEquals(FcmRegistrationRetryResult.COMPLETE, result)
    }
}
