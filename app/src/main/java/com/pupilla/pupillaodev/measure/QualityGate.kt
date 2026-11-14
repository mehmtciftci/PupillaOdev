package com.pupilla.pupillaodev.measure

import kotlin.math.abs

/** Reasons are persisted/counted later for Ödev 4.2 rejection statistics. */
enum class QualityRejectReason {
    NO_FACE, MULTIPLE_FACES, POSE_UNAVAILABLE, YAW_TOO_LARGE, PITCH_TOO_LARGE, ROLL_TOO_LARGE,
    IRIS_UNRELIABLE, EYE_CLOSED, TOO_DARK, BLURRY,
}

/** Checks that cannot decide when their threshold is unset or their measurement is missing. */
enum class QualityCheck { POSE_YAW, POSE_PITCH, POSE_ROLL, EYE_OPENNESS, BRIGHTNESS, SHARPNESS }

enum class QualityVerdict { ACCEPTED, REJECTED, UNDETERMINED }

/** null = threshold not decided yet. Limits are inclusive: a value equal to the limit passes. */
data class QualityThresholds(
    val maxAbsYawDeg: Double? = null,
    val maxAbsPitchDeg: Double? = null,
    val maxAbsRollDeg: Double? = null,
    val minEyeApertureRatio: Double? = null,
    val minMeanLuma: Double? = null,
    val minLaplacianVariance: Double? = null,
) {
    init {
        listOf(maxAbsYawDeg, maxAbsPitchDeg, maxAbsRollDeg, minEyeApertureRatio, minMeanLuma, minLaplacianVariance)
            .forEach { require(it == null || (it.isFinite() && it >= 0.0)) { "Threshold must be finite and >= 0." } }
    }
}

data class QualityMeasurements(
    val faceCount: Int,
    val pose: PoseResult?,
    val irisBothInsideImage: Boolean?,
    val minEyeApertureRatio: Double?,
    val meanLuma: Double?,
    val laplacianVariance: Double?,
) {
    companion object {
        fun noFace() = QualityMeasurements(0, null, null, null, null, null)
    }
}

data class QualityReport(
    val verdict: QualityVerdict,
    val rejections: List<QualityRejectReason>,
    val incompleteChecks: List<QualityCheck>,
)

object QualityGate {
    /** ACCEPTED only if every check ran and passed; unset thresholds yield UNDETERMINED, never a pass. */
    fun evaluate(m: QualityMeasurements, t: QualityThresholds): QualityReport {
        if (m.faceCount <= 0) return QualityReport(QualityVerdict.REJECTED, listOf(QualityRejectReason.NO_FACE), emptyList())
        if (m.faceCount > 1) return QualityReport(QualityVerdict.REJECTED, listOf(QualityRejectReason.MULTIPLE_FACES), emptyList())

        val rej = mutableListOf<QualityRejectReason>()
        val inc = mutableListOf<QualityCheck>()

        when (val p = m.pose) {
            is PoseResult.Success -> {
                checkMax(abs(p.pose.yawDeg), t.maxAbsYawDeg, QualityRejectReason.YAW_TOO_LARGE, QualityCheck.POSE_YAW, rej, inc)
                checkMax(abs(p.pose.pitchDeg), t.maxAbsPitchDeg, QualityRejectReason.PITCH_TOO_LARGE, QualityCheck.POSE_PITCH, rej, inc)
                checkMax(abs(p.pose.rollDeg), t.maxAbsRollDeg, QualityRejectReason.ROLL_TOO_LARGE, QualityCheck.POSE_ROLL, rej, inc)
            }
            else -> rej += QualityRejectReason.POSE_UNAVAILABLE
        }
        if (m.irisBothInsideImage != true) rej += QualityRejectReason.IRIS_UNRELIABLE
        checkMin(m.minEyeApertureRatio, t.minEyeApertureRatio, QualityRejectReason.EYE_CLOSED, QualityCheck.EYE_OPENNESS, rej, inc)
        checkMin(m.meanLuma, t.minMeanLuma, QualityRejectReason.TOO_DARK, QualityCheck.BRIGHTNESS, rej, inc)
        checkMin(m.laplacianVariance, t.minLaplacianVariance, QualityRejectReason.BLURRY, QualityCheck.SHARPNESS, rej, inc)

        val verdict = when {
            rej.isNotEmpty() -> QualityVerdict.REJECTED
            inc.isNotEmpty() -> QualityVerdict.UNDETERMINED
            else -> QualityVerdict.ACCEPTED
        }
        return QualityReport(verdict, rej, inc)
    }

    private fun checkMax(
        value: Double, limit: Double?, reason: QualityRejectReason, check: QualityCheck,
        rej: MutableList<QualityRejectReason>, inc: MutableList<QualityCheck>,
    ) {
        if (limit == null || !value.isFinite()) inc += check else if (value > limit) rej += reason
    }

    private fun checkMin(
        value: Double?, limit: Double?, reason: QualityRejectReason, check: QualityCheck,
        rej: MutableList<QualityRejectReason>, inc: MutableList<QualityCheck>,
    ) {
        if (limit == null || value == null || !value.isFinite()) inc += check else if (value < limit) rej += reason
    }
}
