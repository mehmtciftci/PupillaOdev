package com.pupilla.pupillaodev

/**
 * Application-wide configuration values backed by the project specification.
 * Measurement thresholds belong here only after they have an agreed source.
 */
object Config {
    /** Minimum Android API level required by PROJECT_SPEC.md. */
    const val MIN_SUPPORTED_ANDROID_API = 26

    /**
     * TEMPORARY, display-only debug texture cap. It never changes the measurement bitmap.
     * The target device's GPU texture limit must be checked during phone verification.
     */
    const val DEBUG_OVERLAY_MAX_IMAGE_SIDE_PX = 2048
}
