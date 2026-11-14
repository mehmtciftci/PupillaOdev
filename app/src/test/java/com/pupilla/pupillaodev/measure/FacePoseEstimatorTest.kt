package com.pupilla.pupillaodev.measure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

private typealias M3 = Array<DoubleArray>

private fun rotX(deg: Double): M3 {
    val a = Math.toRadians(deg); val c = cos(a); val s = sin(a)
    return arrayOf(doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, c, -s), doubleArrayOf(0.0, s, c))
}
private fun rotY(deg: Double): M3 {
    val a = Math.toRadians(deg); val c = cos(a); val s = sin(a)
    return arrayOf(doubleArrayOf(c, 0.0, s), doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(-s, 0.0, c))
}
private fun rotZ(deg: Double): M3 {
    val a = Math.toRadians(deg); val c = cos(a); val s = sin(a)
    return arrayOf(doubleArrayOf(c, -s, 0.0), doubleArrayOf(s, c, 0.0), doubleArrayOf(0.0, 0.0, 1.0))
}
private fun mul(a: M3, b: M3): M3 =
    Array(3) { i -> DoubleArray(3) { j -> (0..2).sumOf { k -> a[i][k] * b[k][j] } } }
private fun scaled(a: M3, k: Double): M3 = Array(3) { i -> DoubleArray(3) { j -> a[i][j] * k } }

private val TRANSLATION = doubleArrayOf(1.5, -2.0, 30.0)

private fun flatten(r: M3, t: DoubleArray, layout: MatrixLayout): List<Float> {
    fun e(row: Int, col: Int): Double = when {
        row < 3 && col < 3 -> r[row][col]
        row < 3 && col == 3 -> t[row]
        row == 3 && col == 3 -> 1.0
        else -> 0.0
    }
    return List(16) { i ->
        val row = if (layout == MatrixLayout.ROW_MAJOR) i / 4 else i % 4
        val col = if (layout == MatrixLayout.ROW_MAJOR) i % 4 else i / 4
        e(row, col).toFloat()
    }
}

class FacePoseEstimatorTest {
    private val eps = 1e-3 // matrix goes through Float32

    private fun pose(r: M3, layout: MatrixLayout): HeadPose {
        val res = FacePoseEstimator.fromMatrix(flatten(r, TRANSLATION, layout), layout)
        return (res as PoseResult.Success).pose
    }

    @Test
    fun identityGivesZeroAngles() {
        val p = pose(rotY(0.0), MatrixLayout.ROW_MAJOR)
        assertEquals(0.0, p.yawDeg, eps); assertEquals(0.0, p.pitchDeg, eps); assertEquals(0.0, p.rollDeg, eps)
    }

    @Test
    fun pureYawPitchRollAreRecoveredInBothLayouts() {
        for (layout in MatrixLayout.entries) {
            val y = pose(rotY(30.0), layout)
            assertEquals(30.0, y.yawDeg, eps); assertEquals(0.0, y.pitchDeg, eps); assertEquals(0.0, y.rollDeg, eps)
            val p = pose(rotX(20.0), layout)
            assertEquals(0.0, p.yawDeg, eps); assertEquals(20.0, p.pitchDeg, eps); assertEquals(0.0, p.rollDeg, eps)
            val r = pose(rotZ(-10.0), layout)
            assertEquals(0.0, r.yawDeg, eps); assertEquals(0.0, r.pitchDeg, eps); assertEquals(-10.0, r.rollDeg, eps)
        }
    }

    @Test
    fun hardCodedYaw30MatrixGivesYaw30() {
        // Ry(30 deg): [[cos,0,sin],[0,1,0],[-sin,0,cos]], translation (1.5,-2,30), row-major.
        val m = listOf(
            0.8660254f, 0f, 0.5f, 1.5f,
            0f, 1f, 0f, -2f,
            -0.5f, 0f, 0.8660254f, 30f,
            0f, 0f, 0f, 1f,
        )
        val p = (FacePoseEstimator.fromMatrix(m, MatrixLayout.ROW_MAJOR) as PoseResult.Success).pose
        assertEquals(30.0, p.yawDeg, eps); assertEquals(0.0, p.pitchDeg, eps); assertEquals(0.0, p.rollDeg, eps)
    }

