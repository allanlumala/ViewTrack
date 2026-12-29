package com.example.ui

import com.example.data.local.SubscriptionStorage
import com.example.data.remote.SubscriptionApi
import com.example.data.remote.SubscriptionCheckResult
import com.example.model.StoredSubscriptionData
import com.example.model.SubscriptionGatePhase
import com.example.model.SubscriptionUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SubscriptionEvaluation(
    val clockUntrustworthy: Boolean,
    val remainingMs: Long,
    val expiredByTimer: Boolean,
    val due7Days: Boolean
)

class SubscriptionController(
    private val storage: SubscriptionStorage,
    private val scope: CoroutineScope,
    private val onStopStreams: () -> Unit,
    private val onForceSignOut: suspend (String) -> Unit
) {
    private val _state = MutableStateFlow(SubscriptionUiState())
    val state: StateFlow<SubscriptionUiState> = _state.asStateFlow()

    var cachedData: StoredSubscriptionData? = null
        private set
    var subscriptionBasicAuth: String? = null
    var activeAccountEmail: String = ""
    var isConnected: Boolean = false

    private var checkInFlightJob: Job? = null
    private var rateLimitRetryJob: Job? = null
    private var lastForegroundCheckMs: Long = 0L

    fun evaluateStoredSubscription(
        saved: StoredSubscriptionData,
        nowMs: Long = System.currentTimeMillis()
    ): SubscriptionEvaluation {
        val clockUntrustworthy = !saved.admin && nowMs < saved.lastCheckLocalMs
        val effectiveNowMs = nowMs + saved.clockOffsetMs
        val remainingMs = if (saved.admin) Long.MAX_VALUE else saved.exp - effectiveNowMs
        val isActive = saved.admin || (saved.status == "active" && remainingMs > 0L)
        val expiredByTimer = !saved.admin && (!isActive || remainingMs <= 0L)
        val due7Days = !saved.admin && (nowMs - saved.lastCheckLocalMs >= SUBSCRIPTION_CHECK_INTERVAL_MS)
        return SubscriptionEvaluation(
            clockUntrustworthy = clockUntrustworthy,
            remainingMs = remainingMs,
            expiredByTimer = expiredByTimer,
            due7Days = due7Days
        )
    }

    fun clearAll() {
        rateLimitRetryJob?.cancel()
        rateLimitRetryJob = null
        checkInFlightJob?.cancel()
        checkInFlightJob = null
        storage.clear()
        cachedData = null
        subscriptionBasicAuth = null
        activeAccountEmail = ""
        isConnected = false
        _state.value = SubscriptionUiState()
    }

    suspend fun evaluateOnConnect(
        emailLower: String,
        subBasicAuth: String,
        isAutoLoginMount: Boolean
    ): Pair<Boolean, Boolean> {
        val saved = storage.load()
        val sameAccount = saved != null && saved.accountEmail == emailLower
        var runQuiet7DayCheck = false

        val allowedNow = if (isAutoLoginMount && sameAccount && saved != null) {
            cachedData = saved
            val ev = evaluateStoredSubscription(saved)
            when {
                saved.admin -> {
                    _state.value = SubscriptionUiState(
                        phase = SubscriptionGatePhase.ALLOWED,
                        data = saved,
                        remainingMs = null,
                        isChecking = false,
                        clockUntrustworthy = false
                    )
                    true
                }
                ev.clockUntrustworthy -> {
                    _state.value = SubscriptionUiState(
                        phase = SubscriptionGatePhase.VERIFYING,
                        data = saved,
                        remainingMs = null,
                        isChecking = true,
                        clockUntrustworthy = true
                    )
                    runOnlineCheck(
                        basicAuth = subBasicAuth,
                        accountEmail = emailLower,
                        isBackground = false,
                        blockingOnUnreachable = true
                    )
                }
                ev.expiredByTimer -> {
                    _state.value = SubscriptionUiState(
                        phase = SubscriptionGatePhase.VERIFYING,
                        data = saved,
                        remainingMs = 0L,
                        isChecking = true,
                        clockUntrustworthy = false
                    )
                    runOnlineCheck(
                        basicAuth = subBasicAuth,
                        accountEmail = emailLower,
                        isBackground = false,
                        blockingOnUnreachable = true
                    )
                }
                else -> {
                    runQuiet7DayCheck = ev.due7Days
                    _state.value = SubscriptionUiState(
                        phase = SubscriptionGatePhase.ALLOWED,
                        data = saved,
                        remainingMs = ev.remainingMs,
                        isChecking = false,
                        clockUntrustworthy = false
                    )
                    true
                }
            }
        } else {
            cachedData = if (sameAccount) saved else null
            _state.value = SubscriptionUiState(
                phase = SubscriptionGatePhase.VERIFYING,
                data = cachedData,
                remainingMs = null,
                isChecking = true,
                clockUntrustworthy = false
            )
            runOnlineCheck(
                basicAuth = subBasicAuth,
                accountEmail = emailLower,
                isBackground = false,
                blockingOnUnreachable = true
            )
        }

        return allowedNow to runQuiet7DayCheck
    }

    suspend fun runOnlineCheck(
        basicAuth: String? = null,
        accountEmail: String,
        isBackground: Boolean,
        blockingOnUnreachable: Boolean
    ): Boolean {
        rateLimitRetryJob?.cancel()
        rateLimitRetryJob = null
        _state.value = _state.value.copy(isChecking = true)

        val authToUse = basicAuth ?: subscriptionBasicAuth
        val result = SubscriptionApi.checkSubscriptionStatus(authToUse)

        if (!isConnected || activeAccountEmail != accountEmail) {
            return false
        }

        return when (result) {
            is SubscriptionCheckResult.Ok -> {
                val nowLocal = System.currentTimeMillis()
                val stored = StoredSubscriptionData(
                    accountEmail = accountEmail,
                    status = result.data.status,
                    plan = result.data.plan,
                    exp = result.data.exp,
                    admin = result.data.admin,
                    lastCheckLocalMs = nowLocal,
                    clockOffsetMs = result.data.now - nowLocal,
                    basicAuth = authToUse
                )
                storage.save(stored)
                cachedData = stored

                val ev = evaluateStoredSubscription(stored, nowLocal)
                if (stored.admin || (stored.status == "active" && ev.remainingMs > 0L)) {
                    _state.value = SubscriptionUiState(
                        phase = SubscriptionGatePhase.ALLOWED,
                        data = stored,
                        remainingMs = if (stored.admin) null else ev.remainingMs,
                        isChecking = false,
                        clockUntrustworthy = false
                    )
                    true
                } else {
                    onStopStreams()
                    _state.value = SubscriptionUiState(
                        phase = SubscriptionGatePhase.BLOCKED_EXPIRED,
                        data = stored,
                        remainingMs = 0L,
                        isChecking = false,
                        clockUntrustworthy = false
                    )
                    false
                }
            }

            SubscriptionCheckResult.Unauthorized -> {
                onForceSignOut("Please sign in again.")
                false
            }

            SubscriptionCheckResult.RateLimited -> {
                rateLimitRetryJob = scope.launch {
                    delay(SUBSCRIPTION_RATE_LIMIT_RETRY_MS)
                    if (isConnected && activeAccountEmail == accountEmail) {
                        runOnlineCheck(
                            basicAuth = authToUse,
                            accountEmail = accountEmail,
                            isBackground = true,
                            blockingOnUnreachable = false
                        )
                    }
                }
                val cached = cachedData
                if (cached != null && cached.accountEmail == accountEmail) {
                    val ev = evaluateStoredSubscription(cached)
                    if (!ev.clockUntrustworthy && !ev.expiredByTimer) {
                        _state.value = SubscriptionUiState(
                            phase = SubscriptionGatePhase.ALLOWED,
                            data = cached,
                            remainingMs = if (cached.admin) null else ev.remainingMs,
                            isChecking = false,
                            clockUntrustworthy = false
                        )
                        return true
                    }
                }
                if (blockingOnUnreachable) {
                    onStopStreams()
                    _state.value = _state.value.copy(
                        phase = SubscriptionGatePhase.BLOCKED_NETWORK,
                        isChecking = false
                    )
                } else {
                    _state.value = _state.value.copy(isChecking = false)
                }
                false
            }

            is SubscriptionCheckResult.Unreachable -> {
                if (isBackground && !blockingOnUnreachable) {
                    _state.value = _state.value.copy(isChecking = false)
                    _state.value.phase == SubscriptionGatePhase.ALLOWED
                } else {
                    onStopStreams()
                    _state.value = _state.value.copy(
                        phase = SubscriptionGatePhase.BLOCKED_NETWORK,
                        isChecking = false
                    )
                    false
                }
            }
        }
    }

    suspend fun evaluatePeriodicOrForeground(trigger7DayCheck: Boolean, onAllowedAndNeedSync: suspend () -> Unit) {
        if (!isConnected) return
        val phase = _state.value.phase
        if (
            phase == SubscriptionGatePhase.BLOCKED_EXPIRED ||
            phase == SubscriptionGatePhase.BLOCKED_NETWORK ||
            phase == SubscriptionGatePhase.VERIFYING
        ) {
            return
        }
        val now = System.currentTimeMillis()
        if (trigger7DayCheck) {
            if (now - lastForegroundCheckMs < 1500L) return
            lastForegroundCheckMs = now
        }

        val saved = cachedData ?: storage.load() ?: return
        cachedData = saved

        if (saved.admin) {
            if (phase != SubscriptionGatePhase.ALLOWED) {
                _state.value = SubscriptionUiState(
                    phase = SubscriptionGatePhase.ALLOWED,
                    data = saved,
                    remainingMs = null,
                    isChecking = false,
                    clockUntrustworthy = false
                )
            }
            return
        }

        val ev = evaluateStoredSubscription(saved, now)
        if (ev.clockUntrustworthy) {
            _state.value = _state.value.copy(
                phase = SubscriptionGatePhase.VERIFYING,
                clockUntrustworthy = true,
                isChecking = true
            )
            runOnlineCheck(
                basicAuth = subscriptionBasicAuth ?: saved.basicAuth,
                accountEmail = saved.accountEmail,
                isBackground = false,
                blockingOnUnreachable = true
            )
            return
        }

        if (ev.expiredByTimer) {
            val ok = runOnlineCheck(
                basicAuth = subscriptionBasicAuth ?: saved.basicAuth,
                accountEmail = saved.accountEmail,
                isBackground = false,
                blockingOnUnreachable = true
            )
            if (ok && isConnected) {
                onAllowedAndNeedSync()
            }
            return
        }

        _state.value = _state.value.copy(
            phase = SubscriptionGatePhase.ALLOWED,
            data = saved,
            remainingMs = ev.remainingMs,
            clockUntrustworthy = false
        )

        if (trigger7DayCheck && ev.due7Days) {
            scope.launch {
                runOnlineCheck(
                    basicAuth = subscriptionBasicAuth ?: saved.basicAuth,
                    accountEmail = saved.accountEmail,
                    isBackground = true,
                    blockingOnUnreachable = false
                )
            }
        }
    }

    companion object {
        private const val SUBSCRIPTION_CHECK_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L
        private const val SUBSCRIPTION_RATE_LIMIT_RETRY_MS = 60_000L
    }
}
