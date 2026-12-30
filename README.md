# StampMate (Android)

Digital stamp cards for small local businesses. Built natively for Android with Kotlin and Jetpack Compose (Material 3).

## Features
- Welcome screen with separate entry flows for customers and business owners
- Email login and registration forms with inline validation (plus Preview mode without an account)
- Customer tabs: My cards (with interactive 4-stamp example card), Shops, Scan (CameraX + ML Kit QR scanner validating `stampmate://shop/<uuid>` codes), History, and Profile
- Owner tabs: Dashboard (8 shop metric placeholders), Requests, Customers, Loyalty (live offer preview for thresholds 1–30 and offer saving), and Profile (business registration)
- Automatic light and dark theme preserving StampMate's warm cream and terracotta palette
- Responsive navigation bar (phones) and navigation rail (tablets/expanded screens)
- Custom adaptive launcher icon

## Supabase configuration (optional)
Preview mode works without any backend configuration. To enable live email auth, business registration, and loyalty offer saving, configure these variables in the **Secrets panel in AI Studio** (see `.env.example`):

| Name | Purpose |
| --- | --- |
| `SUPABASE_URL` | Your Supabase project URL |
| `SUPABASE_ANON_KEY` | Your Supabase public anon key |

## Project layout
```
app/src/main/java/com/example/
  data/           Supabase REST client and session models
  domain/         Pure loyalty rules, QR parser, and form validation
  ui/components/  Shared Compose UI primitives and StampCard
  ui/screens/     Welcome, Auth, Customer, Scan, and Owner screens
  ui/theme/       Light/dark Material 3 palette and typography
app/src/test/     JUnit 4 tests for domain logic
docs/             Architecture notes and test QR code (test-shop-qr.png)
```

## Build & test
```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```
