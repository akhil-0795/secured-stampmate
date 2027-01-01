package com.example.domain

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
 * A customer QR code only carries the opaque account UUID:
 * stampmate://customer/<uuid>
 * It contains no email, name, phone number, or credentials.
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

