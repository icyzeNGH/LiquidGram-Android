# LiquidGram Android (форк exteraGram / Telegram)

Android-порт клиента LiquidGram (ПК-версия `icyzeNGH/LiquidGram`) на базе exteraGram (Telegram Android 13.2.2).

## Главные фишки
- Полный LiquidGlass с линзой и преломлением на панелях, меню и карточках (~24% альфы строк в покое).
- Живые обои везде: встроенные живые пресеты, GIF/WebP, своё видео и 21 встроенное видео 720p с ПК LiquidGram (поток сразу + локальный кэш MP4). Обои видны сквозь стекло и преломляются линзой, включая панель ввода чата.
- Режим призрака: скрывает галочки прочтения, «печатает…», онлайн-статус и просмотры историй (отключается в один тап из Настроек или из Настроек LiquidGram).
- Публичные плагины exteraGram (Python `.plugin`, Chaquopy 3.11).
- Фирменный фиолетовый акцент `#9B72F2`, иконка LiquidGram, «Фоны профилей» выключены по умолчанию.
- Автообновление из GitHub Releases репозитория `icyzeNGH/LiquidGram-Android`: автопроверка при запуске, фоновое скачивание APK и одна кнопка «Установить» (подтверждение системному установщику Android обязательно на не-root устройствах).

## Сборка из исходников

1. Склонировать с подмодулями:
   `git clone --recursive --shallow-submodules https://github.com/icyzeNGH/LiquidGram-Android.git`
2. Требования: JDK 17, Android SDK (platform android-36/37.0, build-tools 36.0.0, NDK 29.0.14206865, CMake), Python 3.11 на машине сборки.
3. Скопировать `API_KEYS.example` в `API_KEYS` (можно вписать свои `APP_ID`/`APP_HASH` с https://my.telegram.org), создать свой keystore:
   `keytool -genkeypair -v -keystore TMessagesProj/config/exteraGram.jks -alias liquidgram -keyalg RSA -keysize 2048 -validity 10000`
   и прописать пароли в `API_KEYS`. В `local.properties` указать `sdk.dir` и `python.build` (путь к `python.exe` версии 3.11).
4. Собрать:
   `./gradlew :TMessagesProj:assembleFullArm64Debug --console=plain`

## Автообновление и выпуск релизов

Приложение запрашивает `https://api.github.com/repos/icyzeNGH/LiquidGram-Android/releases/latest`, ищет среди ассетов `.apk` (предпочитает имя с `arm64`) и сравнивает версию тега (`vX.Y.Z`) с `versionName`.

Выпуск нового релиза одной командой (нужен `gh` CLI, авторизованный через `gh auth login`):
```
python Tools/publish_android_release.py --version 0.7.8 --notes "Что нового в версии"
```
Скрипт сам поднимет `APP_VERSION_NAME` в `gradle.properties`, соберёт `assembleFullArm64Debug`, скопирует APK под именем `LiquidGram-<версия>-android-arm64.apk`, создаст GitHub-релиз `vX.Y.Z` и загрузит APK (флаг `--commit` дополнительно закоммитит подъём версии и отправит push). Клиенты с версии `0.7.7+` сами скачают этот APK и предложат установить его одной кнопкой.

Подпись: для автообновления поверх предыдущей версии все релизы должны подписываться одним и тем же keystore (`TMessagesProj/config/exteraGram.jks`). Первый переход пользователя с предыдущей тестовой сборки `0.7.6` на `0.7.7` нужно установить вручную один раз (тот же keystore `liquidgram`).
