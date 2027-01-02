package com.example.data

import com.example.domain.DailyActivityPoint

val BUSINESS_CATEGORIES = listOf(
    "Tea stall",
    "Restaurant",
    "Cafe",
    "Hotel",
    "Bakery",
    "Juice shop",
    "Sweet shop",
    "Retail store",
    "Other",
)

data class UserSession(
    val accessToken: String,
    val userId: String,
    val email: String,
    val refreshToken: String = "",
) {
    override fun toString(): String = "UserSession(userId=$userId, email=$email, accessToken=***, refreshToken=***)"
}

data class SignUpResult(
    val session: UserSession?,
)

data class BusinessInfo(
    val id: String,
    val name: String,
    val description: String? = null,
    val address: String? = null,
    val category: String = "Cafe",
    val phone: String? = null,
    val operatingHours: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val inactiveReminderDays: Int = 15,
    val requestCooldownMinutes: Int = 15,
    val referralBonusEnabled: Boolean = true,
    val createdAt: String = "",
)

data class LoyaltyProgramRow(
    val id: String,
    val businessId: String = "",
    val version: Int,
    val title: String,
    val ruleType: String,
    val threshold: Int,
    val minSpendAmount: Double? = null,
    val rewardTitle: String,
    val isActive: Boolean,
    val createdAt: String,
)

data class ShopWithOffer(
    val business: BusinessInfo,
    val activeOffer: LoyaltyProgramRow?,
)

data class LoyaltyCardSummary(
    val id: String,
    val businessId: String,
    val businessName: String,
    val cycleNumber: Int,
    val stampCount: Int,
    val threshold: Int,
    val rewardTitle: String,
    val status: String,
    val hasPendingRequest: Boolean = false,
    val unlockedRewardId: String? = null,
    val createdAt: String = "",
)

data class StampRequestRow(
    val id: String,
    val businessId: String,
    val businessName: String = "",
    val loyaltyCardId: String,
    val customerId: String,
    val customerName: String = "Customer",
    val customerEmail: String = "",
    val status: String,
    val confirmedSpend: Double? = null,
    val rejectionReason: String? = null,
    val ruleType: String = "stamps",
    val minSpendAmount: Double? = null,
    val expiresAt: String = "",
    val createdAt: String = "",
)

data class RewardRow(
    val id: String,
    val businessId: String,
    val businessName: String = "",
    val loyaltyCardId: String,
    val customerId: String,
    val customerName: String = "Customer",
    val rewardTitle: String,
    val status: String,
    val unlockedAt: String = "",
    val redeemedAt: String? = null,
)

data class StampTransactionRow(
    val id: String,
    val businessId: String,
    val businessName: String = "",
    val loyaltyCardId: String,
    val customerId: String,
    val entryType: String,
    val delta: Int,
    val reason: String? = null,
    val createdAt: String = "",
)

data class RecentApprovalRow(
    val transactionId: String,
    val businessId: String,
    val loyaltyCardId: String,
    val customerId: String,
    val customerName: String = "Customer",
    val customerEmail: String = "",
    val stampsGranted: Int = 1,
    val isReversed: Boolean = false,
    val cardCompleted: Boolean = false,
    val createdAt: String = "",
)

data class HistoryEvent(
    val id: String,
    val businessName: String,
    val title: String,
    val subtitle: String,
    val status: String,
    val timestamp: String,
)

data class CustomerSummary(
    val customerId: String,
    val name: String,
    val email: String,
    val activeStamps: Int,
    val activeThreshold: Int,
    val completedCycles: Int,
    val totalApprovedStamps: Int,
    val unlockedRewards: Int,
    val lastActivity: String,
)

data class OwnerDashboardStats(
    val registeredCustomers: Int = 0,
    val activeCustomers: Int = 0,
    val repeatCustomers: Int = 0,
    val inactiveCustomers: Int = 0,
    val approvedStamps: Int = 0,
    val pendingRequests: Int = 0,
    val rewardsUnlocked: Int = 0,
    val rewardsRedeemed: Int = 0,
    val inactiveThresholdDays: Int = 15,
    val dailyActivity: List<DailyActivityPoint> = emptyList(),
)

data class CreateRequestResult(
    val requestId: String,
    val status: String,
    val duplicate: Boolean,
    val businessName: String,
    val expiresAt: String,
)

data class ApproveRequestResult(
    val requestId: String,
    val stampCount: Int,
    val threshold: Int,
    val rewardUnlocked: Boolean,
    val stampsGranted: Int = 1,
    val referralBonusAwarded: Boolean = false,
    val referralStatus: String = "none",
)

