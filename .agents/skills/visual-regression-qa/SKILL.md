---
name: visual-regression-qa
description: Playwright regression QA for MOTE (MT-01) landing page parity, accessibility, and performance.
---
Run `tools/regression/gotcha_parity.spec.ts` across `1440×900`, `1280×720`, and `390×844` to verify 0 unlabeled buttons, `< 350 KB` payload, `CLS === 0`, and `prefers-reduced-motion`.
