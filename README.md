# MappMrules

Android app for per-app notification rules — Android'de uygulama bazlı bildirim kuralları.

- Mute apps permanently or for a time, choose alert style, keyword allow/block lists.
- Groups with a home-screen widget, scheduled profiles, notification history and digest, Wi-Fi/mobile data stats.
- Optional [Shizuku](https://shizuku.rikka.app/): freeze/hide apps, cut internet access, silent uninstall.
- Package: `com.notifyguard.app` · Version 0.2.0 (versionCode 2) · minSdk 26
- No internet permission, no ads, no analytics.

## Languages

Turkish (default, `res/values`) and English (`res/values-en`). All user-visible text lives in `strings.xml`.

## Build

JDK 17+ and the Android SDK are required.

```bash
export JAVA_HOME=/path/to/jdk
export ANDROID_HOME=/path/to/android-sdk
./gradlew testDebugUnitTest :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Architecture notes: [ARCHITECTURE.md](ARCHITECTURE.md).

## License

GPL-3.0-or-later. See [LICENSE](LICENSE).
