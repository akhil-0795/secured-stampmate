package com.example.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.domain.FREE_STREAK_RESTORES_TOTAL
import com.example.domain.MAX_THRESHOLD
import com.example.domain.MIN_THRESHOLD
import com.example.domain.MONTHLY_REFERRAL_CAP
import com.example.domain.PAID_RESTORE_PRICE_LABEL
import com.example.domain.QR_TOKEN_TTL_SECONDS

enum class HelpRole(
    val badgeLabel: String,
    val title: String,
    val subtitle: String,
) {
    CUSTOMER(
        badgeLabel = "Customer Guide",
        title = "How StampMate works",
        subtitle = "Collect stamps, keep your streak burning, and unlock free rewards at participating shops.",
    ),
    OWNER(
        badgeLabel = "Shop Owner Guide",
        title = "Running your shop",
        subtitle = "Approve visits fast, reward regulars, configure cooldowns, and manage counter staff.",
    ),
    CASHIER(
        badgeLabel = "Cashier Guide",
        title = "Counter Mode guide",
        subtitle = "Scan live customer QR codes and handle pending stamp or streak requests at the counter.",
    ),
}

data class HelpStep(
    val number: Int,
    val icon: ImageVector,
    val title: String,
    val description: String,
    val highlightTag: String? = null,
)

data class HelpRulePill(
    val label: String,
    val value: String,
)

data class HelpFaqItem(
    val question: String,
    val answer: String,
)

data class HelpGuideData(
    val role: HelpRole,
    val steps: List<HelpStep>,
    val keyRules: List<HelpRulePill>,
    val faqs: List<HelpFaqItem>,
)

