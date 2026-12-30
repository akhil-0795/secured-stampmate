package com.example.data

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
    val createdAt: String = "",
)

data class LoyaltyProgramRow(
    val id: String,
    val version: Int,
    val title: String,
    val ruleType: String,
    val threshold: Int,
    val rewardTitle: String,
    val isActive: Boolean,
    val createdAt: String,
)
