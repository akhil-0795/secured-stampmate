package com.example.domain

data class WalletCardItem(
    val id: String,
    val shopName: String,
    val stampCount: Int,
    val threshold: Int,
    val rewardTitle: String,
    val isRewardReady: Boolean,
)

data class CustomerWalletSummary(
    val totalStamps: Int,
    val activeCardsCount: Int,
    val rewardsReadyCount: Int,
    val redeemedCount: Int,
    val items: List<WalletCardItem>,
)

data class WalletCardInput(
    val id: String,
    val shopName: String,
    val stampCount: Int,
    val threshold: Int,
    val rewardTitle: String,
    val status: String,
    val hasUnlockedReward: Boolean,
)

fun buildCustomerWalletSummary(cards: List<WalletCardInput>): CustomerWalletSummary {
    val active = cards.filter { it.status != "completed" }
    val completed = cards.filter { it.status == "completed" }

    val totalStamps = cards.sumOf { it.stampCount.coerceAtLeast(0) }
    val rewardsReady = active.count { it.hasUnlockedReward || it.status == "reward_unlocked" }

    val items = active
        .sortedWith(
            compareByDescending<WalletCardInput> { it.hasUnlockedReward || it.status == "reward_unlocked" }
                .thenByDescending { it.stampCount.coerceAtLeast(0) }
                .thenBy { it.shopName.lowercase() },
        )
        .map { card ->
            WalletCardItem(
                id = card.id,
                shopName = card.shopName,
                stampCount = card.stampCount.coerceAtLeast(0),
                threshold = card.threshold.coerceAtLeast(1),
                rewardTitle = card.rewardTitle,
                isRewardReady = card.hasUnlockedReward || card.status == "reward_unlocked",
            )
        }

    return CustomerWalletSummary(
        totalStamps = totalStamps,
        activeCardsCount = active.size,
        rewardsReadyCount = rewardsReady,
        redeemedCount = completed.size,
        items = items,
    )
}
