package com.example.cvbackend.opencv

import com.example.cvbackend.core.CvErrorCode
import com.example.cvbackend.core.DispatcherProvider
import com.example.cvbackend.core.NoOpCvLogger
import com.example.cvbackend.core.OpenCvInitializationException
import com.example.cvbackend.models.CvResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OpenCvManagerTest {

    private fun testDispatchers(dispatcher: CoroutineDispatcher) = object : DispatcherProvider {
        override val main = dispatcher
        override val default = dispatcher
        override val io = dispatcher
    }

    @Test
    fun `initialize succeeds and caches version`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var loadCalls = 0
        val loader = object : OpenCvLoaderAdapter {
            override fun initLocal(): Boolean {
                loadCalls++
                return true
            }

            override fun getVersion(): String = "4.10.0"
        }
        val manager = OpenCvManager(loader, testDispatchers(dispatcher), NoOpCvLogger)

        val first = manager.initialize()
        val second = manager.initialize()

        assertTrue(first is CvResult.Success)
        assertEquals("4.10.0", first.getOrNull())
        assertTrue(second is CvResult.Success)
        assertEquals(1, loadCalls)
        assertTrue(manager.isInitialized)
        assertTrue(manager.state.value is OpenCvState.Initialized)
    }

    @Test
    fun `initialize returns error when initLocal returns false`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val loader = object : OpenCvLoaderAdapter {
            override fun initLocal(): Boolean = false
            override fun getVersion(): String = ""
        }
        val manager = OpenCvManager(loader, testDispatchers(dispatcher), NoOpCvLogger)

        val result = manager.initialize()

        assertTrue(result is CvResult.Error)
        assertEquals(CvErrorCode.OPENCV_INIT_FAILED, (result as CvResult.Error).errorCode)
        assertFalse(manager.isInitialized)
        assertTrue(manager.state.value is OpenCvState.Failed)
    }

    @Test(expected = OpenCvInitializationException::class)
    fun `ensureInitialized throws when uninitialized`() {
        val loader = object : OpenCvLoaderAdapter {
            override fun initLocal(): Boolean = true
            override fun getVersion(): String = "4.10.0"
        }
        val manager = OpenCvManager(loader = loader, logger = NoOpCvLogger)
        manager.ensureInitialized()
    }

    @Test
    fun `release resets state to Uninitialized`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val loader = object : OpenCvLoaderAdapter {
            override fun initLocal(): Boolean = true
            override fun getVersion(): String = "4.10.0"
        }
        val manager = OpenCvManager(loader, testDispatchers(dispatcher), NoOpCvLogger)
        manager.initialize()
        assertTrue(manager.isInitialized)

        manager.release()
        assertFalse(manager.isInitialized)
        assertEquals(OpenCvState.Uninitialized, manager.state.value)
    }
}
