package com.example.cvbackend.utils

import android.graphics.Bitmap
import com.example.cvbackend.core.InvalidImageInputException
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertSame
import org.junit.Test

class ImageValidatorTest {

    @Test(expected = InvalidImageInputException::class)
    fun `null bitmap throws InvalidImageInputException`() {
        ImageValidator.validateBitmap(null)
    }

    @Test(expected = InvalidImageInputException::class)
    fun `recycled bitmap throws InvalidImageInputException`() {
        val bitmap = mockk<Bitmap> {
            every { isRecycled } returns true
        }
        ImageValidator.validateBitmap(bitmap)
    }

    @Test(expected = InvalidImageInputException::class)
    fun `zero width bitmap throws InvalidImageInputException`() {
        val bitmap = mockk<Bitmap> {
            every { isRecycled } returns false
            every { width } returns 0
            every { height } returns 100
        }
        ImageValidator.validateBitmap(bitmap)
    }

    @Test(expected = InvalidImageInputException::class)
    fun `oversized bitmap throws InvalidImageInputException`() {
        val bitmap = mockk<Bitmap> {
            every { isRecycled } returns false
            every { width } returns 9000
            every { height } returns 100
        }
        ImageValidator.validateBitmap(bitmap, maxDimension = 8192)
    }

    @Test
    fun `valid bitmap passes validation`() {
        val bitmap = mockk<Bitmap> {
            every { isRecycled } returns false
            every { width } returns 1280
            every { height } returns 720
        }
        val validated = ImageValidator.validateBitmap(bitmap)
        assertSame(bitmap, validated)
    }

    @Test(expected = InvalidImageInputException::class)
    fun `empty encoded bytes throws InvalidImageInputException`() {
        ImageValidator.validateEncodedBytes(byteArrayOf())
    }
}
