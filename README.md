# Quick Ball Video

A Flutter and Android app that provides configurable floating controls for
active Android media sessions.

## Features

- Play/pause and configurable seek buttons for supported media sessions.
- Circle or square controls with configurable placement and opacity.
- Optional dimming after five seconds; the handle can be dragged or dismissed.

Controls depend on the media app exposing compatible Android media-session
actions. A video may need to be started in its own app first. This app does
not provide an ad blocker or a universal fullscreen control.

The app needs Android's display-over-other-apps and notification-listener
permissions to show the controls and discover media sessions. Notification
access can expose notifications from other apps; it can be revoked in Android
settings.

## Development

Install Flutter and the Android SDK, then run:

```sh
flutter pub get
flutter test
flutter run
```

`flutter build apk --release` produces a release-mode APK. The current Gradle
configuration signs this build with the **debug key**; it is intended for
local testing, not distribution or Play Store publication. Configure and
secure a dedicated release signing key before publishing.
