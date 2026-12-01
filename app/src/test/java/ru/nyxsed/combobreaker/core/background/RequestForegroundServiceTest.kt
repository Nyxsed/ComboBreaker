package ru.nyxsed.combobreaker.core.background

import android.content.Intent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.shadows.ShadowPowerManager

@RunWith(RobolectricTestRunner::class)
class RequestForegroundServiceTest {

    private fun start(): ServiceController<RequestForegroundService> =
        Robolectric.buildService(RequestForegroundService::class.java, Intent()).create()

    @Test
    fun `stays in the foreground with a wake lock until the work ends`() {
        val controller = start()
        val service = controller.get()
        val answer = CompletableDeferred<Unit>()
        val scope = MainScope()
        scope.launch(Dispatchers.Unconfined, CoroutineStart.UNDISPATCHED) {
            service.work.keepAlive { answer.await() }
        }

        controller.startCommand(0, 1)
        shadowOf(service.mainLooper).idle()

        assertNotNull(shadowOf(service).lastForegroundNotification)
        assertTrue(ShadowPowerManager.getLatestWakeLock().isHeld)
        assertFalse(shadowOf(service).isStoppedBySelf)

        answer.complete(Unit)
        shadowOf(service.mainLooper).idle()

        assertTrue(shadowOf(service).isStoppedBySelf)
        assertFalse(ShadowPowerManager.getLatestWakeLock().isHeld)
        scope.cancel()
        controller.destroy()
    }

    @Test
    fun `work that ended before the service started still lets it enter the foreground first`() {
        val controller = start()
        val service = controller.get()

        controller.startCommand(0, 1)
        shadowOf(service.mainLooper).idle()

        assertEquals(1, shadowOf(service).lastForegroundNotificationId)
        assertTrue(shadowOf(service).isStoppedBySelf)
        controller.destroy()
    }
}
