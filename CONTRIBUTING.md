# Contributing

Thanks for helping test and improve this unofficial Android wrapper.

## Before you open an issue

- Use the shortened model name shown in the app (e.g. "Max V3 TB",
  "Pro 3 V7 TB", "Model 4 V3 TB"), plus the chip if you know it
  (e.g. AB1562AE) and where you bought the headphones only if relevant.
- Say which app version you run, your phone model and Android version.
- For connection problems: pair the headphones in Android Bluetooth
  settings first, close the maker's app, then retry and note the exact
  error text.
- **Never post serial numbers, Bluetooth MAC addresses, or screenshots
  showing them.** Crop or blur them first.

## Issues vs discussions

- **Bugs** (crash, BLE connect failure, wrong EQ write, broken UI):
  open a bug report with the template.
- **Ideas, questions, "does it work with model X?"**: use Discussions.
- **Firmware content itself** (a build that misbehaves on the earbuds):
  that comes from upstream Studio; report it upstream and link it here.

## Pull requests

- Keep the repo clean: no firmware binaries, no chime/product/vendor
  artwork, no signing keys, no personal data.
- Model names in the UI stay shortened (no trademark prefix); internal
  catalog names and detection logic must not be renamed.
- Run a local build (`./scripts/build.sh`) and say what you tested on
  real hardware, if anything. BLE changes need a real-device note.

## AI-assisted maintenance, human decisions

This project is maintained with AI assistance: issues and discussions are
checked periodically, reports are triaged and reproduced, fixes and
upstream-sync updates are prepared as pull requests, and builds are
tested automatically. **Nothing is merged blindly**: every merge needs
green tests and the human maintainer's approval. The AI drafts and
checks; the maintainer decides and is responsible for releases.

That means faster first responses and issues that don't get forgotten —
without giving an automated system the final word on your headphones.
