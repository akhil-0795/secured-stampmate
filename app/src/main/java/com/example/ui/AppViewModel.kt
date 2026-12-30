package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BusinessInfo
import com.example.data.CustomerPreferences
import com.example.data.CustomerSummary
import com.example.data.HistoryEvent
import com.example.data.LoyaltyCardSummary
import com.example.data.LoyaltyProgramRow
import com.example.data.NotificationItem
import com.example.data.OwnerDashboardStats
import com.example.data.RewardRow
import com.example.data.ShopWithOffer
import com.example.data.StampRequestRow
import com.example.data.SupabaseClient
import com.example.data.SupabaseLoyaltyApi
import com.example.data.UserSession
import com.example.domain.AuthErrors
import com.example.domain.AuthFields
import com.example.domain.AuthMode
import com.example.domain.Role
import com.example.domain.formatOfferTitle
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
    val error: String? = null,
) {
    val unreadNotificationsCount: Int get() = notifications.count { it.isUnread }
}

data class OwnerUiState(
    val loading: Boolean = false,
    val saving: Boolean = false,
    val sendingReminders: Boolean = false,
    val processingId: String? = null,
    val business: BusinessInfo? = null,
    val programs: List<LoyaltyProgramRow> = emptyList(),
    val pendingRequests: List<StampRequestRow> = emptyList(),
    val unlockedRewards: List<RewardRow> = emptyList(),
    val customers: List<CustomerSummary> = emptyList(),
    val stats: OwnerDashboardStats = OwnerDashboardStats(),
    val error: String? = null,
    val message: String? = null,
)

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
    private val localNotifications = LocalNotificationHelper(application.applicationContext)

    private val _uiState = MutableStateFlow(
        AppUiState(session = supabase.getCurrentSession())
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    fun enterPreview(role: Role) {
        _uiState.update { it.copy(activeRole = role, auth = AuthUiState()) }
        if (role == Role.OWNER) refreshOwnerData() else refreshCustomerData()
    }

    fun leaveRole() {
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
        refreshCustomerCards()
        refreshCustomerHistory()
        refreshCustomerPreferences()
        refreshNotifications()
    }

    fun refreshShops() {
        if (!supabase.isConfigured) return
        _uiState.update { it.copy(customer = it.customer.copy(loadingShops = true, error = null)) }
        viewModelScope.launch {
            try {
                val shops = loyaltyApi.getParticipatingShops()
                _uiState.update { it.copy(customer = it.customer.copy(loadingShops = false, shops = shops)) }
            } catch (err: Exception) {
                _uiState.update { it.copy(customer = it.customer.copy(loadingShops = false, error = err.message)) }
            }
        }
    }

    fun refreshCustomerCards() {
        val currentSession = supabase.getCurrentSession() ?: return
        _uiState.update {
            it.copy(session = currentSession, customer = it.customer.copy(loadingCards = true, error = null))
        }
        viewModelScope.launch {
            try {
                val cards = loyaltyApi.getCustomerCards()
                _uiState.update { it.copy(customer = it.customer.copy(loadingCards = false, cards = cards)) }
            } catch (err: Exception) {
                _uiState.update { it.copy(customer = it.customer.copy(loadingCards = false, error = err.message)) }
            }
        }
    }

    fun refreshCustomerHistory() {
        if (supabase.getCurrentSession() == null) return
        _uiState.update { it.copy(customer = it.customer.copy(loadingHistory = true)) }
        viewModelScope.launch {
            try {
                val history = loyaltyApi.getCustomerHistory()
                _uiState.update { it.copy(customer = it.customer.copy(loadingHistory = false, history = history)) }
            } catch (err: Exception) {
                _uiState.update { it.copy(customer = it.customer.copy(loadingHistory = false, error = err.message)) }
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

        _uiState.update {
            it.copy(customer = it.customer.copy(submittingScan = true, scanMessage = null, scanError = null))
        }
        val idempotencyKey = UUID.randomUUID().toString()
        viewModelScope.launch {
            try {
                val res = loyaltyApi.createStampRequest(businessId, idempotencyKey)
                val msg = if (res.duplicate) {
                    "This stamp request was already sent and is ${res.status}."
                } else {
                    "Stamp request sent to ${res.businessName}! Show your purchase to the owner for approval."
                }
                _uiState.update {
                    it.copy(customer = it.customer.copy(submittingScan = false, scanMessage = msg))
                }
                refreshCustomerCards()
                refreshCustomerHistory()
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

    fun refreshNotifications() {
        if (supabase.getCurrentSession() == null) return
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

    // ---- Owner Phase 2 & 3 ----

    fun refreshOwnerData() {
        val currentSession = supabase.getCurrentSession()
        if (currentSession == null) {
            _uiState.update { it.copy(session = null, owner = OwnerUiState()) }
            return
        }
        _uiState.update { it.copy(session = currentSession, owner = it.owner.copy(loading = true, error = null)) }

        viewModelScope.launch {
            try {
                val business = supabase.getMyBusinesses().firstOrNull()
                if (business == null) {
                    _uiState.update {
                        it.copy(owner = it.owner.copy(loading = false, business = null, programs = emptyList()))
                    }
                    return@launch
                }
                val programs = supabase.getBusinessPrograms(business.id)
                val requests = loyaltyApi.getOwnerRequests(business.id)
                val unlocked = loyaltyApi.getOwnerUnlockedRewards(business.id)
                val (customers, stats) = loyaltyApi.getOwnerCustomersAndStats(
                    businessId = business.id,
                    inactiveReminderDays = business.inactiveReminderDays,
                )
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            loading = false,
                            business = business,
                            programs = programs,
                            pendingRequests = requests,
                            unlockedRewards = unlocked,
                            customers = customers,
                            stats = stats,
                        )
                    )
                }
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(owner = it.owner.copy(loading = false, error = err.message ?: "Could not load business data."))
                }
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

    fun approveRequest(requestId: String, confirmedSpend: Double? = null) {
        _uiState.update { it.copy(owner = it.owner.copy(processingId = requestId, error = null, message = null)) }
        viewModelScope.launch {
            try {
                val res = loyaltyApi.approveStampRequest(requestId, confirmedSpend)
                val msg = if (res.rewardUnlocked) {
                    "Approved! Reward unlocked (${res.stampCount}/${res.threshold})."
                } else {
                    "Approved! Customer now has ${res.stampCount}/${res.threshold} stamps."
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

    fun redeemReward(rewardId: String) {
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

    fun sendInactiveReminders(inactiveDays: Int) {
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

    fun clearOwnerMessages() {
        _uiState.update { it.copy(owner = it.owner.copy(error = null, message = null)) }
    }
}
