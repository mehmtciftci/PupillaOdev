package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.ImageSpace
import com.pupilla.pupillaodev.vision.IrisCenters
import org.junit.Assert.assertEquals
import org.junit.Test

class BinocularPdTest {
    private val image = ImageSpace(800, 600)
    private val a = ImagePoint(100.0, 100.0, image)
    private val b = ImagePoint(220.0, 190.0, image)
    private val centers = IrisCenters(a, b)
    private val card = cardCalibration(image)

    @Test
    fun rawValidationUsesSameGeometryWhileNormalResultStillRequiresQuality() {
        val raw = BinocularPd.calculateForValidation(centers, card) as BinocularPdResult.Success
        assertEquals(60.0, raw.pdMm, 1e-10)
        assertEquals(raw, BinocularPd.measure(centers, card, QualityVerdict.ACCEPTED))
        assertEquals(failure(BinocularPdError.QUALITY_UNDETERMINED),
            BinocularPd.measure(centers, card, QualityVerdict.UNDETERMINED))
    }

    @Test
    fun rawValidationRetainsCardAndCoordinateGuards() {
        assertEquals(failure(BinocularPdError.CARD_CALIBRATION_REQUIRED),
            BinocularPd.calculateForValidation(centers, null))
        assertEquals(failure(BinocularPdError.DIFFERENT_IMAGES),
            BinocularPd.calculateForValidation(centers, cardCalibration(ImageSpace(800, 600))))
        assertEquals(failure(BinocularPdError.IRIS_OUTSIDE_IMAGE),
            BinocularPd.calculateForValidation(IrisCenters(a, b.copy(xPx = -1.0)), card))
        assertEquals(failure(BinocularPdError.INVALID_SCALE),
            BinocularPd.calculateForValidation(centers, card.copy(mmPerPx = Double.NaN)))
    }

    @Test
    fun usesBothPixelAxesAndTheCardScaleRegardlessOfIrisOrder() {
        // A 120 by 90 pixel offset gives 150 px. 85.60 mm over 214 px gives 0.40 mm/px.
        val result = BinocularPd.measure(centers, card, QualityVerdict.ACCEPTED) as BinocularPdResult.Success
        assertEquals(150.0, result.pdPx, 1e-10)
        assertEquals(60.0, result.pdMm, 1e-10)
        assertEquals(result, BinocularPd.measure(IrisCenters(b, a), card, QualityVerdict.ACCEPTED))
    }

    @Test
    fun requiresExplicitQualityAcceptanceEvenWithValidCardAndCenters() {
        assertEquals(failure(BinocularPdError.QUALITY_REJECTED), BinocularPd.measure(centers, card, QualityVerdict.REJECTED))
        for (verdict in listOf(QualityVerdict.UNDETERMINED, null)) {
            assertEquals(failure(BinocularPdError.QUALITY_UNDETERMINED), BinocularPd.measure(centers, card, verdict))
        }
    }

    @Test
    fun requiresCardCalibration() {
        assertEquals(failure(BinocularPdError.CARD_CALIBRATION_REQUIRED),
            BinocularPd.measure(centers, null, QualityVerdict.ACCEPTED))
    }

    @Test
    fun rejectsCalibrationForAnotherImageOfTheSameSize() {
        val other = cardCalibration(ImageSpace(image.width, image.height))
        assertRejected(BinocularPdError.DIFFERENT_IMAGES, calibration = other)
        assertRejected(BinocularPdError.DIFFERENT_IMAGES, calibration = card.copy(pointB = other.pointB))
    }

    @Test
    fun irisScaleCanProvideAnExplicitlyApproximateRawMeasurement() {
        val estimate = IrisCalibrationResult.Success(
            mmPerPx = 0.5,
            meanDiameterPx = 23.4,
            referenceDiameterMm = 11.7,
            imageSpace = image,
        )
        val result = BinocularPd.calculateForValidation(centers, estimate) as BinocularPdResult.Success
        assertEquals(75.0, result.pdMm, 1e-10)
        assertEquals(MeasurementScaleSource.IRIS_ESTIMATE, estimate.source)
    }

    @Test
    fun rejectsOutOfBoundsOrCoincidentCenters() {
        assertRejected(BinocularPdError.IRIS_OUTSIDE_IMAGE, IrisCenters(a, b.copy(xPx = -1.0)))
        assertRejected(BinocularPdError.COINCIDENT_CENTERS, IrisCenters(a, a))
    }

    @Test
    fun rejectsInvalidScaleAndNonFiniteMillimeterResult() {
        for (scale in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertRejected(BinocularPdError.INVALID_SCALE, calibration = card.copy(mmPerPx = scale))
        }
        assertRejected(BinocularPdError.INVALID_DISTANCE, calibration = card.copy(mmPerPx = Double.MAX_VALUE))
    }

    private fun assertRejected(
        error: BinocularPdError,
        iris: IrisCenters = centers,
        calibration: CalibrationResult.Success = card,
    ) {
        assertEquals(failure(error), BinocularPd.measure(iris, calibration, QualityVerdict.ACCEPTED))
    }

    private fun failure(error: BinocularPdError) = BinocularPdResult.Failure(error)

    private fun cardCalibration(image: ImageSpace) = CardCalibration.calibrate(
        ImagePoint(100.0, 350.0, image),
        ImagePoint(314.0, 350.0, image),
    ) as CalibrationResult.Success
}
