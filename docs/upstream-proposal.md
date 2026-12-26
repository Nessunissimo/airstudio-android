# DRAFT — not sent, superseded: Diego decided to publish our repo first and post on Reddit. Kept only as reference.

**Title:** Unofficial Android wrapper (native BLE bridge, offline UI) — integrate, link, or keep separate?

**Body:**

Hi, and thanks for Studio. I built an unofficial Android wrapper around
it for my own phone and would like your preference before sharing it
more widely.

What it is: a small native Android shell (WebView) that bundles the
Studio UI for offline EQ/controls, exposes the Web Bluetooth subset
Studio uses through a native BLE GATT bridge with its own device
picker, and adds a fullscreen punch-hole-aware layout. Firmware is not
bundled or redistributed; downloads fetch from your site at the user's
request, like the web version. Model names in the UI are shortened
(display only; catalog names/detection untouched). It's MIT, with
credits and a not-affiliated disclaimer, and assets of unclear
provenance (chimes, product images, vendor logos) are replaced with
neutral placeholders.

Repo (draft): [link]

Options I'd be happy with, in order:
1. Contribute the wrapper/patches upstream if you want an Android app.
2. Keep it as a separate unofficial repo and link it from your docs.
3. Keep it fully separate with no link, if you'd rather not.

Happy to adjust naming, disclaimers or structure to fit the project.
