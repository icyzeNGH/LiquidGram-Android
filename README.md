<div align="center">
  <img src="assets/icon/liquidgram_256.png" width="128" height="128" alt="LiquidGram">
  <h1>LiquidGram Android</h1>
  <p>Неофициальная сборка <strong>LiquidGram</strong> для Android — полный LiquidGlass, живые видео-обои везде и режим призрака на базе <a href="https://github.com/exteraSquad/exteraGram">exteraGram</a> (Telegram 13.2.2).</p>

  <p>
    <img src="https://img.shields.io/badge/version-0.7.7-9B72F2?style=flat-square" alt="version">
    <img src="https://img.shields.io/badge/platform-Android%207.0%2B%20(arm64)-3DDC84?style=flat-square" alt="platform">
    <img src="https://img.shields.io/badge/plugins-exteraGram%20(.plugin)-6C63FF?style=flat-square" alt="plugins">
    <img src="https://img.shields.io/badge/license-GPL--3.0-blue?style=flat-square" alt="license">
  </p>
</div>

## Что внутри

- **Полный LiquidGlass**: панели, шапки, меню, пузыри управления и карточки настроек со стеклянной линзой и рефракцией (`liquid_glass_shader.agsl` от exteraGram). Полупрозрачные строки в духе ПК LiquidGram — в покое ~24% альфы (настраивается слайдером).
- **Живые обои прямо под стеклом**: общий слой живых обоев лежит под интерфейсом и дополнительно рисуется внутрь кадра захвата стекла — линза не просто полупрозрачная, а реально преломляет движущиеся обои. Работает в списках, настройках, профиле и в чатах (включая стеклянную панель ввода).
- **21 встроенная живая видео-обои с ПК LiquidGram** (как в `maw_live_wallpapers.cpp` MawGram, Mixkit 720p MP4): *Неон I–IV*, *Космос I–IV*, *Абстракт I–III*, *Ночной дождь I–II*, *Ночной город*, *Ночные огни*, *Океан I–II*, *Волны*, *Прибой*, *Зимний снег*, *Огонь и искры*. Есть превью, русские названия и группы по темам. Видео играет сразу потоком без звука и по кругу, а в фоне скачивается в локальный MP4-кэш — после скачивания работает офлайн. Также можно выбрать своё видео (MP4/WebM) или GIF/WebP.
- **Режим призрака**: сервер не получает квитанции прочтения (`messages.readHistory`, `channels.readHistory`, `readMessageContents`), статус «печатает…» (загрузка файлов не затрагивается), переход в онлайн и просмотры историй (`stories.readStories`). Локально непрочитанные сбрасываются как обычно. При выключении режима онлайн-статус сразу возвращается. Быстрый тумблер — прямо в главных настройках, детальные — вверху настроек LiquidGram.
- **Ребрендинг**: название **LiquidGram**, фирменная иконка капли из `assets/icon/`, фиолетовый акцент по умолчанию (`#9B72F2`), «Фоны профилей» (`profile_gradients`) выключены по умолчанию — аналог `margy_profile_gradients=false` на ПК.
- **Плагины exteraGram**: встроенный Python 3.11 (Chaquopy) и движок плагинов `.plugin` — открываются через *Настройки LiquidGram → Плагины exteraGram*.
- **Собственный автоапдейтер**: проверяет релизы этого репозитория [`icyzeNGH/LiquidGram-Android`](https://github.com/icyzeNGH/LiquidGram-Android/releases). Автопроверка при запуске и автоскачивание APK в фоне включены по умолчанию — вам остаётся нажать одну кнопку **«Установить»**.

## Скачать

Готовые APK лежат в разделе [Releases](https://github.com/icyzeNGH/LiquidGram-Android/releases/latest):

| Файл | Описание |
|---|---|
| [`LiquidGram-0.7.7-android-arm64.apk`](https://github.com/icyzeNGH/LiquidGram-Android/releases/download/v0.7.7/LiquidGram-0.7.7-android-arm64.apk) | Android 7.0+ (`minSdk 24`), архитектура `arm64-v8a`, flavor `full` (плагины Python включены). |

> **Как поставить:** откройте прямую ссылку на `.apk` **на телефоне** (например, переслав её себе в Избранное Telegram) или скачайте файл и откройте его в проводнике телефона. На запрос системы разрешите «Установку из неизвестных источников» для браузера/файлового менеджера. APK от ПК на компьютере не запускается — это установщик для Android.
>
> Сборка `0.7.7` подписана тем же ключом, что и предыдущая тестовая сборка `0.7.6`, поэтому встаёт поверх неё без удаления аккаунта и чатов.

## Автообновление

Встроенный апдейтер (`Настройки LiquidGram → EXTERAGRAM ПЛАГИНЫ И ОБНОВЛЕНИЯ`) запрашивает `https://api.github.com/repos/icyzeNGH/LiquidGram-Android/releases/latest` (если релизов ещё нет — список `releases`) и сравнивает тег `vX.Y.Z` с текущей версией `versionName`:

- **Автопроверка** срабатывает при запуске приложения (не чаще раза в 4 часа, не раньше чем через 7 секунд после старта UI).
- **Автоскачивание** загружает новый APK в фоне самостоятельно, без клика «Скачать». Скачанный файл запоминается — если закрыть диалог, при следующем проверке скачивать заново не нужно.
- Когда APK уже скачан, показывается диалог **«Обновление скачано → Установить»**, который сразу открывает системный установщик Android. Старое скачанное APK удаляется после обновления версии.
- Ручная кнопка **«Проверить обновления»** показывает описание релиза (`body`) и прогресс скачивания. Штатная кнопка проверки обновлений exteraGram (`LaunchActivity.checkAppUpdate`) также перенаправлена сюда — клиент никогда не предложит установить поверх себя оригинальный exteraGram.

Чтобы выпустить обновление, опубликуйте GitHub-релиз с тегом `vX.Y.Z` выше текущей версии и приложите ассет с расширением `.apk` (рекомендуемое имя — `LiquidGram-<версия>-android-arm64.apk`). Все релизы должны подписываться **одним и тем же keystore**. Релиз не должен быть черновиком (draft), иначе `releases/latest` его не увидит.

## Настройки

Параметры LiquidGram хранятся в `SharedPreferences` файле `liquidgram_prefs` (аналог `tdata/extera.json` на ПК):

| Ключ | По умолчанию | Что делает |
|---|---|---|
| `full_glass` | `true` | Полный LiquidGlass (принудительно включает blur и линзу, прозрачный тинт панелей) |
| `glass_tint_alpha` | `0.28` | Плотность стеклянной подложки (меньше — прозрачнее) |
| `row_alpha_idle` | `0.24` | Альфа карточек и строк (24% как на ПК) |
| `live_wallpaper_everywhere` | `true` | Живые обои на всех экранах под интерфейсом |
| `live_wallpaper_in_chats` | `true` | Живые обои в чатах и под стеклом панели ввода |
| `wallpaper_type` / `wallpaper_uri` | `preset` | Тип источника: `preset`, `video`, `gif` и ссылка/URI на источник |
| `wallpaper_preset` | `0` | Индекс встроенного градиентного пресета (0 — Liquid Violet) |
| `wallpaper_dim` | `0.35` | Контрастная вуаль поверх обоев для читаемости текста |
| `wallpaper_fps` | `15` | Частота обновления захвата стекла под обоями |
| `profile_gradients` | `false` | Фоны/градиенты профилей (аналог `margy_profile_gradients`) |
| `accent_color` | `#9B72F2` | Акцентный цвет интерфейса |
| `ghost_mode` | `false` | Мастер-переключатель режима призрака |
| `ghost_block_read` / `ghost_block_typing` / `ghost_block_online` / `ghost_block_stories` | `true` | Под-режимы призрака (работают при включённом `ghost_mode`) |
| `auto_check_updates` / `auto_download_updates` | `true` | Автопроверка и автоскачивание обновлений |

## Сборка

Требования: Windows x64 (или Linux), JDK 17, Android SDK (`platforms;android-36` / `android-37.0`, `build-tools;36.0.0`, NDK `29.0.14206865`, CMake), Python **3.11** для Chaquopy (на машине сборки) и Git с подмодулями.

```bash
git clone https://github.com/icyzeNGH/LiquidGram-Android.git
cd LiquidGram-Android
git submodule update --init --recursive --depth 1
```

1. Скопировать `API_KEYS.example` в `API_KEYS` и указать ключи Telegram API (свои с https://my.telegram.org — в примере публичные ключи Forkgram, как в открытых сборках). Значения файла не коммитятся (`.gitignore`).
2. Создать свой keystore в `TMessagesProj/config/exteraGram.jks` и прописать пароли/alias в `API_KEYS` (сохраняйте keystore — им подписываются будущие автообновления):

```powershell
keytool -genkeypair -v -keystore TMessagesProj/config/exteraGram.jks -alias liquidgram -keyalg RSA -keysize 2048 -validity 10000
```

3. В `local.properties` (не коммитится) указать пути прямыми слэшами:
   ```properties
   sdk.dir=D:/path/to/Android/Sdk
   python.build=D:/path/to/python3.11/python.exe
   ```
4. Собрать:
   ```bash
   ./gradlew :TMessagesProj:assembleFullArm64Debug --console=plain
   ```
   APK появится в `TMessagesProj/build/outputs/apk/fullArm64/debug/`.

### Выпуск релиза в одну команду

Если установлен GitHub CLI (`gh`) с авторизацией `gh auth login`, скрипт [`Tools/publish_android_release.py`](Tools/publish_android_release.py) сам поднимет версию в `gradle.properties`, соберёт APK, назовёт его по шаблону и создаст GitHub-релиз с ассетом:

```bash
python Tools/publish_android_release.py --version 0.7.8 --notes "Что нового" --commit
```

## Структура

```
TMessagesProj/.../liquidgram/            все классы LiquidGram:
  LiquidGramConfig.java                  настройки SharedPreferences liquidgram_prefs
  LiquidGlassBridge.java                 связка движка стекла exteraGram и наших фич
  LiquidWallpaperEngine.java / View.java  рендер живых пресетов, видео/GIF и кадр для линзы стекла
  LiquidBuiltInWallpapers.java           21 видео-обои с ПК, кэш MP4 и загрузчик превью
  LiquidVideoWallpapersActivity.java     экран каталога встроенных видео-обоев
  LiquidGhostMode.java                   перехват сетевых запросов для режима призрака
  LiquidGramSettingsActivity.java        экран настроек LiquidGram (стеклянные карточки)
  LiquidGramUpdater.java                 автообновление из GitHub Releases LiquidGram-Android
Tools/publish_android_release.py         сборка + публикация релиза через gh CLI
assets/icon/                             иконки LiquidGram
API_KEYS.example                         шаблон ключей API и подписи
```

## Благодарности и лицензия

Проект основан на [exteraGram](https://github.com/exteraSquad/exteraGram) (GPL-3.0, Telegram for Android), дизайн и встроенные видео-обои перенесены из ПК-версии [LiquidGram](https://github.com/icyzeNGH/LiquidGram) на базе MawGram. Видео-обои предоставляются [Mixkit](https://mixkit.co) (бесплатная лицензия Mixkit Stock Video). Распространяется под **GPL-3.0** (см. `LICENSE` и `ADDITIONAL_TERMS.md`).
