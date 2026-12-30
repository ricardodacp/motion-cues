# Motion Cues

> Android dots that follow the vehicle's motion to ease motion sickness, like the iPhone's Vehicle Motion Cues

[![CI](https://github.com/ricardodacp/motion-cues/actions/workflows/ci.yml/badge.svg)](https://github.com/ricardodacp/motion-cues/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/ricardodacp/motion-cues?sort=semver)](https://github.com/ricardodacp/motion-cues/releases)
[![License](https://img.shields.io/github/license/ricardodacp/motion-cues)](LICENSE)

<img src="docs/screenshots/screens.png" width="640" alt="The main screen, with a demonstration of the dots and the On, Off and Automatically in Vehicle modes, next to the appearance screen">

## About

Reading on a phone in a moving car makes many people sick: the eyes see something still while the body feels every turn. Motion Cues draws dots near the edges of the screen, over any app, that slide the way the body is pushed. The eyes then get the same message as the body.

It is for passengers. Do not use it while driving. It is not a medical product, and it may not help everyone.

## Features

- **On**, **Off** or **Automatically in Vehicle**, also from a Quick Settings tile
- Regular or Dynamic pattern, seven colors, larger dots and more dots, with changes shown live
- Touches go through the dots to the app underneath
- Optional adaptive contrast: each dot changes shade to stand out from what is behind it
- A diagnostic log that stays on the phone until you share it
- No account and no internet permission; English and Portuguese

## Tech stack

Kotlin and Jetpack Compose. Ride detection uses the Activity Recognition Transition API from Google Play services. Android 11 or later.

## Getting started

Download `motion-cues.apk` from the [latest release](https://github.com/ricardodacp/motion-cues/releases/latest), open it on the phone, choose **On** and allow the app to display over other apps.

For adaptive contrast, turn on **Adaptive contrast** in Android's accessibility settings. If Android blocks it, open the app's page in Android settings, tap the menu and choose **Allow restricted settings**.

To build it, install JDK 17 or later and the Android SDK with platform 37.2, set `sdk.dir` in `local.properties`, and run:

```sh
./gradlew :app:installDebug
```

## Permissions

| Permission | Why |
| --- | --- |
| Display over other apps | To show the dots |
| Physical activity | Only for **Automatically in Vehicle**: Android tells the app when a ride starts and ends |
| Notifications | The notice shown while the dots are on, with a button to turn them off |
| Accessibility service (optional) | To see how light or dark the screen is behind each dot. The picture is reduced to a small grayscale map in memory and is never saved or sent |

## Battery

With **Off**, or with **Automatically in Vehicle** outside a vehicle, nothing of the app runs: Android wakes it when a ride starts. While the dots are on screen it reads the motion sensors, and it stops when the screen turns off.

## Project structure

```text
app/src/main/java/app/motioncues/
├── DotField.kt          # The dots: pattern, inertia and size
├── MotionTracker.kt     # Sensors to sideways and forward acceleration, at any tilt
├── DotOverlay.kt        # The window over other apps
├── CuesService.kt       # Keeps the dots up while they are wanted
├── ContrastService.kt   # Adaptive contrast, with the colors in DotColors.kt
├── VehicleDetector.kt   # Automatically in Vehicle
├── Cues.kt              # Settings and state
├── Journal.kt           # The diagnostic log
└── MainActivity.kt, Ui.kt, CuesTileService.kt  # Screens and Quick Settings tile
```

[How the dots move](docs/how-the-dots-move.md) has the measurements behind the pattern, and [Diagnostic log](docs/diagnostic-log.md) explains the log.

## Testing

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
```

`RenderTest` saves pictures of the screens and dots in `app/build/renders`.

## Deployment

GitHub Actions checks every change. Releases are signed on the maintainer's machine; see [CONTRIBUTING.md](CONTRIBUTING.md#versioning-and-releases).

## Contributing

Contributions are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) first. For security issues, see [SECURITY.md](SECURITY.md).

## License

[MIT](LICENSE). Motion Cues is not affiliated with Apple or Google. iPhone is a trademark of Apple Inc.
