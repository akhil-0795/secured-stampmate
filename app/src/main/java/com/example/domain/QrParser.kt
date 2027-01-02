package com.example.domain

const val QR_TOKEN_TTL_SECONDS = 60

/**
 * A shop QR code only says WHICH shop it is: stampmate://shop/<uuid>
 * It is public and is never proof of a purchase.
 */
private val SHOP_QR_REGEX = Regex(
    "^stampmate://shop/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})$",
    RegexOption.IGNORE_CASE,
)

fun parseShopQr(data: String): String? {
    val match = SHOP_QR_REGEX.matchEntire(data.trim()) ?: return null
    return match.groupValues[1].lowercase()
}

/**
 * Legacy static customer QR code format (stampmate://customer/<uuid>).
 * Kept for backwards compatibility with preview mode and detecting old screenshots.
 */
private val CUSTOMER_QR_REGEX = Regex(
    "^stampmate://customer/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})$",
    RegexOption.IGNORE_CASE,
)

fun parseCustomerQr(data: String): String? {
    val match = CUSTOMER_QR_REGEX.matchEntire(data.trim()) ?: return null
    return match.groupValues[1].lowercase()
}

fun buildCustomerQrUri(userId: String): String =
    "stampmate://customer/${userId.trim().lowercase()}"

/**
 * Rotating single-use customer QR token format (stampmate://qr/<hex-token>).
 * Contains zero personal data and expires after 60 seconds on the server.
 */
private val ROTATING_QR_REGEX = Regex(
    "^stampmate://qr/([0-9a-f]{24,128})$",
    RegexOption.IGNORE_CASE,
)

fun parseRotatingCustomerQr(data: String): String? {
    val match = ROTATING_QR_REGEX.matchEntire(data.trim()) ?: return null
    return match.groupValues[1].lowercase()
}

fun buildRotatingCustomerQrUri(token: String): String =
    "stampmate://qr/${token.trim().lowercase()}"

/** True when a scan matches the deprecated static customer QR format. */
fun isLegacyStaticCustomerQr(data: String): Boolean =
    parseCustomerQr(data) != null

/** Formats the customer-facing live countdown caption below the rotating QR code. */
fun formatQrCountdownText(secondsRemaining: Int): String = when {
    secondsRemaining <= 0 -> "Refreshing QR..."
    else -> "Refreshes in ${secondsRemaining}s \u2022 Screenshots won't work"
}

/**
 * Pure lifecycle decision helper deciding whether the Customer QR screen should
 * request a fresh server token right now. Never relies on the phone's wall clock.
 */
fun shouldRefreshQrToken(
    isScreenActive: Boolean,
    isPreview: Boolean,
    isLoading: Boolean,
    hasToken: Boolean,
    remainingSeconds: Int,
): Boolean {
    if (!isScreenActive || isPreview || isLoading) return false
    return !hasToken || remainingSeconds <= 0
}

/**
 * Maps Supabase RPC errors from rotating QR validation/stamping into clear,
 * friendly messages for owners and cashiers at the counter.
 */
fun mapQrScanErrorMessage(rawMessage: String?): String {
    val trimmed = rawMessage?.trim().orEmpty()
    val lower = trimmed.lowercase()
    return when {
        lower.contains("already used") -> "QR already used \u2014 ask customer to refresh."
        lower.contains("expired") -> "QR expired \u2014 ask customer to refresh."
        lower.contains("static") -> "Old static QR \u2014 ask customer to open their live StampMate QR."
        lower.contains("invalid qr") || lower.contains("token not found") ->
            "Invalid QR code \u2014 ask customer to refresh."
        lower.contains("own qr") || lower.contains("to yourself") ->
            "You cannot scan your own QR code to grant stamps."
        lower.contains("cooldown") || lower.contains("max 1 stamp") -> trimmed
        lower.contains("could not find the function") || lower.contains("schema cache") ->
            "Rotating QR requires SQL migration 014 in Supabase."
        trimmed.isNotBlank() -> trimmed
        else -> "Could not verify QR code \u2014 ask customer to refresh."
    }
}
