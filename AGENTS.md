# Правила репозитория volume-button

## Версионирование изменений

- Каждое закоммиченное изменение кода/конфигурации приложения сопровождается
  повышением версии:
  - `versionCode` += 1 и `versionName` по semver в `app/build.gradle.kts`
    (patch — фиксы, minor — новые возможности, major — ломающие изменения);
  - бамп версии входит в тот же коммит, что и само изменение (или идёт первым
    коммитом серии изменений);
  - версия не понижается и не «переиспользуется».

## Сборка и установка

- Сборка: `./gradlew assembleDebug` (JDK 17, Android SDK 34).
- Установка на устройства (MIUI/HyperOS блокирует `adb install`):
  `adb push <apk> /data/local/tmp/vb.apk && adb shell pm install -r -g /data/local/tmp/vb.apk`.
- Проверка крашей после установки: `adb logcat -d -b crash`.