fun buildHelpGuide(role: HelpRole): HelpGuideData = when (role) {
    HelpRole.CUSTOMER -> HelpGuideData(
        role = role,
        steps = listOf(
            HelpStep(
                number = 1,
                icon = Icons.Filled.QrCode2,
                title = "Show your live QR at the counter",
                description = "Tap \"Tap to Scan QR\" on My cards or the floating \"Show QR\" button. Your code rotates every ${QR_TOKEN_TTL_SECONDS} seconds and works once so screenshots cannot be reused.",
                highlightTag = "${QR_TOKEN_TTL_SECONDS}s rotating QR",
            ),
            HelpStep(
                number = 2,
                icon = Icons.Filled.QrCodeScanner,
                title = "Or scan the shop's counter QR",
                description = "Open the Scan tab and point your camera at a shop's printed StampMate QR code. This sends a stamp request for the shop owner or cashier to approve.",
                highlightTag = "Scan tab",
            ),
            HelpStep(
                number = 3,
                icon = Icons.Filled.AccountBalanceWallet,
                title = "Track your wallet and cards",
                description = "My Stamp Wallet always shows your total stamps, active cards, unlocked rewards, active streak, and redeemed count—even when you start at 0. Completed cards start a new Cycle #.",
                highlightTag = "My cards",
            ),
            HelpStep(
                number = 4,
                icon = Icons.Filled.LocalFireDepartment,
                title = "Keep your daily streak burning",
                description = "Every approved stamp starts or extends your streak automatically. Visit again within 24 hours to stay lit. You can also send a streak check-in request from the streak card or floating fire badge.",
                highlightTag = "24h window",
            ),
            HelpStep(
                number = 5,
                icon = Icons.Filled.CardGiftcard,
                title = "Redeem unlocked rewards",
                description = "When a card hits its target stamps, it turns green with \"Reward unlocked\". Show the card at the counter so the shop owner can confirm redemption and start your next cycle.",
                highlightTag = "Rewards",
            ),
            HelpStep(
                number = 6,
                icon = Icons.Filled.GroupAdd,
                title = "Invite friends for bonus stamps",
                description = "Open Profile → Invite a Friend to copy or share your 8-character code (or use Share via Gmail). You earn +1 bonus stamp after your friend's first approved stamp, up to $MONTHLY_REFERRAL_CAP per month.",
                highlightTag = "Max $MONTHLY_REFERRAL_CAP/mo",
            ),
            HelpStep(
                number = 7,
                icon = Icons.Filled.Storefront,
                title = "Discover shops & offers",
                description = "Use the Shops tab to browse Exclusive Offers and festival specials, search by name or category, or tap \"Sort by nearby\" using approximate location.",
                highlightTag = "Shops tab",
            ),
        ),
        keyRules = listOf(
            HelpRulePill("QR refresh", "${QR_TOKEN_TTL_SECONDS}s"),
            HelpRulePill("Streak window", "24 hours"),
            HelpRulePill("Free restores", "$FREE_STREAK_RESTORES_TOTAL total"),
            HelpRulePill("After free", PAID_RESTORE_PRICE_LABEL),
            HelpRulePill("Referral cap", "$MONTHLY_REFERRAL_CAP / month"),
            HelpRulePill("Reminders", "Max 1 / 7 days"),
        ),
        faqs = listOf(
            HelpFaqItem(
                question = "Why does my QR code refresh every ${QR_TOKEN_TTL_SECONDS} seconds?",
                answer = "Each code is single-use and expires after ${QR_TOKEN_TTL_SECONDS} seconds so old screenshots cannot be scanned again. The timer pauses when you leave the app and refreshes automatically when you return.",
            ),
            HelpFaqItem(
                question = "What happens if I miss the 24-hour streak window?",
                answer = "Your active streak drops to 0 based on the server clock. You get $FREE_STREAK_RESTORES_TOTAL free streak restorations per shop. After all $FREE_STREAK_RESTORES_TOTAL free restores are used, a $PAID_RESTORE_PRICE_LABEL paid restore notice appears—online checkout is not connected yet, so you are not charged and can start a fresh streak anytime.",
            ),
            HelpFaqItem(
                question = "Why can't I enter a friend's referral code?",
                answer = "Referral codes can only be applied before your first approved stamp at that shop. Self-referrals and duplicate codes are blocked, and shops can pause their referral bonus at any time.",
            ),
            HelpFaqItem(
                question = "How do I change notification or location settings?",
                answer = "Open Profile → Notifications & permissions to toggle Stamp & reward alerts, Nearby shop discovery, and Inactive-visit reminders. Shops only send inactive reminders at most once every 7 days.",
            ),
        ),
    )

    HelpRole.OWNER -> HelpGuideData(
        role = role,
        steps = listOf(
            HelpStep(
                number = 1,
                icon = Icons.Filled.Storefront,
                title = "Set up your shop & counter QR",
                description = "In Profile, register or edit your business details, save your approximate shop location for nearby discovery, and share or print your Shop QR Code so customers can request stamps.",
                highlightTag = "Profile tab",
            ),
            HelpStep(
                number = 2,
                icon = Icons.Filled.WorkspacePremium,
                title = "Create your loyalty offer",
                description = "In Loyalty, pick \"Per purchase\" or \"Spend-based (₹)\", set $MIN_THRESHOLD–$MAX_THRESHOLD stamps needed for the reward, and save. You can preview the live stamp card before publishing.",
                highlightTag = "$MIN_THRESHOLD–$MAX_THRESHOLD stamps",
            ),
            HelpStep(
                number = 3,
                icon = Icons.Filled.QrCodeScanner,
                title = "Scan customer QR to stamp instantly",
                description = "Tap the floating \"Scan QR\" button or \"Scan customer QR to stamp\". Point at the customer's live rotating QR, confirm spend if needed, pick +1, +2, or +3 stamps, and tap Grant.",
                highlightTag = "+1 to +3 / scan",
            ),
            HelpStep(
                number = 4,
                icon = Icons.Filled.Notifications,
                title = "Verify pending requests & redemptions",
                description = "In Requests, approve pending stamp requests (+1 to +10 batch stamps) or reject them, handle streak check-in requests, and tap \"Confirm redemption\" when a customer claims an unlocked reward.",
                highlightTag = "Requests tab",
            ),
            HelpStep(
                number = 5,
                icon = Icons.Filled.Undo,
                title = "Undo mistaken stamp approvals",
                description = "Under \"Recent approved stamps\" in Requests, tap Undo and enter a reason (at least 3 characters). This keeps an audit record, notifies the customer, and reverts an unredeemed reward if that approval unlocked it.",
                highlightTag = "Owner only",
            ),
            HelpStep(
                number = 6,
                icon = Icons.Filled.Schedule,
                title = "Tune cooldowns, referrals & offers",
                description = "In Loyalty, set Request cooldown (No cooldown, 15 minutes, or Max 1 per day), toggle Referral Bonus (+1 to referrer after a friend's first paid stamp, max $MONTHLY_REFERRAL_CAP/month), and publish shop offers or festival specials.",
                highlightTag = "Loyalty tab",
            ),
            HelpStep(
                number = 7,
                icon = Icons.Filled.Badge,
                title = "Add & manage counter cashiers",
                description = "In Profile → Staff & Cashiers, add helpers using their existing StampMate email. You can pause/reactivate their toggle or remove access anytime.",
                highlightTag = "Staff access",
            ),
            HelpStep(
                number = 8,
                icon = Icons.Filled.BarChart,
                title = "Monitor dashboard & re-engage inactive regulars",
                description = "Check Dashboard for Today at a glance, 7-day stamps, and retention breakdown. In Customers, tap \"Send reminder to inactive customers\" based on your 1–180 day threshold.",
                highlightTag = "Customers tab",
            ),
        ),
        keyRules = listOf(
            HelpRulePill("Card target", "$MIN_THRESHOLD–$MAX_THRESHOLD stamps"),
            HelpRulePill("QR grant", "+1 to +3"),
            HelpRulePill("Request batch", "+1 to +10"),
            HelpRulePill("Cooldown", "0 / 15m / 1d"),
            HelpRulePill("Referral cap", "$MONTHLY_REFERRAL_CAP / month"),
            HelpRulePill("Inactive days", "1–180 days"),
        ),
        faqs = listOf(
            HelpFaqItem(
                question = "Can I override an active customer cooldown?",
                answer = "Yes—only the shop owner can override a cooldown from the Scan customer QR preview screen for a separate verified purchase. Every override is recorded in the audit log; cashiers cannot override cooldowns.",
            ),
            HelpFaqItem(
                question = "What can cashiers access in Cashier Mode?",
                answer = "Active cashiers can only scan live customer QR codes and approve or reject pending stamp and streak requests. They cannot redeem rewards, undo approvals, edit offers/cooldowns/referrals, view analytics, or manage staff.",
            ),
            HelpFaqItem(
                question = "How do inactive-customer reminders avoid spam?",
                answer = "You pick the inactive threshold (1–180 days) in Profile → Location & reminder settings. When you send reminders from the Customers tab, anyone who opted out or was already reminded within 7 days is automatically skipped.",
            ),
            HelpFaqItem(
                question = "How does the Referral Bonus limit work?",
                answer = "When enabled in Loyalty, only the referrer receives +1 bonus stamp after an invited friend completes their first real paid stamp. The server blocks self-referrals, duplicate codes, and caps each referrer at $MONTHLY_REFERRAL_CAP bonus stamps per month.",
            ),
            HelpFaqItem(
                question = "Why does an old customer QR code get rejected?",
                answer = "Only live rotating QR codes (refreshing every ${QR_TOKEN_TTL_SECONDS} seconds) are accepted. Ask the customer to tap \"Show QR for Stamp\" in their app to display a fresh code.",
            ),
        ),
    )

    HelpRole.CASHIER -> HelpGuideData(
        role = role,
        steps = listOf(
            HelpStep(
                number = 1,
                icon = Icons.Filled.QrCodeScanner,
                title = "Scan a customer's live QR code",
                description = "Tap \"Scan QR\" (bottom right) or \"Scan customer QR to stamp\". Point the camera at the customer's rotating StampMate QR code—no photos are saved.",
                highlightTag = "Fastest flow",
            ),
            HelpStep(
                number = 2,
                icon = Icons.Filled.VerifiedUser,
                title = "Verify purchase & grant stamps",
                description = "Review the customer's current stamp progress. For spend-based programs, enter the bill amount first. Pick +1, +2, or +3 stamps and tap Grant.",
                highlightTag = "+1 to +3 / scan",
            ),
            HelpStep(
                number = 3,
                icon = Icons.Filled.Notifications,
                title = "Approve or reject pending requests",
                description = "On the Cashier Mode screen, handle incoming stamp requests by selecting +1 to +10 stamps and tapping Approve, or tap Reject if the purchase is invalid.",
                highlightTag = "+1 to +10 batch",
            ),
            HelpStep(
                number = 4,
                icon = Icons.Filled.LocalFireDepartment,
                title = "Process streak check-in requests",
                description = "When a customer submits a daily streak check-in, tap \"Approve streak (+1)\" to extend their streak or \"Reject\" if needed.",
                highlightTag = "Streak requests",
            ),
        ),
        keyRules = listOf(
            HelpRulePill("QR grant", "+1 to +3"),
            HelpRulePill("Request batch", "+1 to +10"),
            HelpRulePill("QR expiry", "${QR_TOKEN_TTL_SECONDS}s live only"),
            HelpRulePill("Cooldown", "Enforced"),
            HelpRulePill("Access", "Requests only"),
        ),
        faqs = listOf(
            HelpFaqItem(
                question = "Why is the Grant button disabled during cooldown?",
                answer = "The customer recently received a stamp within the shop's cooldown window. Cashier Mode cannot override cooldowns—wait until the timer ends or ask the shop owner if it is a separate verified purchase.",
            ),
            HelpFaqItem(
                question = "A customer's reward is unlocked—can I redeem it?",
                answer = "No. Reward redemptions and reversing mistaken stamp approvals are owner-only actions. Ask the shop owner to confirm redemption in their Requests tab.",
            ),
            HelpFaqItem(
                question = "Why did a customer's QR fail to scan?",
                answer = "Screenshots and old static codes are rejected. Ask the customer to tap \"Show QR for Stamp\" in StampMate so a fresh ${QR_TOKEN_TTL_SECONDS}-second code appears.",
            ),
            HelpFaqItem(
                question = "What if my access says paused or removed?",
                answer = "The shop owner can pause or remove cashier access at any time. Tap \"Refresh status\" after they reactivate you, or tap \"Sign out\" to switch accounts.",
            ),
        ),
    )
}
