package com.pupilla.pupillaodev.measure

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/** Memory layout of a flattened 4x4 matrix. */
enum class MatrixLayout { COLUMN_MAJOR, ROW_MAJOR }

/**
 * Head orientation in degrees. Convention (see FacePoseEstimator): R = Ry(yaw) * Rx(pitch) * Rz(roll),
 * rotations about +Y, +X, +Z of the matrix's source frame. Signs are UNVERIFIED on a real phone.
 */
data class HeadPose(val yawDeg: Double, val pitchDeg: Double, val rollDeg: Double) {
    init {
        require(yawDeg.isFinite() && pitchDeg.isFinite() && rollDeg.isFinite()) { "Pose angles must be finite." }
    }
}

enum class PoseFailure { WRONG_SIZE, NON_FINITE, LAYOUT_UNDETERMINED, NOT_A_ROTATION, GIMBAL_LOCK }

sealed interface PoseResult {
    data class Success(val pose: HeadPose, val layout: MatrixLayout) : PoseResult
    data class Failure(val reason: PoseFailure, val detail: String) : PoseResult
}

object FacePoseEstimator {
    // Numerical tolerances only (NOT measurement thresholds). TEMPORARY, not verified on device.
    private const val HOMOGENEOUS_TOLERANCE = 1e-5
    private const val ROTATION_TOLERANCE = 1e-3
    private const val GIMBAL_COS_PITCH_MIN = 1e-6

    /**
     * [values] is the flattened 4x4 matrix from MediaPipe. If [layout] is null it is inferred from the
     * bottom homogeneous row (0,0,0,1) that a rigid transform with non-zero translation must have;
     * if inference is ambiguous the result is a Failure (never a guess).
     *
     * Assumed frame (UNVERIFIED offline): matrix maps canonical face -> camera, x right, y up, z toward
     * camera. Euler order: R = Ry(yaw) * Rx(pitch) * Rz(roll):
     *   pitch = atan2(-R12, hypot(R02, R22)), yaw = atan2(R02, R22), roll = atan2(R10, R11).
     * Gimbal lock at |pitch| -> 90 deg (cos(pitch) ~ 0): yaw/roll are coupled, so Failure is returned.
     * Per-column scale is removed; the remaining 3x3 must be orthonormal with det = +1.
     */
    fun fromMatrix(values: List<Float>, layout: MatrixLayout? = null): PoseResult {
        if (values.size != 16) return fail(PoseFailure.WRONG_SIZE, "Matris 16 eleman olmalı, ${values.size} geldi.")
        if (values.any { !it.isFinite() }) return fail(PoseFailure.NON_FINITE, "Matriste sonlu olmayan değer var.")
        val m = DoubleArray(16) { values[it].toDouble() }
        val resolved = layout ?: inferLayout(m)
            ?: return fail(PoseFailure.LAYOUT_UNDETERMINED, "Matris düzeni (satır/sütun öncelikli) belirlenemedi.")

        fun at(row: Int, col: Int): Double =
            if (resolved == MatrixLayout.COLUMN_MAJOR) m[col * 4 + row] else m[row * 4 + col]

        // c[j] = column j of the upper-left 3x3 block, scale removed.
        val c = Array(3) { j -> doubleArrayOf(at(0, j), at(1, j), at(2, j)) }
        for (j in 0..2) {
            val n = sqrt(dot(c[j], c[j]))
            if (n < 1e-9) return fail(PoseFailure.NOT_A_ROTATION, "Dönüşüm matrisi sütunu sıfır uzunlukta.")
            for (i in 0..2) c[j][i] /= n
        }
        val det = dot(c[0], cross(c[1], c[2]))
        if (abs(dot(c[0], c[1])) > ROTATION_TOLERANCE || abs(dot(c[0], c[2])) > ROTATION_TOLERANCE ||
            abs(dot(c[1], c[2])) > ROTATION_TOLERANCE || abs(det - 1.0) > ROTATION_TOLERANCE
        ) {
            return fail(PoseFailure.NOT_A_ROTATION, "Matrisin 3x3 bloğu dönme matrisi değil (det=$det).")
        }

        // R(row, col) = c[col][row]
        val r02 = c[2][0]; val r12 = c[2][1]; val r22 = c[2][2]
        val r10 = c[0][1]; val r11 = c[1][1]
        val cosPitch = hypot(r02, r22)
        if (cosPitch < GIMBAL_COS_PITCH_MIN) {
            return fail(PoseFailure.GIMBAL_LOCK, "Pitch ±90° civarı: yaw/roll ayrıştırılamaz.")
        }
        return PoseResult.Success(
            HeadPose(
                yawDeg = Math.toDegrees(atan2(r02, r22)),
                pitchDeg = Math.toDegrees(atan2(-r12, cosPitch)),
                rollDeg = Math.toDegrees(atan2(r10, r11)),
            ),
            resolved,
        )
    }

    private fun inferLayout(m: DoubleArray): MatrixLayout? {
        if (abs(m[15] - 1.0) > HOMOGENEOUS_TOLERANCE) return null
        val columnMajor = abs(m[3]) <= HOMOGENEOUS_TOLERANCE && abs(m[7]) <= HOMOGENEOUS_TOLERANCE &&
            abs(m[11]) <= HOMOGENEOUS_TOLERANCE
        val rowMajor = abs(m[12]) <= HOMOGENEOUS_TOLERANCE && abs(m[13]) <= HOMOGENEOUS_TOLERANCE &&
            abs(m[14]) <= HOMOGENEOUS_TOLERANCE
        return when {
            columnMajor && !rowMajor -> MatrixLayout.COLUMN_MAJOR
            rowMajor && !columnMajor -> MatrixLayout.ROW_MAJOR
            else -> null
        }
    }

    private fun fail(reason: PoseFailure, detail: String) = PoseResult.Failure(reason, detail)
    private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    private fun cross(a: DoubleArray, b: DoubleArray) = doubleArrayOf(
        a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0],
    )
}
