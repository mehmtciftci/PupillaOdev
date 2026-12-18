package com.pupilla.pupillaodev.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LandmarkMapperTest {
    @Test
    fun normalizedXUsesWidthAndYUsesHeight() {
        val space = ImageSpace(width = 4000, height = 3000)
        val point = LandmarkMapper.toImagePoint(NormalizedLandmark(0.25f, 0.5f), space)

        assertEquals(1000.0, point.xPx, 0.0)
        assertEquals(1500.0, point.yPx, 0.0)
        assertEquals(4000, point.imageSpace.width)
        assertEquals(3000, point.imageSpace.height)
        assertSame(space, point.imageSpace)
    }

    @Test
    fun irisCentersUseIndices468And473AndKeepTheirImageIdentity() {
        val space = ImageSpace(width = 1000, height = 800)
        val landmarks = List(478) { NormalizedLandmark(0f, 0f) }.toMutableList()
        landmarks[468] = NormalizedLandmark(0.25f, 0.5f)
        landmarks[473] = NormalizedLandmark(0.75f, 0.5f)

        val result = LandmarkMapper.irisCenters(landmarks, space) as IrisMappingResult.Success
        assertEquals(250.0, result.centers.landmark468.xPx, 0.0)
        assertEquals(400.0, result.centers.landmark468.yPx, 0.0)
        assertEquals(750.0, result.centers.landmark473.xPx, 0.0)
        assertSame(space, result.centers.landmark468.imageSpace)
    }

    @Test
    fun insufficientLandmarksReturnFailureInsteadOfAnInventedCenter() {
        val result = LandmarkMapper.irisCenters(
            List(468) { NormalizedLandmark(0f, 0f) },
            ImageSpace(1000, 800)
        )
        assertTrue(result is IrisMappingResult.Failure)
    }

    @Test
    fun exactIrisLandmarkCountBoundaryIsChecked() {
        val space = ImageSpace(1000, 800)
        val landmarks473 = List(473) { NormalizedLandmark(0f, 0f) }
        val landmarks474 = List(474) { NormalizedLandmark(0f, 0f) }

        assertTrue(LandmarkMapper.irisCenters(landmarks473, space) is IrisMappingResult.Failure)
        assertTrue(LandmarkMapper.irisCenters(landmarks474, space) is IrisMappingResult.Success)
    }

    @Test
    fun nonFiniteIrisLandmarkReturnsFailure() {
        val landmarks = List(478) { NormalizedLandmark(0f, 0f) }.toMutableList()
        landmarks[468] = NormalizedLandmark(Float.NaN, 0.5f)

        assertTrue(LandmarkMapper.irisCenters(landmarks, ImageSpace(1000, 800)) is IrisMappingResult.Failure)
    }

    @Test
    fun outOfImageLandmarksAreRetainedAndMarkedOutside() {
        val point = LandmarkMapper.toImagePoint(NormalizedLandmark(1.01f, 0.5f), ImageSpace(100, 100))
        assertEquals(101.0, point.xPx, 1e-5)
        assertFalse(point.isInsideImage)
    }

    @Test
    fun visuallyVerifiedDefaultMapsIndex468ToSubjectsRightEye() {
        val space = ImageSpace(10, 10)
        val landmark468 = ImagePoint(1.0, 1.0, space)
        val landmark473 = ImagePoint(2.0, 2.0, space)
        val centers = IrisCenters(landmark468, landmark473)

        assertEquals(SubjectEye.RIGHT, IrisEyeAssignment.eyeOfIndex468)
        assertSame(landmark468, IrisEyeAssignment.subjectRightIris(centers, imageIsMirrored = false))
        assertSame(landmark473, IrisEyeAssignment.subjectLeftIris(centers, imageIsMirrored = false))
        assertEquals(null, IrisEyeAssignment.subjectRightIris(centers, eyeOf468 = null, imageIsMirrored = false))
    }

    @Test
    fun explicitEyeAssignmentsCanOverrideTheVerifiedDefaultForTests() {
        val space = ImageSpace(10, 10)
        val landmark468 = ImagePoint(1.0, 1.0, space)
        val landmark473 = ImagePoint(2.0, 2.0, space)
        val centers = IrisCenters(landmark468, landmark473)

        assertSame(
            landmark468,
            IrisEyeAssignment.subjectRightIris(centers, SubjectEye.RIGHT, imageIsMirrored = false)
        )
        assertSame(
            landmark473,
            IrisEyeAssignment.subjectLeftIris(centers, SubjectEye.RIGHT, imageIsMirrored = false)
        )
        assertSame(
            landmark473,
            IrisEyeAssignment.subjectRightIris(centers, SubjectEye.LEFT, imageIsMirrored = false)
        )
        assertSame(
            landmark468,
            IrisEyeAssignment.subjectLeftIris(centers, SubjectEye.LEFT, imageIsMirrored = false)
        )
    }

    @Test
    fun mirroredImageReversesEyeAssignmentForBothVerifiedMappings() {
        val space = ImageSpace(10, 10)
        val landmark468 = ImagePoint(1.0, 1.0, space)
        val landmark473 = ImagePoint(2.0, 2.0, space)
        val centers = IrisCenters(landmark468, landmark473)

        assertSame(
            landmark473,
            IrisEyeAssignment.subjectRightIris(centers, SubjectEye.RIGHT, imageIsMirrored = true)
        )
        assertSame(
            landmark468,
            IrisEyeAssignment.subjectLeftIris(centers, SubjectEye.RIGHT, imageIsMirrored = true)
        )
        assertSame(
            landmark468,
            IrisEyeAssignment.subjectRightIris(centers, SubjectEye.LEFT, imageIsMirrored = true)
        )
        assertSame(
            landmark473,
            IrisEyeAssignment.subjectLeftIris(centers, SubjectEye.LEFT, imageIsMirrored = true)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroSizedImageSpace() {
        ImageSpace(0, 100)
    }

    @Test
    fun bothInsideImageRequiresBothIrisCentersToBeInside() {
        val space = ImageSpace(10, 10)
        assertTrue(IrisCenters(ImagePoint(1.0, 1.0, space), ImagePoint(9.0, 9.0, space)).bothInsideImage)
        assertFalse(IrisCenters(ImagePoint(1.0, 1.0, space), ImagePoint(11.0, 9.0, space)).bothInsideImage)
    }

    @Test(expected = IllegalArgumentException::class)
    fun irisCentersFromDifferentImagesCannotBeCombined() {
        IrisCenters(
            ImagePoint(1.0, 1.0, ImageSpace(10, 10)),
            ImagePoint(1.0, 1.0, ImageSpace(10, 10))
        )
    }
}