    @Test
    fun combinedRotationIsRecovered() {
        val r = mul(mul(rotY(25.0), rotX(-15.0)), rotZ(10.0))
        for (layout in MatrixLayout.entries) {
            val p = pose(r, layout)
            assertEquals(25.0, p.yawDeg, eps); assertEquals(-15.0, p.pitchDeg, eps); assertEquals(10.0, p.rollDeg, eps)
        }
    }

    @Test
    fun layoutIsInferredFromBottomRowAndGivesSameAngles() {
        val r = mul(mul(rotY(25.0), rotX(-15.0)), rotZ(10.0))
        val col = FacePoseEstimator.fromMatrix(flatten(r, TRANSLATION, MatrixLayout.COLUMN_MAJOR)) as PoseResult.Success
        val row = FacePoseEstimator.fromMatrix(flatten(r, TRANSLATION, MatrixLayout.ROW_MAJOR)) as PoseResult.Success
        assertEquals(MatrixLayout.COLUMN_MAJOR, col.layout)
        assertEquals(MatrixLayout.ROW_MAJOR, row.layout)
        assertEquals(col.pose.yawDeg, row.pose.yawDeg, eps)
        assertEquals(col.pose.pitchDeg, row.pose.pitchDeg, eps)
        assertEquals(col.pose.rollDeg, row.pose.rollDeg, eps)
    }

    @Test
    fun zeroTranslationMakesLayoutAmbiguousAndFails() {
        val m = flatten(rotY(10.0), doubleArrayOf(0.0, 0.0, 0.0), MatrixLayout.ROW_MAJOR)
        val res = FacePoseEstimator.fromMatrix(m) as PoseResult.Failure
        assertEquals(PoseFailure.LAYOUT_UNDETERMINED, res.reason)
    }

    @Test
    fun uniformScaleDoesNotChangeAngles() {
        val p = pose(scaled(mul(rotY(25.0), rotX(-15.0)), 63.0), MatrixLayout.COLUMN_MAJOR)
        assertEquals(25.0, p.yawDeg, eps); assertEquals(-15.0, p.pitchDeg, eps)
    }

    @Test
    fun reflectionAndShearAreRejected() {
        val reflection = arrayOf(doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(0.0, 0.0, -1.0))
        val shear = arrayOf(doubleArrayOf(1.0, 0.5, 0.0), doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(0.0, 0.0, 1.0))
        for (bad in listOf(reflection, shear)) {
            val res = FacePoseEstimator.fromMatrix(flatten(bad, TRANSLATION, MatrixLayout.ROW_MAJOR), MatrixLayout.ROW_MAJOR)
            assertEquals(PoseFailure.NOT_A_ROTATION, (res as PoseResult.Failure).reason)
        }
    }

    @Test
    fun pitch90IsGimbalLock() {
        val res = FacePoseEstimator.fromMatrix(flatten(rotX(90.0), TRANSLATION, MatrixLayout.ROW_MAJOR), MatrixLayout.ROW_MAJOR)
        assertEquals(PoseFailure.GIMBAL_LOCK, (res as PoseResult.Failure).reason)
    }

    @Test
    fun wrongSizeAndNonFiniteAreFailuresNotValues() {
        val short = FacePoseEstimator.fromMatrix(List(15) { 0f }, MatrixLayout.ROW_MAJOR)
        assertEquals(PoseFailure.WRONG_SIZE, (short as PoseResult.Failure).reason)
        val nan = flatten(rotY(0.0), TRANSLATION, MatrixLayout.ROW_MAJOR).toMutableList().also { it[3] = Float.NaN }
        val res = FacePoseEstimator.fromMatrix(nan, MatrixLayout.ROW_MAJOR)
        assertTrue(res is PoseResult.Failure && res.reason == PoseFailure.NON_FINITE)
    }
}
