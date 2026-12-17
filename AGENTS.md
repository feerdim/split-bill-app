---
description: Project guardrails and product invariants for the SplitGrab Android app.
---

# SplitGrab Engineering Rules

## Product & Domain Invariants
- **All adjustments default to `SplitStrategy.PROPORTIONAL`**: Every `AdjustmentType` (`DELIVERY_FEE`, `SERVICE_FEE`, `DELIVERY_DISCOUNT`, `ORDER_DISCOUNT`, `TIP`) must default to `PROPORTIONAL`, keeping the 1-tap UI toggle to `EQUAL` intact.
- **Equal pricing via ceiling (`roundUpFractions = true` default)**:
  - When `roundUpFractions` is enabled, round shared items and exact fee/discount sums upward via epsilon-safe `ceilSafe` (`1e-6` guard) so participants with identical subtotals always receive identical discounts, fees, and final totals, and `foodSubtotal + discountTotal + feeTotal == exactTotal` always matches visually.
  - Whenever `roundUpFractions` is enabled, **hide `Total Struk`** (and rounding delta) across `ResultScreen`, `WhatsAppTextFormatter`, and `ReceiptImageExporter`.
- **Replace `"Kamu"` / `"You"` automatically**: Always pass `PaymentProfile.userDisplayName` as `selfDisplayName` to `GrabFoodGroupOrderParser.parse(...)`.
- **Pure Kotlin domain layer**: Keep `app/src/main/java/com/splitgrab/app/domain/**` free of `android.*` imports so JVM unit tests run without Android runtime dependencies.

## Kotlin, Room & Release Safety
- **Kotlin 2.1 syntax**: Never use `break` or `continue` inside inline lambdas (e.g., `?.let { ... continue }`); extract to a local `val` and use `if`. Never expose `private` nested types from `internal` functions.
- **Non-destructive Room migrations**: Any schema change to `@Entity` classes in `data/local/Entities.kt` MUST increment `@Database(version = ...)` and add an explicit `Migration` in `SplitGrabDatabase.kt` so APK upgrades never crash or wipe saved bills.
- **R8 enum safety**: Keep any enum deserialized via `valueOf(...)` from Room or DataStore inside `com.splitgrab.app.domain.model.**` (preserved in `app/proguard-rules.pro`).
- **Bitmap & performance hygiene**: Never decode user-selected images at full resolution; use `BitmapRegionDecoder` tiling (`TiledOcrEngine`) or `inJustDecodeBounds` + `inSampleSize` (`ReceiptImageExporter`). Use `collectAsStateWithLifecycle` in Compose screens and `by lazy` in `AppContainer`.
- **Deliver Release APK for real-device use**: Jetpack Compose debug builds (~60 MB, unshrunk `material-icons-extended` DEX) are noticeably sluggish; build signed `assembleRelease` (`arm64-v8a`, R8 minify, ~14 MB) for phone installation.
