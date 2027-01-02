package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BusinessInfo
import com.example.data.CustomerPreferences
import com.example.data.CustomerQrToken
import com.example.data.CustomerStreakRow
import com.example.data.CustomerSummary
import com.example.data.HistoryEvent
import com.example.data.LoyaltyCardSummary
import com.example.data.LoyaltyProgramRow
import com.example.data.NotificationItem
import com.example.data.OwnerDashboardStats
import com.example.data.QrCustomerPreview
import com.example.data.QrStampResult
import com.example.data.RecentApprovalRow
import com.example.data.ReferralSummary
import com.example.data.RewardRow
import com.example.data.ShopOfferRow
import com.example.data.ShopStaffMember
import com.example.data.ShopWithOffer
import com.example.data.StampRequestRow
import com.example.data.StreakRequestRow
import com.example.data.SupabaseClient
import com.example.data.SupabaseLoyaltyApi
import com.example.data.SupabaseOwnerStatsApi
import com.example.data.SupabaseQrStampApi
import com.example.data.SupabaseReferralApi
import com.example.data.SupabaseStaffApi
import com.example.data.SupabaseStreaksAndOffersApi
import com.example.data.UserSession
import com.example.domain.OwnerAnalyticsSummary
import com.example.domain.AuthErrors
import com.example.domain.AuthFields
import com.example.domain.AuthMode
import com.example.domain.Role
import com.example.domain.StaffAccessMode
import com.example.domain.StaffMembershipCandidate
import com.example.domain.formatCooldownLabel
import com.example.domain.formatOfferTitle
import com.example.domain.isValidCashierEmail
import com.example.domain.mapQrScanErrorMessage
import com.example.domain.resolveEffectiveStreak
import com.example.domain.resolveStaffAccess
import com.example.domain.validateAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class AuthUiState(
    val loading: Boolean = false,
    val errors: AuthErrors = AuthErrors(),
    val authError: String? = null,
    val statusMessage: String? = null,
)

data class CustomerUiState(
    val loadingShops: Boolean = false,
    val shops: List<ShopWithOffer> = emptyList(),
    val loadingCards: Boolean = false,
    val cards: List<LoyaltyCardSummary> = emptyList(),
    val loadingHistory: Boolean = false,
    val history: List<HistoryEvent> = emptyList(),
    val loadingNotifications: Boolean = false,
    val notifications: List<NotificationItem> = emptyList(),
    val preferences: CustomerPreferences = CustomerPreferences(),
    val savingPreferences: Boolean = false,
    val userLocation: SimpleCoordinates? = null,
    val submittingScan: Boolean = false,
    val scanMessage: String? = null,
    val scanError: String? = null,
    val streaks: List<CustomerStreakRow> = emptyList(),
    val pendingStreakShopIds: Set<String> = emptySet(),
    val offers: List<ShopOfferRow> = emptyList(),
    val streakBusy: Boolean = false,
    val streakMessage: String? = null,
    val streakError: String? = null,
    val referral: ReferralSummary = ReferralSummary(),
    val selectedReferralBusinessId: String? = null,
    val loadingReferral: Boolean = false,
    val applyingReferral: Boolean = false,
    val referralMessage: String? = null,
    val referralError: String? = null,
    val referralBonusBanner: String? = null,
    val qrToken: CustomerQrUiState = CustomerQrUiState(),
    val error: String? = null,
) {
    val unreadNotificationsCount: Int get() = notifications.count { it.isUnread }
    val activeStreakCount: Int
        get() = streaks.maxOfOrNull { row ->
            resolveEffectiveStreak(
                rawStreak = row.currentStreak,
                rawRestorable = row.restorableStreak,
                lastApprovedAtIso = row.lastApprovedAt,
                serverActiveStreak = row.serverActiveStreak,
                serverRestorableStreak = row.serverRestorableStreak,
                serverIsExpired = row.serverIsExpired,
                serverRemainingSeconds = row.serverRemainingSeconds,
                fetchedAtMillis = row.fetchedAtMillis,
            ).activeStreak
        } ?: 0
}

data class CustomerQrUiState(
    val loading: Boolean = false,
    val token: CustomerQrToken? = null,
    val generationId: Int = 0,
    val error: String? = null,
)

data class QrScanUiState(
    val lookingUp: Boolean = false,
    val granting: Boolean = false,
    val preview: QrCustomerPreview? = null,
    val lastResult: QrStampResult? = null,
    val idempotencyKey: String? = null,
    val error: String? = null,
)

data class OwnerUiState(
    val loading: Boolean = false,
    val saving: Boolean = false,
    val savingOffer: Boolean = false,
    val savingStaff: Boolean = false,
    val sendingReminders: Boolean = false,
    val processingId: String? = null,
    val membershipRole: String = "owner",
    val assignedShopName: String = "",
    val cashierAccessRevoked: Boolean = false,
    val business: BusinessInfo? = null,
    val programs: List<LoyaltyProgramRow> = emptyList(),
    val shopOffers: List<ShopOfferRow> = emptyList(),
    val staffMembers: List<ShopStaffMember> = emptyList(),
    val pendingRequests: List<StampRequestRow> = emptyList(),
    val recentApprovals: List<RecentApprovalRow> = emptyList(),
    val streakRequests: List<StreakRequestRow> = emptyList(),
    val unlockedRewards: List<RewardRow> = emptyList(),
    val customers: List<CustomerSummary> = emptyList(),
    val stats: OwnerDashboardStats = OwnerDashboardStats(),
    val analytics: OwnerAnalyticsSummary = OwnerAnalyticsSummary(),
    val analyticsLoaded: Boolean = false,
    val analyticsError: String? = null,
    val qrScan: QrScanUiState = QrScanUiState(),
    val error: String? = null,
    val message: String? = null,
) {
    val isCashierMode: Boolean
        get() = membershipRole.equals("cashier", ignoreCase = true) ||
            membershipRole.equals("staff", ignoreCase = true)
}

