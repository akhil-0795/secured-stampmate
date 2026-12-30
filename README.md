# StampMate (Android)

Digital stamp cards for small local businesses. Built natively for Android with Kotlin, Jetpack Compose, Material 3, Gradle (Kotlin DSL), and Supabase — keeping development and hosting strictly on ₹0 free tiers.

## Project Details
- **App name:** StampMate
- **Application ID:** `com.aistudio.stampmate.kpxmvr`
- **Namespace:** `com.example`
- **SDK versions:** `minSdk = 24`, `compileSdk = 36`, `targetSdk = 36`
- **Open in Android Studio:** Open the repository **root folder** (the folder containing `settings.gradle.kts`, `build.gradle.kts`, `gradle/`, and `app/`).

## Features (Phases 1–3 & 5 Complete)
- Welcome screen and validated customer/owner email authentication (plus Preview mode)
- **Customer tabs**:
  - **My cards**: Live loyalty cards, cycle tracking, pending request badge, unlocked reward banner, and completed cycle history (plus optional example card in Preview mode)
  - **Shops**: Searchable directory of participating businesses, categories, hours, contact info, active loyalty offers, and **Sort by nearby** using foreground approximate location + distance badges
  - **Scan**: CameraX + ML Kit QR scanner validating `stampmate://shop/<uuid>` and submitting idempotent stamp requests
  - **History**: Append-only timeline of stamp requests, approvals, rejections, expirations, unlocked/redeemed rewards, and reversals
  - **Notifications**: Top-bar bell icon with unread badge, mark-as-read receipts, and local Android notifications when permitted
  - **Profile**: Account status, Supabase-synced toggles (stamp alerts, nearby discovery, inactive reminders), runtime permission status/settings, sign out, or leave preview
- **Owner tabs**:
  - **Dashboard**: Live counts from real shop records, a **7-day activity bar chart** (stamps issued vs. rewards redeemed), and a **customer retention breakdown**
  - **Requests**: Approve/reject pending stamp requests (with spend confirmation for spend-based offers) and atomically confirm reward redemptions
  - **Customers**: Participating customer roster with balances, completed cycles, unlocked rewards, and cooldown-protected **Send reminder to inactive customers** (7-day per-shop limit, respects opt-outs)
  - **Loyalty**: Configure versioned `stamps` or `spend` offers (thresholds 1–30) with live card preview
  - **Profile**: Register/edit business details, display a scannable **Shop QR Code**, save optional approximate shop coordinates, and configure the inactive-customer threshold (1–180 days)
- **Security & Privacy**: Android Keystore AES-256-GCM encrypted sessions, HTTPS-only network security config, disabled HTTP redirects, backup/transfer exclusions, `sb_secret_` rejection, least-privilege permissions (`INTERNET`, `CAMERA`, `POST_NOTIFICATIONS`, foreground `ACCESS_COARSE_LOCATION`), and Supabase Row Level Security with atomic `SECURITY DEFINER` RPCs
- Automatic light and dark theme preserving StampMate's warm cream and terracotta palette

## Supabase Database Setup
1. Open your Supabase Dashboard → **SQL Editor**.
2. Paste and run `supabase/migrations/001_stampmate_schema.sql`.
3. Paste and run `supabase/migrations/002_phase5_notifications_reminders.sql`.
4. Add `SUPABASE_URL` and `SUPABASE_ANON_KEY` (your **publishable** key, never `sb_secret_` / `service_role`) in AI Studio's **Secrets panel** (or copy `.env.example` to `.env` for local Android Studio builds).

## Build, Test & Release
```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```
For full two-account live testing and private release keystore signing steps, see [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md).

*(Note: Device notifications currently fire when the app fetches unread alerts from Supabase; background push while the app is completely closed can be added later with free Firebase Cloud Messaging.)*
