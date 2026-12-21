# CLASH OFFLINE

An offline-first, original-asset real-time strategy game project. The project does not include Supercell source code, artwork, audio, models, animations, or other proprietary assets.

## Current implementation

### Web prototype
- Persian RTL responsive interface.
- Local practice battle with canvas rendering, units, towers, cards, elixir, spells, timer, pause and surrender.
- Local browser storage for basic match statistics and coins.
- Deck and collection preview screens.

### Android local connectivity
- Capacitor 6 Android wrapper.
- Native Android Wi-Fi Direct plugin implemented in Java.
- Nearby-device discovery and peer selection.
- Host room creation and peer connection.
- TCP transport over the Wi-Fi Direct group with length-limited UTF packets.
- 1v1 room capacity (2 devices) and 2v2 room capacity (up to 4 devices, subject to Android device/group limits).
- Connection, peer list, network status, error and packet events exposed to the web layer.
- Protocol version 1 handshake between connected peers.

## Important limitations

**A connected lobby is not yet a fully synchronized multiplayer match.** The current canvas battle still runs locally and does not yet replicate card deployment, authoritative game state, damage, timers or match results across devices. The 2v2 battle screen remains a local AI simulation. The next implementation stage is the host-authoritative game protocol and client-side state rendering.

Bluetooth transport is not implemented. Wi-Fi Direct is the first supported transport. Android Wi-Fi Direct behavior and maximum group size vary by device and Android version; real-device testing is required. The native feature is available only in the Android APK, not in a normal browser preview.

## Build APK

The GitHub Actions workflow:
1. Installs Node.js and Java 17.
2. Installs Capacitor dependencies.
3. Generates the Android project.
4. Installs the native Wi-Fi Direct plugin and permissions.
5. Builds a debug APK and uploads it as an Actions artifact.

Open the **Actions** tab and download the artifact named `clash-offline-debug-apk` after a successful run.

## Run web prototype

Open `index.html` in a modern browser or serve the repository as static files. The optional Google Fonts import needs internet; a system-font fallback is provided.

## Android development

```bash
npm install
npx cap add android
bash scripts/install-android-native.sh
npx cap sync android
npx cap open android
```

## Roadmap

1. Host-authoritative match simulation and state snapshots.
2. Synchronize player inputs, card deployment, elixir, tower damage and match lifecycle.
3. Add reconnect, heartbeat, room cleanup and network resilience.
4. Add Bluetooth fallback transport.
5. Complete card/deck progression, upgrades, evolutions and original game modes.
6. Add automated protocol tests and multi-device Android tests.
7. Optimize rendering, lifecycle, battery use and accessibility.

## License

Project code is provided for this repository. Third-party marks remain the property of their respective owners.
