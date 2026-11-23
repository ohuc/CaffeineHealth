package com.uc.caffeine.monetization

import org.junit.Assert.*
import org.junit.Test

/** Plus locks apply only where Plus is on sale; everywhere else (or while unknown) Plus is free. */
class PlusLockGatingTest {
    private val free = AccessSnapshot(Distribution.PLAY, AccessSource.NONE, VerificationStatus.VERIFIED)
    private val subscribed = free.copy(source = AccessSource.SUBSCRIPTION, activeSubscription = true)
    private val lifetime = free.copy(source = AccessSource.LIFETIME)

    private fun published(snapshot: AccessSnapshot, policy: Boolean, region: SaleRegion) =
        PlayFeatureAccess().apply { publish(snapshot, policy, region) }

    @Test fun `open region with policy on locks every Plus feature for free users`() {
        val access = published(free, policy = true, region = SaleRegion.OPEN)
        ProFeature.entries.forEach { assertFalse(it.name, access.canUse(it)) }
        assertTrue(access.snapshots.value.locksEnforced)
        assertTrue(access.snapshots.value.plusOnSale)
    }

    @Test fun `closed region gives free users every Plus feature and hides promotion`() {
        val access = published(free, policy = true, region = SaleRegion.CLOSED)
        ProFeature.entries.forEach { assertTrue(it.name, access.canUse(it)) }
        assertFalse(access.snapshots.value.locksEnforced)
        assertFalse(access.snapshots.value.plusOnSale)
    }

    @Test fun `unknown country gives free users every Plus feature and hides promotion`() {
        val access = published(free, policy = true, region = SaleRegion.UNKNOWN)
        ProFeature.entries.forEach { assertTrue(it.name, access.canUse(it)) }
        assertFalse(access.snapshots.value.locksEnforced)
        assertFalse(access.snapshots.value.plusOnSale)
    }

    @Test fun `policy off never locks, even on sale`() {
        val access = published(free, policy = false, region = SaleRegion.OPEN)
        ProFeature.entries.forEach { assertTrue(it.name, access.canUse(it)) }
        assertFalse(access.snapshots.value.locksEnforced)
    }

    @Test fun `paid owners keep every feature in every region`() {
        SaleRegion.entries.forEach { region ->
            listOf(subscribed, lifetime).forEach { owner ->
                val access = published(owner, policy = true, region = region)
                ProFeature.entries.forEach { assertTrue("$region ${owner.source} ${it.name}", access.canUse(it)) }
            }
        }
    }

    @Test fun `locks turn on when an unknown country resolves to a sale country`() {
        val access = PlayFeatureAccess()
        assertTrue(access.canUse(ProFeature.Coach))
        access.publish(free, policyEnabled = true, region = SaleRegion.UNKNOWN)
        val unknown = access.snapshots.value
        assertTrue(access.canUse(ProFeature.Coach))
        access.publish(free, policyEnabled = true, region = SaleRegion.OPEN)
        // A new snapshot value, so collectors keyed on the snapshot re-evaluate canUse.
        assertNotEquals(unknown, access.snapshots.value)
        assertFalse(access.canUse(ProFeature.Coach))
    }

    @Test fun `lock rule truth table`() {
        assertTrue(PlusSaleRegion.locksEnforced(true, SaleRegion.OPEN))
        assertFalse(PlusSaleRegion.locksEnforced(true, SaleRegion.CLOSED))
        assertFalse(PlusSaleRegion.locksEnforced(true, SaleRegion.UNKNOWN))
        SaleRegion.entries.forEach { assertFalse(PlusSaleRegion.locksEnforced(false, it)) }
    }
}
