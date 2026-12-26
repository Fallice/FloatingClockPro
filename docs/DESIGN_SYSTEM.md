# Floating Clock Design System Rules

## 1. Brand Lockup: `Floating Clock [PRO]`
- Fixed brand lockup across PRO purchase modals, Settings top PRO card, and Settings footer:
  - **Free / Unpurchased**: Plain text `Floating Clock` (Settings footer) or `Floating Clock` + `[PRO]` badge in PRO upgrade flows.
  - **Active PRO (Lifetime or 24h Trial)**: `Floating Clock` paired with the `PRO` badge (`Floating Clock [PRO]`).

## 2. Universal `[PRO]` Feature Badge
- Any feature, theme, or skin that requires PRO access uses the universal **Amber-Orange (`#FF9F0A`)** `[PRO]` badge specification:
  - **Background**: `#FF9F0A` (or `#FF9F0A` at 16% alpha with `#FF9F0A` border on dense list rows where specified)
  - **Solid Pill / Tag Style**: Background `#FF9F0A`, Text `#121316`, `JetBrainsMono`, `FontWeight.ExtraBold`/`Bold`, uppercase `PRO`.
  - **Scope**: Settings Theme entry row, Theme selection skin cards, PRO purchase modal, Skin preview modal, and all future PRO-gated features.
  - **Rule**: Never use green for PRO feature badges; green is reserved strictly for Obsidian Dark active/NTP telemetry states.

## 3. Home Top Header `PRO` Badge
- Located inside the top timezone pill when PRO is active (display-only, non-interactive).
- Uses the exact same full-pill corner radius (`RoundedCornerShape(9999.dp)`) as the outer timezone pill and adopts the active skin's accent color (Obsidian Dark: Emerald `#10B981`, Racing Crimson: `#EF4444`, Porcelain Light: Emerald `#059669`).

## 4. Skin Scope & Consistency
- Skins apply strictly to **Home**, **Floating Window**, **Home Screen Widgets**, and **Landscape Standby**.
- Settings screens always preserve the warm amber-gold dark/light system palette.
- Home Screen Widgets and the Floating Overlay must share unified housing material, recessed screen texture, and accent telemetry colors per skin.
