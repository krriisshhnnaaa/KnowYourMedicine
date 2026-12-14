package com.example.cvbackend.processing

import android.graphics.Bitmap
import com.example.cvbackend.core.CvErrorCode
import com.example.cvbackend.core.DispatcherProvider
import com.example.cvbackend.core.NoOpCvLogger
import com.example.cvbackend.models.CvResult
import com.example.cvbackend.models.PipelineRequest
import com.example.cvbackend.models.PreprocessingConfig
import com.example.cvbackend.opencv.OpenCvLoaderAdapter
import com.example.cvbackend.opencv.OpenCvManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ImageProcessingServiceTest {

    private fun testDispatchers(dispatcher: CoroutineDispatcher) = object : DispatcherProvider {
        override val main = dispatcher
        override val default = dispatcher
        override val io = dispatcher
    }

    @Test
    fun `processPipeline fails with OPENCV_NOT_INITIALIZED when manager not initialized`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val uninitializedManager = OpenCvManager(
            loader = object : OpenCvLoaderAdapter {
                override fun initLocal(): Boolean = true
                override fun getVersion(): String = "4.10.0"
            },
            dispatchers = testDispatchers(dispatcher),
            logger = NoOpCvLogger
        )
        val service = ImageProcessingService(
            openCvManager = uninitializedManager,
            dispatchers = testDispatchers(dispatcher),
            logger = NoOpCvLogger
        )
        val bitmap = mockk<Bitmap> {
            every { isRecycled } returns false
            every { width } returns 640
            every { height } returns 480
        }

        val result = service.processPipeline(PipelineRequest(inputBitmap = bitmap))

        assertTrue(result is CvResult.Error)
        assertEquals(CvErrorCode.OPENCV_NOT_INITIALIZED, (result as CvResult.Error).errorCode)
    }

    @Test
    fun `preprocess fails with INVALID_IMAGE_INPUT for recycled bitmap`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val manager = OpenCvManager(
            loader = object : OpenCvLoaderAdapter {
                override fun initLocal(): Boolean = true
                override fun getVersion(): String = "4.10.0"
            },
            dispatchers = testDispatchers(dispatcher),
            logger = NoOpCvLogger
        )
        manager.initialize()

        val service = ImageProcessingService(
            openCvManager = manager,
            dispatchers = testDispatchers(dispatcher),
            logger = NoOpCvLogger
        )
        val recycledBitmap = mockk<Bitmap> {
            every { isRecycled } returns true
        }

        val result = service.preprocess(recycledBitmap, PreprocessingConfig())

        assertTrue(result is CvResult.Error)
        assertEquals(CvErrorCode.INVALID_IMAGE_INPUT, (result as CvResult.Error).errorCode)
    }
}
