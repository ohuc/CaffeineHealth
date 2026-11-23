package com.uc.caffeine.monetization

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CompletableDeferred

class PlayFeatureAccess(enforceLocks: Boolean = false) : FeatureAccess {
    /**
     * Whether locks apply right now: the Plus policy (compile-time, or the debug demo switch) and
     * the sale region together; see [PlusSaleRegion.locksEnforced]. Starts off until the region is known.
     */
    @Volatile internal var enforceLocks = enforceLocks
    private val state = MutableStateFlow(
        AccessSnapshot(Distribution.PLAY, AccessSource.NONE, VerificationStatus.UNVERIFIED),
    )
    override val snapshots = state.asStateFlow()
    internal var currentSnapshot: (() -> AccessSnapshot)? = null
    private var ready = CompletableDeferred(Unit)
    internal fun beginLoading() { ready = CompletableDeferred() }
    internal fun finishLoading() { ready.complete(Unit) }
    override suspend fun awaitReady() { ready.await() }

    internal fun update(snapshot: AccessSnapshot) { state.value = snapshot }

    /** Applies the policy and sale region to [snapshot] and publishes it, so `canUse` consumers re-evaluate. */
    internal fun publish(snapshot: AccessSnapshot, policyEnabled: Boolean, region: SaleRegion) {
        val locks = PlusSaleRegion.locksEnforced(policyEnabled, region)
        enforceLocks = locks
        update(snapshot.copy(locksEnforced = locks, plusOnSale = region == SaleRegion.OPEN))
    }
    override fun canUse(feature: ProFeature): Boolean = FeaturePolicy.canUse(currentSnapshot?.invoke() ?: state.value, feature, enforceLocks)
}