data class CustomerPreferences(
    val pushEnabled: Boolean = true,
    val nearbyRemindersEnabled: Boolean = false,
    val inactiveRemindersEnabled: Boolean = true,
)

data class NotificationItem(
    val id: String,
    val businessId: String? = null,
    val businessName: String? = null,
    val category: String = "general",
    val title: String,
    val body: String,
    val readAt: String? = null,
    val createdAt: String = "",
) {
    val isUnread: Boolean get() = readAt.isNullOrBlank()
}

data class ReminderResult(
    val sent: Int,
    val skipped: Int,
    val inactiveDays: Int,
)

data class CustomerStreakRow(
    val id: String,
    val businessId: String,
    val businessName: String = "Shop",
    val customerId: String,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val restorableStreak: Int = 0,
    val freeRestoresRemaining: Int = 3,
    val lastApprovedAt: String? = null,
    val hasPendingRequest: Boolean = false,
    val serverActiveStreak: Int? = null,
    val serverRestorableStreak: Int? = null,
    val serverIsExpired: Boolean? = null,
    val serverRemainingSeconds: Int? = null,
    val fetchedAtMillis: Long? = null,
)

data class StreakRequestRow(
    val id: String,
    val businessId: String,
    val customerId: String,
    val customerName: String = "Customer",
    val customerEmail: String = "",
    val status: String = "pending",
    val createdAt: String = "",
)

data class ShopOfferRow(
    val id: String,
    val businessId: String,
    val businessName: String = "Shop",
    val offerType: String = "offer", // "offer" | "festival"
    val title: String,
    val badgeText: String? = null,
    val description: String? = null,
    val validUntil: String? = null,
    val isActive: Boolean = true,
    val createdAt: String = "",
) {
    val isFestival: Boolean get() = offerType == "festival"
}

data class ShopMembership(
    val businessId: String,
    val businessName: String,
    val role: String, // "owner" | "cashier" | "staff"
    val isActive: Boolean = true,
    val displayName: String? = null,
    val createdAt: String = "",
)

data class ShopStaffMember(
    val id: String,
    val businessId: String,
    val userId: String,
    val email: String,
    val fullName: String,
    val displayName: String? = null,
    val role: String = "cashier",
    val isActive: Boolean = true,
    val createdAt: String = "",
) {
    val labelName: String
        get() = displayName?.takeIf { it.isNotBlank() }
            ?: fullName.takeIf { it.isNotBlank() }
            ?: email.substringBefore("@").ifBlank { "Cashier" }
}

data class CustomerQrToken(
    val token: String,
    val qrPayload: String,
    val expiresAt: String = "",
    val serverNow: String = "",
    val ttlSeconds: Int = 60,
)

data class QrCustomerPreview(
    val customerId: String,
    val customerName: String,
    val maskedEmail: String = "",
    val businessId: String,
    val businessName: String = "",
    val hasActiveProgram: Boolean = true,
    val ruleType: String = "stamps",
    val minSpendAmount: Double? = null,
    val stampCount: Int = 0,
    val threshold: Int = 1,
    val rewardTitle: String = "",
    val cardStatus: String = "new",
    val rewardUnlocked: Boolean = false,
    val cooldownMinutes: Int = 15,
    val cooldownRemainingSeconds: Int = 0,
    val inCooldown: Boolean = false,
    val callerIsOwner: Boolean = false,
    val qrToken: String? = null,
    val tokenExpiresInSeconds: Int = 60,
)

data class QrStampResult(
    val requestId: String,
    val transactionId: String = "",
    val stampsGranted: Int = 1,
    val stampCount: Int = 0,
    val threshold: Int = 1,
    val rewardUnlocked: Boolean = false,
    val rewardTitle: String = "",
    val currentStreak: Int = 1,
    val oneStampAway: Boolean = false,
    val cooldownOverridden: Boolean = false,
    val referralBonusAwarded: Boolean = false,
    val referralStatus: String = "none",
    val duplicate: Boolean = false,
)

data class ReferralSummary(
    val referralCode: String = "",
    val businessId: String? = null,
    val businessName: String = "",
    val shopReferralsEnabled: Boolean = true,
    val monthlyCap: Int = 4,
    val monthlyRewardedCount: Int = 0,
    val pendingCount: Int = 0,
    val rewardedCount: Int = 0,
    val cappedCount: Int = 0,
    val bonusStampsEarned: Int = 0,
    val hasAppliedCode: Boolean = false,
    val appliedCode: String? = null,
    val appliedStatus: String? = null,
    val appliedRewardedAt: String? = null,
    val hasCompletedFirstStamp: Boolean = false,
    val canApplyCode: Boolean = false,
)

