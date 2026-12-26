# Notice

AirStudio Android is an unofficial Android companion based on AirReps Studio.

- Upstream project: https://github.com/airpodsreplicas/airreps-studio
  Copyright (c) 2026 AirReps — MIT License (see `LICENSE`).
  The web UI, protocol code and firmware catalogue are upstream work;
  this repository does not vendor them. The build script clones upstream
  at a pinned commit and applies the patches in `patches/` in order.
- Launcher and in-app header icon: the upstream AirReps Studio icon
  (`studio-icon-512.png`, with `studio-icon-maskable-512.png` for the
  adaptive launcher foreground), copied from the pinned upstream checkout
  at build time under the MIT license above; the PNG files are not
  committed to this repository. AirStudio Android remains a separate,
  unaffiliated project.
- Our contribution (also MIT): the native Android wrapper and Bluetooth LE
  bridge in `android/`, the injected `ble-shim.js` / `studio-ui.css`, the
  UI patch in `patches/`, and the build scripts in `scripts/`.

## Assets deliberately not redistributed

To avoid shipping material of unclear provenance, the build removes and
replaces with neutral, originally-drawn placeholders (or silence):

- firmware binaries (`firmware/*`) — never included in or redistributed
  by this repository, the APK, or any release of this project, and never
  hosted here. The app downloads firmware only at the user's explicit
  request, at runtime, from the upstream Studio site
  (`studio.airpodsreplicas.com`); that content is upstream's, and its
  provenance and terms are upstream's responsibility;
- chime sounds (`chimes/*.mp3`) — replaced with short silent audio;
- product images (`buds/airpods*`, `og-banner.png`) — replaced with a
  generic headphones drawing;
- vendor logos (`chips/flycc.png`, `chips/starfun.png`,
  `chips/bullsuper.png`, `chips/bluetrum.svg`) — replaced with a generic
  chip drawing.

## Trademarks

Not affiliated with or endorsed by Apple, AirReps, Airoha, FlyCC, StarFun,
BullSuper or Bluetrum. AirPods, iPhone and iCloud are trademarks of Apple
Inc.; all other product and company names are trademarks of their
respective owners, used here only descriptively to state compatibility.
No Apple logo or Apple artwork is included. In the app UI, model names
are shown without the trademark prefix (e.g. "Max V3 TB", "Pro 3 V7 TB",
"Model 4 V3 TB"); this is a display-only change and does not affect
device detection or firmware mapping. A Bluetooth name broadcast by the
headphones themselves is not controlled by this app.
