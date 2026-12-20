package com.uc.caffeine.cloud

import com.uc.caffeine.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Drive backup is offered in debug builds only until a release OAuth client is registered for the
 * Play signing key. Unit tests only run for debug, so this checks the debug side and that the gate
 * follows the build field; the release value (false) is checked in the generated playRelease BuildConfig.
 */
class CloudBackupAvailabilityTest {
    @Test fun `drive backup is available in debug builds and off in release builds`() {
        assertEquals(BuildConfig.DEBUG, BuildConfig.CLOUD_BACKUP_ENABLED)
        assertEquals(BuildConfig.CLOUD_BACKUP_ENABLED, cloudBackupAvailable)
    }
}
