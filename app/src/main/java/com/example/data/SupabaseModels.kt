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
) {
    override fun toString(): String = "UserSession(userId=$userId, email=$email, accessToken=***)"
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
