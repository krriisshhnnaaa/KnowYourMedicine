package com.example.cvbackend.detection

import com.example.cvbackend.core.NoOpCvLogger
import com.example.cvbackend.models.BoundingBox
import com.example.cvbackend.models.ContourInfo
import com.example.cvbackend.models.ShapeType
import org.junit.Assert.assertEquals
import org.junit.Test

class ShapeDetectorTest {

    private val detector = ShapeDetector(logger = NoOpCvLogger)

    private fun contour(
        vertices: Int,
        circularity: Double = 0.7,
        aspectRatio: Double = 1.0
    ) = ContourInfo(
        area = 1000.0,
        perimeter = 120.0,
        boundingBox = BoundingBox(0, 0, 100, 100),
        verticesCount = vertices,
        circularity = circularity,
        aspectRatio = aspectRatio
    )

    @Test
    fun `classifies triangle`() {
        assertEquals(ShapeType.TRIANGLE, detector.classifyContour(contour(vertices = 3)).shapeType)
    }

    @Test
    fun `classifies square when aspect ratio near 1`() {
        assertEquals(ShapeType.SQUARE, detector.classifyContour(contour(vertices = 4, aspectRatio = 1.05)).shapeType)
    }

    @Test
    fun `classifies rectangle when aspect ratio elongated`() {
        assertEquals(ShapeType.RECTANGLE, detector.classifyContour(contour(vertices = 4, aspectRatio = 2.0)).shapeType)
    }

    @Test
    fun `classifies pentagon and hexagon`() {
        assertEquals(ShapeType.PENTAGON, detector.classifyContour(contour(vertices = 5)).shapeType)
        assertEquals(ShapeType.HEXAGON, detector.classifyContour(contour(vertices = 6)).shapeType)
    }

    @Test
    fun `classifies circle when high circularity and many vertices`() {
        assertEquals(ShapeType.CIRCLE, detector.classifyContour(contour(vertices = 12, circularity = 0.89)).shapeType)
    }

    @Test
    fun `classifies general polygon when low circularity and many vertices`() {
        assertEquals(ShapeType.POLYGON, detector.classifyContour(contour(vertices = 10, circularity = 0.50)).shapeType)
    }
}
