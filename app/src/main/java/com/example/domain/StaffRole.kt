package com.example.domain

enum class StaffAccessMode {
    OWNER,
    CASHIER,
    NONE,
}

data class StaffMembershipCandidate(
    val businessId: String,
    val businessName: String,
    val role: String,
    val isActive: Boolean,
)

data class ResolvedStaffAccess(
    val mode: StaffAccessMode,
    val membership: StaffMembershipCandidate? = null,
)

private val CASHIER_EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

/**
 * Resolves the effective shop access mode from server-returned memberships.
 * Active owner membership always takes precedence over cashier/staff roles.
 * Inactive memberships grant no access.
 */
fun resolveStaffAccess(memberships: List<StaffMembershipCandidate>): ResolvedStaffAccess {
    val active = memberships.filter { it.isActive }
    val owner = active.firstOrNull { it.role.equals("owner", ignoreCase = true) }
    if (owner != null) {
        return ResolvedStaffAccess(mode = StaffAccessMode.OWNER, membership = owner)
    }
    val cashier = active.firstOrNull {
        it.role.equals("cashier", ignoreCase = true) || it.role.equals("staff", ignoreCase = true)
    }
    if (cashier != null) {
        return ResolvedStaffAccess(mode = StaffAccessMode.CASHIER, membership = cashier)
    }
    return ResolvedStaffAccess(mode = StaffAccessMode.NONE, membership = null)
}

fun isValidCashierEmail(email: String): Boolean = CASHIER_EMAIL_REGEX.matches(email.trim())
