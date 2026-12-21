# CLASH OFFLINE

An offline-first, Clash-inspired real-time strategy prototype. This project uses original placeholder visuals and names; it does not include Supercell's proprietary artwork, audio, source code, or assets.

## Current HTML prototype

- Responsive Persian RTL home screen.
- 1v1, 2v2 (prototype simulation), and training entry points.
- Canvas-based arena with towers, units, elixir, cards, spells, timer, pause and surrender.
- Local browser save for basic match statistics and coins.
- Deck and card collection views.
- No game server is used by the prototype. The optional Google font import needs internet; a system-font fallback is provided.

## Important scope note

The **Play with friends** option is currently a UI placeholder and does not connect devices. The 2v2 mode simulates an ally and opponents with local AI. Real 1v1/2v2 between separate Android devices requires a transport and authoritative match protocol. Planned transport options are Android Wi-Fi Direct (primary) and Bluetooth (secondary). A host-authoritative simulation, deterministic tick/state snapshots, room codes, team assignment, reconnect handling and input validation are required before multiplayer can be called complete.

## Android groundwork

The project is configured for Capacitor 6. The GitHub Actions workflow creates the Android wrapper and builds a debug APK. The Android wrapper is generated during CI; generated platform files are not committed.

## Run locally

Open `index.html` in a modern browser, or serve the repository as static files. For Android development:

```bash
npm install
npx cap add android
npx cap sync android
npx cap open android
```

## Roadmap

1. Replace prototype combat with a fixed-tick, testable game simulation.
2. Complete card/deck rules, targeting, tower rules, overtime and match outcomes.
3. Add local multiplayer transport and 1v1/2v2 session management.
4. Add progression, upgrades, evolutions, champions and original game modes.
5. Add automated gameplay, protocol and Android device tests.
6. Optimize rendering, lifecycle, battery use and accessibility.

## License

Project code is provided for this repository. All third-party marks remain the property of their respective owners.
