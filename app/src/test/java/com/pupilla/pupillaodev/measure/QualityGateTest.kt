package com.pupilla.pupillaodev.measure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityGateTest {
    private fun poseOf(yaw: Double = 2.0, pitch: Double = -3.0, roll: Double = 1.0) =
        PoseResult.Success(HeadPose(yaw, pitch, roll), MatrixLayout.COLUMN_MAJOR)

    private fun good(pose: PoseResult? = poseOf()) = QualityMeasurements(
        faceCount = 1, pose = pose, irisBothInsideImage = true,
        minEyeApertureRatio = 0.3, meanLuma = 120.0, laplacianVariance = 50.0,
    )

    /** TEST FIXTURE ONLY — not recommended values. */
    private val fixture = QualityThresholds(
        maxAbsYawDeg = 10.0, maxAbsPitchDeg = 10.0, maxAbsRollDeg = 10.0,
        minEyeApertureRatio = 0.2, minMeanLuma = 80.0, minLaplacianVariance = 20.0,
    )

    @Test
    fun unsetThresholdsGiveUndeterminedNeverAccepted() {
        val r = QualityGate.evaluate(good(), QualityThresholds())
        assertEquals(QualityVerdict.UNDETERMINED, r.verdict)
        assertTrue(r.rejections.isEmpty())
        assertEquals(QualityCheck.entries.toSet(), r.incompleteChecks.toSet())
    }

    @Test
    fun allChecksPassGivesAccepted() {
        val r = QualityGate.evaluate(good(), fixture)
        assertEquals(QualityVerdict.ACCEPTED, r.verdict)
        assertTrue(r.rejections.isEmpty() && r.incompleteChecks.isEmpty())
    }

    @Test
    fun poseUsesAbsoluteValueAndInclusiveLimit() {
        val negative = QualityGate.evaluate(good(poseOf(yaw = -15.0)), fixture)
        assertEquals(listOf(QualityRejectReason.YAW_TOO_LARGE), negative.rejections)
        val atLimit = QualityGate.evaluate(good(poseOf(yaw = 10.0, pitch = -10.0, roll = 10.0)), fixture)
        assertEquals(QualityVerdict.ACCEPTED, atLimit.verdict)
        val pr = QualityGate.evaluate(good(poseOf(pitch = 11.0, roll = -12.0)), fixture)
        assertEquals(listOf(QualityRejectReason.PITCH_TOO_LARGE, QualityRejectReason.ROLL_TOO_LARGE), pr.rejections)
    }

    @Test
    fun faceCountRejectsEarly() {
        val none = QualityGate.evaluate(QualityMeasurements.noFace(), fixture)
        assertEquals(listOf(QualityRejectReason.NO_FACE), none.rejections)
        val two = QualityGate.evaluate(good().copy(faceCount = 2), fixture)
        assertEquals(listOf(QualityRejectReason.MULTIPLE_FACES), two.rejections)
    }

    @Test
    fun missingOrFailedPoseIsRejected() {
        val failed = PoseResult.Failure(PoseFailure.NOT_A_ROTATION, "x")
        assertEquals(listOf(QualityRejectReason.POSE_UNAVAILABLE), QualityGate.evaluate(good(failed), fixture).rejections)
        assertEquals(listOf(QualityRejectReason.POSE_UNAVAILABLE), QualityGate.evaluate(good(null), fixture).rejections)
    }

    @Test
    fun irisMissingOrOutsideIsRejected() {
        for (v in listOf(false, null)) {
            val r = QualityGate.evaluate(good().copy(irisBothInsideImage = v), fixture)
            assertEquals(listOf(QualityRejectReason.IRIS_UNRELIABLE), r.rejections)
        }
    }

    @Test
    fun apertureBrightnessSharpnessRejectionsAccumulate() {
        val r = QualityGate.evaluate(
            good().copy(minEyeApertureRatio = 0.05, meanLuma = 10.0, laplacianVariance = 1.0), fixture,
        )
        assertEquals(
            listOf(QualityRejectReason.EYE_CLOSED, QualityRejectReason.TOO_DARK, QualityRejectReason.BLURRY),
            r.rejections,
        )
    }

    @Test
    fun nanOrMissingMetricIsIncompleteNotAPass() {
        val r = QualityGate.evaluate(good().copy(meanLuma = Double.NaN, laplacianVariance = null), fixture)
        assertEquals(QualityVerdict.UNDETERMINED, r.verdict)
        assertEquals(listOf(QualityCheck.BRIGHTNESS, QualityCheck.SHARPNESS), r.incompleteChecks)
    }

    @Test
    fun rejectionTakesPrecedenceOverIncomplete() {
        val r = QualityGate.evaluate(good(poseOf(yaw = 45.0)), QualityThresholds(maxAbsYawDeg = 10.0))
        assertEquals(QualityVerdict.REJECTED, r.verdict)
        assertTrue(QualityCheck.POSE_PITCH in r.incompleteChecks)
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeThresholdIsRejected() {
        QualityThresholds(maxAbsYawDeg = -1.0)
    }
}
