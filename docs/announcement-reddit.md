# DRAFT — not posted. r/AirReps announcement

**Title:** I made AirStudio for Android — offline EQ/controls and native BLE for replica earbuds (testers wanted)

**Body:**

Studio in Chrome on Android works, but I wanted it as a real app: no
browser tab, no connection list coming up empty, EQ and controls
available offline. So I built **AirStudio**, an unofficial Android
companion based on the open-source AirReps Studio, and I'm sharing it
for testing:

https://github.com/Nessunissimo/airstudio-android

What it does:

- Full UI bundled in the APK — 10-band parametric EQ, ANC/transparency
  and gesture controls work offline.
- Native Bluetooth LE bridge with its own device picker, for phones
  where Chrome's BLE list times out or shows nothing.
- Fullscreen UI with a floating tab bar, designed around a centred
  punch-hole camera.
- Model names are shortened in the lists (e.g. "Max V3 TB",
  "Pro 3 V7 TB").

What it does **not** do:

- No firmware is bundled or redistributed. Firmware browsing/downloads
  fetch from the upstream Studio site only when you ask, same as the
  web version — that content is upstream's.
- It's not affiliated with Apple, AirReps, Airoha or FlyCC, and it
  doesn't add any Apple features your headphones don't already have.

Maintenance: issues/discussions are checked periodically with AI
assistance — triage, reproduction, fix PRs, weekly upstream-sync check,
automatic build tests. No blind auto-merge: merges need green tests and
my approval.

Testers wanted, especially: Max V3 TB / V3P, Pro 3 V7 TB, Pro 2 V5.3 TB,
Model 4 TB, and any Huilian/HR/Bluetrum models. Please report with the
shortened model name, chip, app version, phone/Android version — and
never post serial numbers.

It's experimental: verify model and chip before any firmware flash, and
prefer upstream on a computer if you're unsure.
