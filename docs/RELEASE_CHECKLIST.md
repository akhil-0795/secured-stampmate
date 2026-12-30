# StampMate — Live Testing & Release Checklist

Use this checklist before sharing StampMate APKs with real shop owners and customers.

## 1. Pre-Test Configuration Check
- [ ] `supabase/migrations/001_stampmate_schema.sql` ran with `Success. No rows returned`.
- [ ] `supabase/migrations/002_phase5_notifications_reminders.sql` ran with `Success. No rows returned`.
- [ ] `SUPABASE_URL` and `SUPABASE_ANON_KEY` (publishable key only — never `sb_secret_` / `service_role`) are set in AI Studio **Secrets** (or local `.env` copied from `.env.example`).
- [ ] `.env`, `*.keystore`, `*.jks`, and `*.keystore.base64` are excluded by `.gitignore` and never committed to GitHub.

## 2. Live Two-Account Testing (Phase 4)

### Owner Account
- [ ] Sign up / log in with Owner email. Confirm session stays signed in after closing and reopening the app.
- [ ] Register a business (name, category, description, address, phone, operating hours).
- [ ] Open **Profile → Shop QR Code** and confirm a crisp, scannable QR code appears.
- [ ] Open **Profile → Location & reminder settings**, save optional approximate shop location, and set inactive reminder threshold (e.g., `15` days).
- [ ] Open **Loyalty**, publish a `stamps` offer (e.g., 3 purchases → Free tea) and confirm version `v1` is listed.
- [ ] Confirm **Dashboard** loads live figures, 7-day activity chart, and retention breakdown without errors.

### Customer Account (second email / device)
- [ ] Sign up / log in with a different email.
- [ ] Open **Shops**, search by name/category, and test **Sort by nearby** (verify distance badge when shop location is saved, and clean handling if permission is denied).
- [ ] Open **Scan**, deny camera once (verify clean recovery message), then allow camera and scan the owner's Shop QR Code.
- [ ] Confirm an invalid QR code is rejected with `"This is not a StampMate shop code."`.
- [ ] Confirm scanning the valid shop QR twice quickly does **not** create two pending requests.
- [ ] Open **My cards** and confirm the card displays the pending badge.

### Approval, Redemption & Fresh Cycle
- [ ] As **Owner**, open **Requests**, verify the customer request appears, and tap **Approve (+1)**.
- [ ] As **Customer**, refresh **My cards**, **History**, and the **Notifications bell** (verify unread badge, mark-as-read, and local notification when allowed).
- [ ] Repeat until the reward unlocks (`3/3`). Verify the customer sees `"Reward unlocked"`.
- [ ] As **Owner**, verify the reward appears under **Rewards ready to redeem** and tap **Confirm redemption**.
- [ ] Confirm double-tap or retry cannot redeem the same reward twice.
- [ ] As **Customer**, confirm the completed cycle appears under **Completed cycles** and a fresh cycle starts at `0` stamps (free reward never grants a stamp).
- [ ] Test **Reject** on a new pending request and confirm the customer sees the declined status in **History** and **Notifications**.

### Security & Privacy Isolation
- [ ] Attempt to scan your own Shop QR while signed in as the **Owner** — confirm the server blocks self-stamping.
- [ ] Verify a second customer account cannot see the first customer's cards, requests, history, or notifications.
- [ ] Toggle notification/nearby/inactive preferences in **Customer Profile**, close and reopen the app, and confirm they persist from Supabase.
- [ ] As **Owner**, tap **Send reminder to inactive customers** twice — confirm the 7-day cooldown skips already-reminded customers.

## 3. Standalone Release APK Signing (Outside AI Studio)
For testing, `./gradlew :app:assembleDebug` works immediately. Before distributing to real users outside debug mode:

1. Generate a **private release keystore outside this repository** (never commit it to Git):
   ```bash
   keytool -genkeypair -v \
     -keystore ~/stampmate-release.jks \
     -alias stampmate \
     -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Back up the `.jks` file and password safely in two offline places (losing it prevents future app updates).
3. In **Android Studio** (open the repository root folder containing `settings.gradle.kts`):
   - Go to **Build → Generate Signed App Bundle / APK…**
   - Choose **APK** (for direct testing) or **Android App Bundle** (for Google Play later)
   - Select your private `stampmate-release.jks` and choose the **release** build variant.
4. Keep your project synced to **GitHub** rather than relying solely on direct ZIP downloads (GitHub transfers only ~1–2 MB of source without build caches).

## 4. Optional Future Upgrade (₹0)
- **Background push notifications when the app is completely closed**: Connect a free **Firebase Cloud Messaging (FCM)** project and a Supabase Edge Function trigger that pushes `notification_history` inserts to registered device tokens.
