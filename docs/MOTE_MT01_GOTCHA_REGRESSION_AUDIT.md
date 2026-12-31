# Ultra-Macro Pinpoint Forensic Regression Audit: `gotcha.earth` vs. `redwan2003-bot/Mote-mt01`

> **Reference Target:** `https://www.gotcha.earth/` (4 live browser passes: visual + interactive + DOM + computed CSS + full 166-resource audit + 40-layer z-index stack + 34-element ARIA/focus audit)  
> **Project Audited:** `https://github.com/redwan2003-bot/Mote-mt01` (public `main`, 24 commits: `web/`, `firmware/`, `hardware/`, `android/`, `ios/`, `docs/`)  
> **Objective:** 100% component-by-component, asset-by-asset, and visual-effect regression audit to upgrade `Mote-mt01`'s web showcase (`web/landing.html`) to `gotcha.earth` parity—fixing `gotcha.earth`'s own accessibility/scroll defects while integrating MOTE MT-01's real hardware and studio ecosystem.

---

## 1. Repository Baseline Audit (`redwan2003-bot/Mote-mt01`)
- `web/landing.html` (1.73 MB) -> Target `< 350 KB` single-viewport modular stage.
- `web/studio.html` + `studio.js` (21 moods, `mote_expression_pack.v1.json`, `/api/pack`).
- `web/hil_simulator.html` + `hil_simulator.js` (ESP32-S3 USB-C HIL simulator).
- Hardware: `55.0 × 63.0 × 25.0 mm`, `#FF5A1F` seam, ESP32-S3, `240×280` ST7789V2 (`Y_OFFSET = 20`), HLK-ZW111, TTP223, MPU6050, INMP441 + MAX98357A, 10 mm coin vibro.

## 2. Exact `z-index` Stacking Architecture
- `9999`: Cracking MT-01 preloader (`div.gl`, `role="progressbar"`)
- `8`: Context-colored cursor (`.fx`) & click stamps (`.fc-prints`)
- `7`: Modals (`.ec-pop`, `section.nf`), `.ec-chroma`, `.hu` hue slider, `button.hs`
- `6`: `.fz-grain` (`opacity: 0.12`)
- `5`: Primary HUD (`nav.hb`, `div.fb`, `div.ec`, `div.db`, `button.sfx-mute`)
- `4`: Atmosphere & secondary scenes (`canvas.fz-bubbles`, `section.wh`, `section.sg`, `section.fd`)
- `3`: `.fz-strip`, `section.kc`
- `2`: `div.fz-stage`, `div.fz-lens`, `section.pr`
- `1`: `div.fz-ground`

## 3. Accessibility & UX Defects Fixed in `Mote-mt01`
1. **0 Unlabeled Focusable Buttons:** Every button has an explicit `aria-label`.
2. **Reachable `SCROLL DOWN` (`button.hs`):** Uses `tabindex="0"` when visible and advances `PLATE 01` → `PLATE 02`.
3. **Unlocked Virtual Timeline:** `.wh`–`.kc` reachable via wheel, touch swipe, `ArrowDown`/`ArrowRight`, and clickable `PLATE` controls.
4. **Accessible Audio Mute Toggle:** `button.sfx-mute` with `aria-pressed` + `prefers-reduced-motion` support.
