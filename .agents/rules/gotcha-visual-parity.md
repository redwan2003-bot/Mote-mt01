# Rule: Gotcha Visual Parity
- Maintain the 10-tier `z-index` stack (`z:9999` loader, `z:8` cursor, `z:7` modals/hue, `z:6` 0.12 grain, `z:5` HUD, `z:4` bubbles/scenes, `z:3` strip/keychain, `z:2` stage/receipt, `z:1` ground).
- Keep `web/landing.html` + assets under `350 KB` with `CLS === 0`.
