# MappMrules

Android uygulaması: uygulama bildirimlerini susturma, gruplama, profiller ve (isteğe bağlı Shizuku ile) dondurma / internet kesme.

Paket adı: `com.notifyguard.app` (cihazdaki kurulumlarla uyum için değiştirilmedi).

## Derleme

JDK 17+ ve Android SDK gerekir.

```bash
export JAVA_HOME=/path/to/jdk
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`