data class AppUiState(
    val activeRole: Role? = null,
    val session: UserSession? = null,
    val auth: AuthUiState = AuthUiState(),
    val customer: CustomerUiState = CustomerUiState(),
    val owner: OwnerUiState = OwnerUiState(),
)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val supabase = SupabaseClient(application.applicationContext)
    private val loyaltyApi = SupabaseLoyaltyApi(supabase)
    private val streaksOffersApi = SupabaseStreaksAndOffersApi(supabase)
    private val staffApi = SupabaseStaffApi(supabase)
    private val qrStampApi = SupabaseQrStampApi(supabase)
    private val referralApi = SupabaseReferralApi(supabase)
    private val ownerStatsApi = SupabaseOwnerStatsApi(supabase)
    private val localNotifications = LocalNotificationHelper(application.applicationContext)

    private val initialSession = supabase.getCurrentSession()
    private val initialRole = if (initialSession != null) supabase.getActiveRole() else null

    private var refreshingOwner = false
    private var refreshingShops = false
    private var refreshingCards = false
    private var refreshingHistory = false
    private var refreshingNotifications = false

    private val _uiState = MutableStateFlow(
        AppUiState(activeRole = initialRole, session = initialSession)
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    init {
        if (initialSession != null && initialRole != null) {
            if (initialRole == Role.OWNER) refreshOwnerData() else refreshCustomerData()
        }
    }

    fun enterPreview(role: Role) {
        _uiState.update { it.copy(activeRole = role, auth = AuthUiState()) }
        if (role == Role.OWNER) refreshOwnerData() else refreshCustomerData()
    }

    fun leaveRole() {
        supabase.saveActiveRole(null)
        _uiState.update {
            it.copy(
                activeRole = null,
                auth = AuthUiState(),
                customer = CustomerUiState(),
                owner = OwnerUiState(),
            )
        }
    }

    fun clearAuthFeedback() {
        _uiState.update { it.copy(auth = it.auth.copy(authError = null, statusMessage = null)) }
    }

    fun resetAuthState() {
        _uiState.update { it.copy(auth = AuthUiState()) }
    }

    fun submitAuth(role: Role, mode: AuthMode, fields: AuthFields) {
        val found = validateAuth(mode, fields)
        if (!found.isEmpty) {
            _uiState.update { it.copy(auth = AuthUiState(errors = found)) }
            return
        }
        _uiState.update { it.copy(auth = AuthUiState(loading = true)) }

        viewModelScope.launch {
            try {
                if (mode == AuthMode.REGISTER) {
                    val result = supabase.signUpWithEmail(fields.email, fields.password, fields.name)
                    if (result.session != null) {
                        supabase.saveActiveRole(role)
                        _uiState.update { it.copy(activeRole = role, session = result.session, auth = AuthUiState()) }
                        if (role == Role.OWNER) refreshOwnerData() else refreshCustomerData()
                    } else {
                        _uiState.update {
                            it.copy(
                                auth = AuthUiState(
                                    statusMessage = "Account created! Please check your email to confirm your account, then log in."
                                )
                            )
                        }
                    }
                } else {
                    val session = supabase.signInWithEmail(fields.email, fields.password)
                    supabase.saveActiveRole(role)
                    _uiState.update { it.copy(activeRole = role, session = session, auth = AuthUiState()) }
                    if (role == Role.OWNER) refreshOwnerData() else refreshCustomerData()
                }
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(auth = AuthUiState(authError = err.message ?: "Something went wrong. Please try again."))
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            try {
                supabase.signOut()
            } catch (_: Exception) {
                supabase.clearSession()
            }
            localNotifications.clearSeen()
            _uiState.update { AppUiState(session = null, activeRole = null) }
        }
    }

    // ---- Customer Phase 2, 3 & 5 ----

    fun refreshCustomerData() {
        refreshShops()
        refreshPublicOffers()
        refreshCustomerCards()
        refreshCustomerStreaks()
        refreshCustomerHistory()
        refreshCustomerPreferences()
        refreshNotifications()
        refreshReferralSummary()
    }

    fun selectReferralShop(businessId: String) {
        _uiState.update {
            it.copy(
                customer = it.customer.copy(
                    selectedReferralBusinessId = businessId,
                    referralError = null,
                    referralMessage = null,
                )
            )
        }
        refreshReferralSummary(businessId)
    }

    fun refreshReferralSummary(businessIdOverride: String? = null) {
        if (supabase.getCurrentSession() == null) return
        val currentCust = _uiState.value.customer
        val targetBizId = businessIdOverride
            ?: currentCust.selectedReferralBusinessId
            ?: currentCust.cards.firstOrNull()?.businessId
            ?: currentCust.shops.firstOrNull()?.business?.id
        val previousMonthlyRewarded = currentCust.referral.monthlyRewardedCount
        _uiState.update {
            it.copy(
                customer = it.customer.copy(
                    loadingReferral = true,
                    selectedReferralBusinessId = targetBizId,
                )
            )
        }
        viewModelScope.launch {
            try {
                val summary = referralApi.getMyReferralSummary(targetBizId)
                val newlyEarnedFriendBonus = previousMonthlyRewarded > 0 &&
                    summary.monthlyRewardedCount > previousMonthlyRewarded
                val banner = if (newlyEarnedFriendBonus) {
                    "Your friend visited! You earned +1 referral bonus stamp (${summary.monthlyRewardedCount}/${summary.monthlyCap} this month)."
                } else {
                    _uiState.value.customer.referralBonusBanner
                }
                _uiState.update {
                    it.copy(
                        customer = it.customer.copy(
                            referral = summary,
                            selectedReferralBusinessId = summary.businessId ?: targetBizId,
                            loadingReferral = false,
                            referralBonusBanner = banner,
                        )
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(customer = it.customer.copy(loadingReferral = false)) }
            }
        }
    }

    fun applyReferralCode(code: String, businessId: String? = null) {
        if (supabase.getCurrentSession() == null || _uiState.value.customer.applyingReferral) return
        val targetBizId = businessId
            ?: _uiState.value.customer.selectedReferralBusinessId
            ?: _uiState.value.customer.shops.firstOrNull()?.business?.id
        _uiState.update {
            it.copy(
                customer = it.customer.copy(
                    applyingReferral = true,
                    referralError = null,
                    referralMessage = null,
                )
            )
        }
        viewModelScope.launch {
            try {
                val applied = referralApi.applyReferralCode(code, targetBizId)
                _uiState.update {
                    it.copy(
                        customer = it.customer.copy(
                            applyingReferral = false,
                            referralMessage = "Code $applied applied! Your friend earns +1 bonus stamp after your first approved visit.",
                        )
                    )
                }
                refreshReferralSummary(targetBizId)
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        customer = it.customer.copy(
                            applyingReferral = false,
                            referralError = err.message ?: "Could not apply referral code.",
                        )
                    )
                }
            }
        }
    }

    fun clearReferralFeedback() {
        _uiState.update {
            it.copy(
                customer = it.customer.copy(
                    referralMessage = null,
                    referralError = null,
                )
            )
        }
    }

    fun dismissReferralBonusBanner() {
        _uiState.update { it.copy(customer = it.customer.copy(referralBonusBanner = null)) }
    }

    fun refreshShops(force: Boolean = true) {
        if (!supabase.isConfigured || refreshingShops) return
        if (!force && _uiState.value.customer.shops.isNotEmpty()) return
        refreshingShops = true
        _uiState.update { it.copy(customer = it.customer.copy(loadingShops = true, error = null)) }
        viewModelScope.launch {
            try {
                val shops = loyaltyApi.getParticipatingShops()
                _uiState.update { it.copy(customer = it.customer.copy(loadingShops = false, shops = shops)) }
            } catch (err: Exception) {
                _uiState.update { it.copy(customer = it.customer.copy(loadingShops = false, error = err.message)) }
            } finally {
                refreshingShops = false
            }
        }
    }

    fun refreshCustomerCards(force: Boolean = true) {
        val currentSession = supabase.getCurrentSession() ?: return
        if (refreshingCards) return
        if (!force && _uiState.value.customer.cards.isNotEmpty()) return
        refreshingCards = true
        _uiState.update {
            it.copy(session = currentSession, customer = it.customer.copy(loadingCards = true, error = null))
        }
        viewModelScope.launch {
            try {
                val cards = loyaltyApi.getCustomerCards()
                _uiState.update { it.copy(customer = it.customer.copy(loadingCards = false, cards = cards)) }
            } catch (err: Exception) {
                _uiState.update { it.copy(customer = it.customer.copy(loadingCards = false, error = err.message)) }
            } finally {
                refreshingCards = false
            }
        }
    }

    fun refreshCustomerHistory(force: Boolean = true) {
        if (supabase.getCurrentSession() == null || refreshingHistory) return
        if (!force && _uiState.value.customer.history.isNotEmpty()) return
        refreshingHistory = true
        _uiState.update { it.copy(customer = it.customer.copy(loadingHistory = true)) }
        viewModelScope.launch {
            try {
                val history = loyaltyApi.getCustomerHistory()
                _uiState.update { it.copy(customer = it.customer.copy(loadingHistory = false, history = history)) }
            } catch (err: Exception) {
                _uiState.update { it.copy(customer = it.customer.copy(loadingHistory = false, error = err.message)) }
            } finally {
                refreshingHistory = false
            }
        }
    }

    fun submitStampRequest(businessId: String) {
        if (supabase.getCurrentSession() == null) {
            _uiState.update {
                it.copy(
                    customer = it.customer.copy(
                        scanMessage = "Shop code recognised (ID ending ${businessId.takeLast(6)}). Sign in to send a stamp request.",
                        scanError = null,
                    )
                )
            }
            return
        }

        val existingPendingCard = _uiState.value.customer.cards.firstOrNull {
            it.businessId == businessId && it.hasPendingRequest
        }
        if (existingPendingCard != null) {
            _uiState.update {
                it.copy(
                    customer = it.customer.copy(
                        submittingScan = false,
                        scanMessage = "Request pending approval at ${existingPendingCard.businessName}. Please wait for the owner to review it.",
                        scanError = null,
                    )
                )
            }
            return
        }

        _uiState.update {
            it.copy(customer = it.customer.copy(submittingScan = true, scanMessage = null, scanError = null))
        }
        val idempotencyKey = UUID.randomUUID().toString()
        viewModelScope.launch {
            try {
                val res = loyaltyApi.createStampRequest(businessId, idempotencyKey)
                val msg = if (res.duplicate) {
                    "Request pending approval at ${res.businessName} (status: ${res.status})."
                } else {
                    "Stamp request sent to ${res.businessName}! Show your purchase to the owner for approval."
                }
                _uiState.update {
                    it.copy(customer = it.customer.copy(submittingScan = false, scanMessage = msg))
                }
                refreshCustomerCards(force = true)
                refreshCustomerHistory(force = true)
                refreshNotifications(force = true)
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        customer = it.customer.copy(
                            submittingScan = false,
                            scanError = err.message ?: "Could not send stamp request.",
                        )
                    )
                }
            }
        }
    }

    fun clearScanFeedback() {
        _uiState.update {
            it.copy(customer = it.customer.copy(scanMessage = null, scanError = null, submittingScan = false))
        }
    }

    fun refreshCustomerPreferences() {
        if (supabase.getCurrentSession() == null) return
        viewModelScope.launch {
            try {
                val prefs = loyaltyApi.getCustomerPreferences()
                _uiState.update { it.copy(customer = it.customer.copy(preferences = prefs)) }
            } catch (_: Exception) {
                // Keep current local preferences if server call fails
            }
        }
    }

    fun updateCustomerPreferences(prefs: CustomerPreferences) {
        _uiState.update { it.copy(customer = it.customer.copy(preferences = prefs, savingPreferences = true, error = null)) }
        if (supabase.getCurrentSession() == null) {
            _uiState.update { it.copy(customer = it.customer.copy(savingPreferences = false)) }
            return
        }
        viewModelScope.launch {
            try {
                val saved = loyaltyApi.saveCustomerPreferences(prefs)
                _uiState.update { it.copy(customer = it.customer.copy(preferences = saved, savingPreferences = false)) }
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        customer = it.customer.copy(
                            savingPreferences = false,
                            error = err.message ?: "Could not save notification preferences.",
                        )
                    )
                }
            }
        }
    }

    fun refreshNotifications(force: Boolean = true) {
        if (supabase.getCurrentSession() == null || refreshingNotifications) return
        if (!force && _uiState.value.customer.notifications.isNotEmpty()) return
        refreshingNotifications = true
        _uiState.update { it.copy(customer = it.customer.copy(loadingNotifications = true)) }
        viewModelScope.launch {
            try {
                val items = loyaltyApi.getNotifications()
                val pushEnabled = _uiState.value.customer.preferences.pushEnabled
                localNotifications.notifyNewUnread(items, pushEnabled)
                _uiState.update {
                    it.copy(customer = it.customer.copy(loadingNotifications = false, notifications = items))
                }
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(customer = it.customer.copy(loadingNotifications = false, error = err.message))
                }
            } finally {
                refreshingNotifications = false
            }
        }
    }

    fun markNotificationRead(notificationId: String) {
        if (supabase.getCurrentSession() == null) return
        _uiState.update { state ->
            state.copy(
                customer = state.customer.copy(
                    notifications = state.customer.notifications.map { item ->
                        if (item.id == notificationId && item.isUnread) {
                            item.copy(readAt = "read")
                        } else item
                    }
                )
            )
        }
        viewModelScope.launch {
            try {
                loyaltyApi.markNotificationRead(notificationId)
            } catch (_: Exception) {
                refreshNotifications()
            }
        }
    }

    fun markAllNotificationsRead() {
        if (supabase.getCurrentSession() == null) return
        viewModelScope.launch {
            try {
                loyaltyApi.markAllNotificationsRead()
                refreshNotifications()
            } catch (err: Exception) {
                _uiState.update { it.copy(customer = it.customer.copy(error = err.message)) }
            }
        }
    }

    fun updateUserLocation(coords: SimpleCoordinates?) {
        _uiState.update { it.copy(customer = it.customer.copy(userLocation = coords)) }
    }

    fun refreshPublicOffers() {
        if (!supabase.isConfigured) return
        viewModelScope.launch {
            try {
                val offers = streaksOffersApi.getPublicOffers()
                _uiState.update { it.copy(customer = it.customer.copy(offers = offers)) }
            } catch (_: Exception) {
                // Gracefully keep existing offers if migration 005 has not been run yet
            }
        }
    }

    fun refreshCustomerStreaks() {
        if (supabase.getCurrentSession() == null) return
        viewModelScope.launch {
            try {
                val rows = streaksOffersApi.getCustomerStreaks()
                val pending = try {
                    streaksOffersApi.getCustomerPendingStreakShopIds()
                } catch (_: Exception) {
                    rows.filter { it.hasPendingRequest }.map { it.businessId }.toSet()
                }
                _uiState.update {
                    it.copy(
                        customer = it.customer.copy(
                            streaks = rows,
                            pendingStreakShopIds = pending,
                        )
                    )
                }
            } catch (_: Exception) {
                // Gracefully ignore until migration 005 is applied in Supabase
            }
        }
    }

    fun requestStreakCheckin(businessId: String) {
        if (supabase.getCurrentSession() == null) {
            _uiState.update {
                it.copy(customer = it.customer.copy(streakError = "Sign in to request a streak check-in."))
            }
            return
        }
        _uiState.update {
            it.copy(customer = it.customer.copy(streakBusy = true, streakMessage = null, streakError = null))
        }
        viewModelScope.launch {
            try {
                val (duplicate, shopName) = streaksOffersApi.requestStreakCheckin(businessId)
                val msg = if (duplicate) {
                    "You already have a pending streak request at $shopName."
                } else {
                    "Streak request sent to $shopName!"
                }
                _uiState.update {
                    it.copy(
                        customer = it.customer.copy(
                            streakBusy = false,
                            pendingStreakShopIds = it.customer.pendingStreakShopIds + businessId,
                            streakMessage = msg,
                        )
                    )
                }
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        customer = it.customer.copy(
                            streakBusy = false,
                            streakError = err.message ?: "Could not send streak request. Make sure SQL update 005 is run.",
                        )
                    )
                }
            }
        }
    }

    fun restoreStreak(businessId: String) {
        if (supabase.getCurrentSession() == null) return
        _uiState.update {
            it.copy(customer = it.customer.copy(streakBusy = true, streakMessage = null, streakError = null))
        }
        viewModelScope.launch {
            try {
                val (restoredCount, remainingFree) = streaksOffersApi.restoreStreak(businessId)
                _uiState.update {
                    it.copy(
                        customer = it.customer.copy(
                            streakBusy = false,
                            streakMessage = "Streak restored to $restoredCount! ($remainingFree free restore${if (remainingFree == 1) "" else "s"} left)",
                        )
                    )
                }
                refreshCustomerStreaks()
            } catch (err: Exception) {
                val msg = if (err.message?.contains("NO_FREE_RESTORES_LEFT") == true) {
                    "All 3 free streak restores are used."
                } else {
                    err.message ?: "Could not restore streak."
                }
                _uiState.update {
                    it.copy(customer = it.customer.copy(streakBusy = false, streakError = msg))
                }
            }
        }
    }

    fun clearStreakFeedback() {
        _uiState.update { it.copy(customer = it.customer.copy(streakMessage = null, streakError = null)) }
    }

    // ---- Owner Phase 2 & 3 ----

    fun refreshOwnerData() {
        val currentSession = supabase.getCurrentSession()
        if (currentSession == null) {
            _uiState.update { it.copy(session = null, owner = OwnerUiState()) }
            return
        }
        if (refreshingOwner) return
        refreshingOwner = true
        _uiState.update { it.copy(session = currentSession, owner = it.owner.copy(loading = true, error = null)) }

        viewModelScope.launch {
            try {
                val wasCashier = _uiState.value.owner.isCashierMode
                val memberships = staffApi.getMyMemberships()
                val latestSession = supabase.getCurrentSession()
                if (latestSession == null) {
                    _uiState.update { AppUiState(session = null, activeRole = null) }
                    return@launch
                }

                // Server-authoritative role resolution (when migration 009 is installed)
                if (memberships != null) {
                    val resolved = resolveStaffAccess(
                        memberships.map {
                            StaffMembershipCandidate(
                                businessId = it.businessId,
                                businessName = it.businessName,
                                role = it.role,
                                isActive = it.isActive,
                            )
                        }
                    )

                    if (resolved.mode == StaffAccessMode.CASHIER && resolved.membership != null) {
                        val shopId = resolved.membership.businessId
                        val shopName = resolved.membership.businessName
                        val cashierBiz = BusinessInfo(id = shopId, name = shopName)

                        val errors = mutableListOf<String>()
                        val requests = try {
                            loyaltyApi.getOwnerRequests(shopId)
                        } catch (err: Exception) {
                            errors.add(err.message ?: "requests")
                            _uiState.value.owner.pendingRequests
                        }
                        val streakRequests = try {
                            streaksOffersApi.getOwnerStreakRequests(shopId)
                        } catch (_: Exception) {
                            _uiState.value.owner.streakRequests
                        }

                        val finalSession = supabase.getCurrentSession()
                        if (finalSession == null) {
                            _uiState.update { AppUiState(session = null, activeRole = null) }
                            return@launch
                        }

                        _uiState.update {
                            it.copy(
                                session = finalSession,
                                owner = it.owner.copy(
                                    loading = false,
                                    membershipRole = "cashier",
                                    assignedShopName = shopName,
                                    cashierAccessRevoked = false,
                                    business = cashierBiz,
                                    programs = emptyList(),
                                    shopOffers = emptyList(),
                                    staffMembers = emptyList(),
                                    pendingRequests = requests,
                                    recentApprovals = emptyList(),
                                    streakRequests = streakRequests,
                                    unlockedRewards = emptyList(),
                                    customers = emptyList(),
                                    stats = OwnerDashboardStats(),
                                    analytics = OwnerAnalyticsSummary(),
                                    analyticsLoaded = false,
                                    analyticsError = null,
                                    error = errors.firstOrNull(),
                                )
                            )
                        }
                        return@launch
                    }

                    if (resolved.mode == StaffAccessMode.NONE && wasCashier) {
                        _uiState.update {
                            it.copy(
                                session = latestSession,
                                owner = OwnerUiState(
                                    loading = false,
                                    membershipRole = "cashier",
                                    assignedShopName = it.owner.assignedShopName,
                                    cashierAccessRevoked = true,
                                    error = "Your cashier access has been paused or removed by the shop owner.",
                                )
                            )
                        }
                        return@launch
                    }
                }

                val business = supabase.getMyBusinesses().firstOrNull()
                val sessionAfterBiz = supabase.getCurrentSession()
                if (sessionAfterBiz == null) {
                    _uiState.update { AppUiState(session = null, activeRole = null) }
                    return@launch
                }
                if (business == null) {
                    _uiState.update {
                        it.copy(
                            session = sessionAfterBiz,
                            owner = it.owner.copy(
                                loading = false,
                                membershipRole = "owner",
                                assignedShopName = "",
                                cashierAccessRevoked = false,
                                business = null,
                                programs = emptyList(),
                                staffMembers = emptyList(),
                            ),
                        )
                    }
                    return@launch
                }

                // Commit the business immediately so a secondary query error never hides it
                _uiState.update {
                    it.copy(
                        session = sessionAfterBiz,
                        owner = it.owner.copy(
                            membershipRole = "owner",
                            assignedShopName = business.name,
                            cashierAccessRevoked = false,
                            business = business,
                        ),
                    )
                }

                val errors = mutableListOf<String>()
                val programs = try {
                    supabase.getBusinessPrograms(business.id)
                } catch (err: Exception) {
                    errors.add(err.message ?: "offers")
                    _uiState.value.owner.programs
                }
                val requests = try {
                    loyaltyApi.getOwnerRequests(business.id)
                } catch (err: Exception) {
                    errors.add(err.message ?: "requests")
                    _uiState.value.owner.pendingRequests
                }
                val unlocked = try {
                    loyaltyApi.getOwnerUnlockedRewards(business.id)
                } catch (err: Exception) {
                    errors.add(err.message ?: "rewards")
                    _uiState.value.owner.unlockedRewards
                }
                val (customers, stats) = try {
                    loyaltyApi.getOwnerCustomersAndStats(
                        businessId = business.id,
                        inactiveReminderDays = business.inactiveReminderDays,
                    )
                } catch (err: Exception) {
                    errors.add(err.message ?: "customers")
                    _uiState.value.owner.customers to _uiState.value.owner.stats
                }

                val streakRequests = try {
                    streaksOffersApi.getOwnerStreakRequests(business.id)
                } catch (_: Exception) {
                    _uiState.value.owner.streakRequests
                }
                val shopOffers = try {
                    streaksOffersApi.getBusinessOffers(business.id)
                } catch (_: Exception) {
                    _uiState.value.owner.shopOffers
                }
                val recentApprovals = try {
                    loyaltyApi.getOwnerRecentApprovals(business.id)
                } catch (_: Exception) {
                    _uiState.value.owner.recentApprovals
                }
                val staffMembers = try {
                    staffApi.getShopStaff(business.id)
                } catch (_: Exception) {
                    _uiState.value.owner.staffMembers
                }
                val referralEnabled = try {
                    referralApi.getBusinessReferralEnabled(business.id)
                } catch (_: Exception) {
                    business.referralBonusEnabled
                }
                val hydratedBusiness = business.copy(referralBonusEnabled = referralEnabled)

                var analyticsLoaded = _uiState.value.owner.analyticsLoaded
                var analyticsError: String? = null
                val analytics = try {
                    val fetched = ownerStatsApi.getOwnerDashboardStats(business.id)
                    analyticsLoaded = true
                    fetched
                } catch (err: Exception) {
                    analyticsError = err.message ?: "Live analytics unavailable. Run SQL migration 013 in Supabase."
                    _uiState.value.owner.analytics
                }

                val finalSession = supabase.getCurrentSession()
                if (finalSession == null) {
                    _uiState.update { AppUiState(session = null, activeRole = null) }
                    return@launch
                }

                _uiState.update {
                    it.copy(
                        session = finalSession,
                        owner = it.owner.copy(
                            loading = false,
                            membershipRole = "owner",
                            assignedShopName = hydratedBusiness.name,
                            cashierAccessRevoked = false,
                            business = hydratedBusiness,
                            programs = programs,
                            shopOffers = shopOffers,
                            staffMembers = staffMembers,
                            pendingRequests = requests,
                            recentApprovals = recentApprovals,
                            streakRequests = streakRequests,
                            unlockedRewards = unlocked,
                            customers = customers,
                            stats = stats,
                            analytics = analytics,
                            analyticsLoaded = analyticsLoaded,
                            analyticsError = analyticsError,
                            error = errors.firstOrNull(),
                        )
                    )
                }
            } catch (err: Exception) {
                val finalSession = supabase.getCurrentSession()
                if (finalSession == null) {
                    _uiState.update { AppUiState(session = null, activeRole = null) }
                } else {
                    _uiState.update {
                        it.copy(
                            session = finalSession,
                            owner = it.owner.copy(
                                loading = false,
                                error = err.message ?: "Could not load business data.",
                            )
                        )
                    }
                }
            } finally {
                refreshingOwner = false
            }
        }
    }

    fun registerBusiness(
        name: String,
        description: String,
        address: String,
        category: String,
        phone: String,
        operatingHours: String,
    ) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            _uiState.update { it.copy(owner = it.owner.copy(error = "Business name is required.")) }
            return
        }
        _uiState.update { it.copy(owner = it.owner.copy(saving = true, error = null, message = null)) }

        viewModelScope.launch {
            try {
                supabase.registerBusiness(
                    name = trimmedName,
                    description = description.trim().ifEmpty { null },
                    address = address.trim().ifEmpty { null },
                    category = category,
                    phone = phone.trim().ifEmpty { null },
                    operatingHours = operatingHours.trim().ifEmpty { null },
                )
                _uiState.update { it.copy(owner = it.owner.copy(saving = false, message = "Business registered!")) }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(owner = it.owner.copy(saving = false, error = err.message ?: "Could not register business."))
                }
            }
        }
    }

    fun updateBusinessProfile(
        name: String,
        description: String,
        address: String,
        category: String,
        phone: String,
        operatingHours: String,
    ) {
        if (_uiState.value.owner.isCashierMode) return
        val business = _uiState.value.owner.business ?: return
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            _uiState.update { it.copy(owner = it.owner.copy(error = "Business name is required.")) }
            return
        }
        _uiState.update { it.copy(owner = it.owner.copy(saving = true, error = null, message = null)) }
        viewModelScope.launch {
            try {
                supabase.updateBusinessProfile(
                    businessId = business.id,
                    name = trimmedName,
                    description = description.trim().ifEmpty { null },
                    address = address.trim().ifEmpty { null },
                    category = category,
                    phone = phone.trim().ifEmpty { null },
                    operatingHours = operatingHours.trim().ifEmpty { null },
                )
                _uiState.update { it.copy(owner = it.owner.copy(saving = false, message = "Business profile updated!")) }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(owner = it.owner.copy(saving = false, error = err.message ?: "Could not update business profile."))
                }
            }
        }
    }

    fun saveLoyaltyProgram(
        ruleType: String,
        threshold: Int,
        rewardTitle: String,
        minSpendAmount: Double?,
    ) {
        if (_uiState.value.owner.isCashierMode) return
        val business = _uiState.value.owner.business ?: return
        val trimmedReward = rewardTitle.trim()
        if (trimmedReward.isEmpty()) return
        if (ruleType == "spend" && (minSpendAmount == null || minSpendAmount <= 0.0)) {
            _uiState.update { it.copy(owner = it.owner.copy(error = "Enter a valid minimum spend amount.")) }
            return
        }

        _uiState.update { it.copy(owner = it.owner.copy(saving = true, error = null, message = null)) }
        viewModelScope.launch {
            try {
                val existingPrograms = _uiState.value.owner.programs
                val nextVersion = if (existingPrograms.isNotEmpty()) existingPrograms.first().version + 1 else 1
                supabase.createLoyaltyProgram(
                    businessId = business.id,
                    version = nextVersion,
                    title = formatOfferTitle(ruleType, threshold, trimmedReward, minSpendAmount),
                    ruleType = ruleType,
                    threshold = threshold,
                    rewardTitle = trimmedReward,
                    minSpendAmount = minSpendAmount,
                )
                _uiState.update {
                    it.copy(owner = it.owner.copy(saving = false, message = "Saved offer version $nextVersion!"))
                }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(owner = it.owner.copy(saving = false, error = err.message ?: "Could not save loyalty offer."))
                }
            }
        }
    }

    fun approveRequest(requestId: String, confirmedSpend: Double? = null, stampCount: Int = 1) {
        val safeCount = stampCount.coerceIn(1, 10)
        _uiState.update { it.copy(owner = it.owner.copy(processingId = requestId, error = null, message = null)) }
        viewModelScope.launch {
            try {
                val res = loyaltyApi.approveStampRequest(requestId, confirmedSpend, safeCount)
                val grantedLabel = if (res.stampsGranted == 1) "+1 stamp" else "+${res.stampsGranted} stamps"
                val referralNote = when {
                    res.referralStatus == "rewarded" || res.referralBonusAwarded -> " Referrer earned +1 bonus stamp!"
                    res.referralStatus == "capped" -> " Referral capped (4/month limit reached)."
                    else -> ""
                }
                val msg = if (res.rewardUnlocked) {
                    "Approved $grantedLabel! Reward unlocked (${res.stampCount}/${res.threshold}).$referralNote"
                } else {
                    "Approved $grantedLabel! Customer now has ${res.stampCount}/${res.threshold} stamps.$referralNote"
                }
                _uiState.update { it.copy(owner = it.owner.copy(processingId = null, message = msg)) }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(owner = it.owner.copy(processingId = null, error = err.message ?: "Could not approve request."))
                }
            }
        }
    }

    fun rejectRequest(requestId: String, reason: String? = null) {
        _uiState.update { it.copy(owner = it.owner.copy(processingId = requestId, error = null, message = null)) }
        viewModelScope.launch {
            try {
                loyaltyApi.rejectStampRequest(requestId, reason)
                _uiState.update { it.copy(owner = it.owner.copy(processingId = null, message = "Stamp request declined.")) }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(owner = it.owner.copy(processingId = null, error = err.message ?: "Could not reject request."))
                }
            }
        }
    }

    fun reverseStampTransaction(transactionId: String, reason: String) {
        if (_uiState.value.owner.isCashierMode) return
        _uiState.update { it.copy(owner = it.owner.copy(processingId = transactionId, error = null, message = null)) }
        viewModelScope.launch {
            try {
                loyaltyApi.reverseStampTransaction(transactionId, reason)
                _uiState.update {
                    it.copy(owner = it.owner.copy(processingId = null, message = "Stamp approval reversed and customer notified."))
                }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            processingId = null,
                            error = err.message ?: "Could not undo stamp approval. Make sure SQL migration 008 is run.",
                        )
                    )
                }
            }
        }
    }

    fun redeemReward(rewardId: String) {
        if (_uiState.value.owner.isCashierMode) return
        _uiState.update { it.copy(owner = it.owner.copy(processingId = rewardId, error = null, message = null)) }
        viewModelScope.launch {
            try {
                loyaltyApi.redeemReward(rewardId)
                _uiState.update {
                    it.copy(owner = it.owner.copy(processingId = null, message = "Reward redeemed! New cycle started."))
                }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(owner = it.owner.copy(processingId = null, error = err.message ?: "Could not redeem reward."))
                }
            }
        }
    }

    fun updateBusinessSettings(
        inactiveReminderDays: Int,
        latitude: Double? = null,
        longitude: Double? = null,
    ) {
        if (_uiState.value.owner.isCashierMode) return
        val business = _uiState.value.owner.business ?: return
        val safeDays = inactiveReminderDays.coerceIn(1, 180)
        _uiState.update { it.copy(owner = it.owner.copy(saving = true, error = null, message = null)) }
        viewModelScope.launch {
            try {
                supabase.updateBusinessSettings(
                    businessId = business.id,
                    inactiveReminderDays = safeDays,
                    latitude = latitude,
                    longitude = longitude,
                )
                val msg = if (latitude != null && longitude != null) {
                    "Shop location and reminder settings saved!"
                } else {
                    "Inactive reminder threshold updated to $safeDays days."
                }
                _uiState.update { it.copy(owner = it.owner.copy(saving = false, message = msg)) }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(owner = it.owner.copy(saving = false, error = err.message ?: "Could not save shop settings."))
                }
            }
        }
    }

    fun updateBusinessCooldown(cooldownMinutes: Int) {
        if (_uiState.value.owner.isCashierMode) return
        val business = _uiState.value.owner.business ?: return
        val safe = cooldownMinutes.coerceIn(0, 1440)
        _uiState.update { it.copy(owner = it.owner.copy(saving = true, error = null, message = null)) }
        viewModelScope.launch {
            try {
                supabase.updateBusinessCooldown(businessId = business.id, cooldownMinutes = safe)
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            saving = false,
                            business = business.copy(requestCooldownMinutes = safe),
                            message = "Cooldown updated to ${formatCooldownLabel(safe)}.",
                        )
                    )
                }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            saving = false,
                            error = err.message ?: "Could not update cooldown. Make sure SQL migration 006 is run.",
                        )
                    )
                }
            }
        }
    }

    fun updateReferralBonusEnabled(enabled: Boolean) {
        if (_uiState.value.owner.isCashierMode) return
        val business = _uiState.value.owner.business ?: return
        _uiState.update { it.copy(owner = it.owner.copy(saving = true, error = null, message = null)) }
        viewModelScope.launch {
            try {
                referralApi.updateBusinessReferralEnabled(businessId = business.id, enabled = enabled)
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            saving = false,
                            business = business.copy(referralBonusEnabled = enabled),
                            message = if (enabled) {
                                "Referral Bonus enabled (+1 to referrer, max 4/month)."
                            } else {
                                "Referral Bonus paused for your shop."
                            },
                        )
                    )
                }
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            saving = false,
                            error = err.message ?: "Could not update Referral Bonus. Make sure SQL migrations 011 and 012 are run.",
                        )
                    )
                }
            }
        }
    }

    fun sendInactiveReminders(inactiveDays: Int) {
        if (_uiState.value.owner.isCashierMode) return
        val business = _uiState.value.owner.business ?: return
        _uiState.update { it.copy(owner = it.owner.copy(sendingReminders = true, error = null, message = null)) }
        viewModelScope.launch {
            try {
                val res = loyaltyApi.sendInactiveCustomerReminders(business.id, inactiveDays)
                val msg = when {
                    res.sent == 0 && res.skipped == 0 ->
                        "No customers inactive for ${res.inactiveDays}+ days right now."
                    else ->
                        "Sent ${res.sent} reminder(s), skipped ${res.skipped} (opted out or reminded in the last 7 days)."
                }
                _uiState.update { it.copy(owner = it.owner.copy(sendingReminders = false, message = msg)) }
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(owner = it.owner.copy(sendingReminders = false, error = err.message ?: "Could not send reminders."))
                }
            }
        }
    }

    fun approveStreakRequest(requestId: String) {
        _uiState.update { it.copy(owner = it.owner.copy(processingId = requestId, error = null, message = null)) }
        viewModelScope.launch {
            try {
                val newCount = streaksOffersApi.approveStreakRequest(requestId)
                _uiState.update {
                    it.copy(owner = it.owner.copy(processingId = null, message = "Streak approved! Customer is now at $newCount 🔥"))
                }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(owner = it.owner.copy(processingId = null, error = err.message ?: "Could not approve streak request."))
                }
            }
        }
    }

    fun rejectStreakRequest(requestId: String) {
        _uiState.update { it.copy(owner = it.owner.copy(processingId = requestId, error = null, message = null)) }
        viewModelScope.launch {
            try {
                streaksOffersApi.rejectStreakRequest(requestId)
                _uiState.update { it.copy(owner = it.owner.copy(processingId = null, message = "Streak request declined.")) }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(owner = it.owner.copy(processingId = null, error = err.message ?: "Could not reject streak request."))
                }
            }
        }
    }

    fun createShopOffer(
        offerType: String,
        title: String,
        badgeText: String?,
        description: String?,
        validUntil: String?,
    ) {
        if (_uiState.value.owner.isCashierMode) return
        val business = _uiState.value.owner.business ?: return
        _uiState.update { it.copy(owner = it.owner.copy(savingOffer = true, error = null, message = null)) }
        viewModelScope.launch {
            try {
                streaksOffersApi.createShopOffer(
                    businessId = business.id,
                    offerType = offerType,
                    title = title,
                    badgeText = badgeText,
                    description = description,
                    validUntil = validUntil,
                )
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            savingOffer = false,
                            message = if (offerType == "festival") "Festival special published!" else "Shop offer published!",
                        )
                    )
                }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            savingOffer = false,
                            error = err.message ?: "Could not publish offer. Make sure SQL update 005 is run.",
                        )
                    )
                }
            }
        }
    }

    fun toggleShopOffer(offerId: String, active: Boolean) {
        if (_uiState.value.owner.isCashierMode) return
        viewModelScope.launch {
            try {
                streaksOffersApi.toggleShopOfferActive(offerId, active)
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(owner = it.owner.copy(error = err.message ?: "Could not update offer."))
                }
            }
        }
    }

    fun deleteShopOffer(offerId: String) {
        if (_uiState.value.owner.isCashierMode) return
        viewModelScope.launch {
            try {
                streaksOffersApi.deleteShopOffer(offerId)
                _uiState.update { it.copy(owner = it.owner.copy(message = "Offer deleted.")) }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(owner = it.owner.copy(error = err.message ?: "Could not delete offer."))
                }
            }
        }
    }

    // ---- Owner-Only Cashier / Staff Management ----

    fun addShopCashier(email: String, displayName: String?) {
        if (_uiState.value.owner.isCashierMode) return
        val business = _uiState.value.owner.business ?: return
        val cleanEmail = email.trim()
        if (!isValidCashierEmail(cleanEmail)) {
            _uiState.update { it.copy(owner = it.owner.copy(error = "Enter a valid email address for the cashier.")) }
            return
        }
        _uiState.update { it.copy(owner = it.owner.copy(savingStaff = true, error = null, message = null)) }
        viewModelScope.launch {
            try {
                val added = staffApi.addShopCashier(business.id, cleanEmail, displayName)
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            savingStaff = false,
                            message = "${added.labelName} added as an active cashier.",
                        )
                    )
                }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            savingStaff = false,
                            error = err.message ?: "Could not add cashier. Make sure SQL migration 009 is run.",
                        )
                    )
                }
            }
        }
    }

    fun toggleShopCashier(userId: String, active: Boolean) {
        if (_uiState.value.owner.isCashierMode) return
        val business = _uiState.value.owner.business ?: return
        _uiState.update { it.copy(owner = it.owner.copy(savingStaff = true, error = null, message = null)) }
        viewModelScope.launch {
            try {
                staffApi.setShopCashierActive(business.id, userId, active)
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            savingStaff = false,
                            message = if (active) "Cashier activated." else "Cashier paused and access revoked.",
                        )
                    )
                }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            savingStaff = false,
                            error = err.message ?: "Could not update cashier status.",
                        )
                    )
                }
            }
        }
    }

    fun removeShopCashier(userId: String) {
        if (_uiState.value.owner.isCashierMode) return
        val business = _uiState.value.owner.business ?: return
        _uiState.update { it.copy(owner = it.owner.copy(savingStaff = true, error = null, message = null)) }
        viewModelScope.launch {
            try {
                staffApi.removeShopCashier(business.id, userId)
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            savingStaff = false,
                            message = "Cashier removed.",
                        )
                    )
                }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            savingStaff = false,
                            error = err.message ?: "Could not remove cashier.",
                        )
                    )
                }
            }
        }
    }

    // ---- Option 1: Rotating 60s Single-Use Customer QR Stamping ----

    fun requestFreshCustomerQrToken() {
        if (supabase.getCurrentSession() == null) return
        if (_uiState.value.customer.qrToken.loading) return
        _uiState.update {
            it.copy(
                customer = it.customer.copy(
                    qrToken = it.customer.qrToken.copy(loading = true, error = null),
                )
            )
        }
        viewModelScope.launch {
            try {
                val fresh = qrStampApi.generateCustomerQrToken()
                _uiState.update {
                    it.copy(
                        customer = it.customer.copy(
                            qrToken = CustomerQrUiState(
                                loading = false,
                                token = fresh,
                                generationId = it.customer.qrToken.generationId + 1,
                                error = null,
                            )
                        )
                    )
                }
            } catch (err: Exception) {
                val message = mapQrScanErrorMessage(err.message)
                _uiState.update {
                    it.copy(
                        customer = it.customer.copy(
                            qrToken = it.customer.qrToken.copy(
                                loading = false,
                                error = message,
                            )
                        )
                    )
                }
            }
        }
    }

    fun clearCustomerQrToken() {
        _uiState.update {
            it.copy(
                customer = it.customer.copy(qrToken = CustomerQrUiState())
            )
        }
    }

    fun resetQrScan() {
        _uiState.update { it.copy(owner = it.owner.copy(qrScan = QrScanUiState())) }
    }

    fun lookupCustomerByQr(token: String) {
        val business = _uiState.value.owner.business ?: run {
            _uiState.update {
                it.copy(owner = it.owner.copy(qrScan = QrScanUiState(error = "Register or load your shop before scanning.")))
            }
            return
        }
        _uiState.update {
            it.copy(owner = it.owner.copy(qrScan = QrScanUiState(lookingUp = true)))
        }
        viewModelScope.launch {
            try {
                val preview = qrStampApi.lookupCustomerQrToken(business.id, token)
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            qrScan = QrScanUiState(
                                lookingUp = false,
                                preview = preview,
                                idempotencyKey = "qr_${UUID.randomUUID()}",
                            )
                        )
                    )
                }
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            qrScan = QrScanUiState(
                                lookingUp = false,
                                error = mapQrScanErrorMessage(err.message),
                            )
                        )
                    )
                }
            }
        }
    }

    fun grantStampByQr(
        token: String,
        stampCount: Int,
        confirmedSpend: Double?,
        overrideCooldown: Boolean,
    ) {
        val business = _uiState.value.owner.business ?: return
        val currentScan = _uiState.value.owner.qrScan
        if (currentScan.granting) return
        val key = currentScan.idempotencyKey ?: "qr_${UUID.randomUUID()}"
        val safeOverride = overrideCooldown && !_uiState.value.owner.isCashierMode

        _uiState.update {
            it.copy(
                owner = it.owner.copy(
                    qrScan = currentScan.copy(granting = true, idempotencyKey = key, error = null),
                )
            )
        }
        viewModelScope.launch {
            try {
                val result = qrStampApi.grantStampByQrToken(
                    businessId = business.id,
                    token = token,
                    stampCount = stampCount,
                    confirmedSpend = confirmedSpend,
                    idempotencyKey = key,
                    overrideCooldown = safeOverride,
                )
                val referralNote = when {
                    result.referralStatus == "rewarded" || result.referralBonusAwarded -> " Referrer earned +1 bonus stamp!"
                    result.referralStatus == "capped" -> " Referral capped (4/month limit reached)."
                    else -> ""
                }
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            qrScan = QrScanUiState(lastResult = result),
                            message = if (result.rewardUnlocked) {
                                "Reward unlocked via QR scan!$referralNote"
                            } else {
                                "Granted +${result.stampsGranted} stamp(s) via QR (${result.stampCount}/${result.threshold}).$referralNote"
                            },
                        )
                    )
                }
                refreshOwnerData()
            } catch (err: Exception) {
                val friendly = mapQrScanErrorMessage(err.message)
                val isTokenInvalid = friendly.startsWith("QR expired") ||
                    friendly.startsWith("QR already used") ||
                    friendly.startsWith("Invalid QR")
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            qrScan = if (isTokenInvalid) {
                                QrScanUiState(error = friendly)
                            } else {
                                currentScan.copy(granting = false, error = friendly)
                            }
                        )
                    )
                }
            }
        }
    }

    fun clearOwnerMessages() {
        _uiState.update { it.copy(owner = it.owner.copy(error = null, message = null)) }
    }
}
