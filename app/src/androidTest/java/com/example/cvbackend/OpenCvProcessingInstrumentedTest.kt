package com.example.cvbackend

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.cvbackend.models.ColorSpace
import com.example.cvbackend.models.CvResult
import com.example.cvbackend.models.EdgeDetectionConfig
import com.example.cvbackend.models.FilterOperation
import com.example.cvbackend.models.PipelineRequest
import com.example.cvbackend.models.PreprocessingConfig
import com.example.cvbackend.models.SegmentationConfig
import com.example.cvbackend.models.ShapeType
import com.example.cvbackend.models.ThresholdMethod
import com.example.cvbackend.opencv.OpenCvManager
import com.example.cvbackend.processing.ImageProcessingService
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented on-device tests verifying real OpenCV native library loading and
 * end-to-end image processing pipelines.
 */
@RunWith(AndroidJUnit4::class)
class OpenCvProcessingInstrumentedTest {

    private lateinit var openCvManager: OpenCvManager
    private lateinit var service: ImageProcessingService

    @Before
    fun setUp() = runTest {
        openCvManager = OpenCvManager.getInstance()
        val initResult = openCvManager.initialize()
        assertTrue("OpenCV initialization failed: $initResult", initResult.isSuccess)
        service = ImageProcessingService(openCvManager = openCvManager)
    }

    @Test
    fun fullPipelineDetectsSquareAndSegmentsForeground() = runTest {
        val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        val paint = Paint().apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawRect(50f, 50f, 150f, 150f, paint)

        val request = PipelineRequest(
            inputBitmap = bitmap,
            preprocessingConfig = PreprocessingConfig(
                targetWidth = 200,
                targetHeight = 200,
                targetColorSpace = ColorSpace.RGBA
            ),
            filters = listOf(FilterOperation.GaussianBlur(kernelSize = 3)),
            edgeDetectionConfig = EdgeDetectionConfig(minContourArea = 500.0),
            detectShapes = true,
            segmentationConfig = SegmentationConfig(method = ThresholdMethod.OTSU),
            returnProcessedBitmap = true,
            returnEdgeBitmap = true
        )

        val result = service.processPipeline(request)
        assertTrue("Pipeline failed: $result", result is CvResult.Success)
        val response = (result as CvResult.Success).data

        assertNotNull(response.processedBitmap)
        assertNotNull(response.edgeBitmap)
        assertTrue(response.shapes.any { it.shapeType == ShapeType.SQUARE })
        assertNotNull(response.segmentation)
        assertEquals(1, response.segmentation!!.regionCount)
        assertTrue(response.segmentation!!.foregroundRatio > 0.1)

        bitmap.recycle()
        response.processedBitmap?.recycle()
        response.edgeBitmap?.recycle()
        response.segmentation?.maskBitmap?.recycle()
    }
}
