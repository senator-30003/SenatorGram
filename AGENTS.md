# AGENTS.md

Инструкции для AI-агентов и контрибьюторов, работающих с репозиторием **senatorGram**.

## Что это за проект

- Telegram-клиент для Android на базе **exteraGram 13.2.2** (snapshot upstream `b4d852f4`).
- Свой пакет `org.senator.gram`, имя senatorGram, своя иконка и свой `api_id`.
- Основной язык — Java, часть кода — Kotlin. Сборка Gradle + CMake/NDK.
- Лицензия GPL-3.0-or-later + `ADDITIONAL_TERMS.md`. Авторство exteraGram сохраняется,
  имя/логотип exteraGram в интерфейсе не используются.
- Позиция по приватности: поведение как у официального клиента — ничего не скрывается
  от собеседников, история удалённых/изменённых сообщений не сохраняется.

## Карта репозитория

- `TMessagesProj/src/main/java/org/telegram/` — база Telegram (не переписывать без нужды).
- `TMessagesProj/src/main/java/com/exteragram/messenger/` — код exteraGram и все
  доработки senatorGram:
  - `ExteraConfig.kt` — настройки (делегаты `BooleanPref`, `StringPref` и т.п.);
  - `preferences/` — экраны настроек (`BasePreferencesActivity`, `OtherPreferencesActivity`,
    `TranscriptionPreferencesActivity`);
  - `speech/` — локальная расшифровка (Vosk): `VoiceRecognitionController`,
    `LiveVoiceTranscriber`, `recognizers/`, `ui/RecognitionModelDialogs`;
  - `ai/`, `export/`, `icons/`, `appicons/` — остальные подсистемы exteraGram.
- `TMessagesProj/src/main/res/values/extera.xml` — строки exteraGram/senatorGram
  **на английском (default)**; `values-ru/extera.xml` — русские переводы.
- `TMessagesProj/src/main/res-appicons/` — иконки приложения (в т.ч. набор exteraGram).
- `TMessagesProj/jni/` — нативный код, сабмодули (ffmpeg, libvpx, dav1d, tlottie и др.).
- `gradle.properties` — `APP_VERSION_CODE`, `APP_VERSION_NAME`, `APP_PACKAGE`.
- `.github/workflows/build.yml` — сборка APK; `.github/workflows/notify-test.yml` —
  ручная проверка уведомления в Telegram.

## Сборка

### Основной путь — GitHub Actions

APK собирается workflow **`build-apk`** на каждый пуш (кроме изменений в `**.md` и
`.github/**`) и вручную через `workflow_dispatch`:

- `ubuntu-latest`, JDK 17 (temurin), Android SDK 37 (`platforms;android-37.2` +
  симлинк `android-37`), build-tools 36.0.0, NDK 29.0.14206865, CMake 4.0.3;
- ccache для NDK и кэш Gradle;
- сборка: `./gradlew :TMessagesProj:assembleLiteAfatRelease --no-daemon --stacktrace -Dorg.gradle.jvmargs=-Xmx5g`;
- APK подписывается ключом `TMessagesProj/config/exteraGram.jks`, кладётся в
  Artifacts под именем **`senatorgram-apk`** (файл `SenatorGram-ГГГГММДД-universal.apk`);
- по завершении отправляется уведомление в Telegram (если заданы секреты).

После пуша проверять статус и забирать логи через GitHub API (токен лежит в
`~/.config/opencode/gh_token`, не выводить его в чат/логи):

```sh
T=$(tr -d '[:space:]' < ~/.config/opencode/gh_token)
# последние запуски
curl -s -H "Authorization: Bearer $T" -H "User-Agent: opencode" \
  "https://api.github.com/repos/senator-30003/SenatorGram/actions/runs?per_page=3"
# лог упавшего job (id из предыдущего запроса)
curl -sL -H "Authorization: Bearer $T" -H "User-Agent: opencode" \
  "https://api.github.com/repos/senator-30003/SenatorGram/actions/jobs/<JOB_ID>/logs"
```

### Локальная сборка (только если действительно нужно)

Требуется JDK 17, Android SDK (platform 37, build-tools 36.0.0), NDK 29.0.14206865,
CMake 4.0.3 и сабмодули. Рекомендуется 16 ГБ RAM и ~30–40 ГБ диска: нативная
компиляция тяжёлая (первая сборка 20–60+ минут). Локальный клон может быть shallow
и без сабмодулей — тогда:

```sh
git submodule update --init --recursive --depth 1
```

В корне нужен `API_KEYS` (см. шаг «Signing key and API keys» в workflow) и ключ
`TMessagesProj/config/exteraGram.jks`. `API_KEYS`, keystore и `build/` в git не коммитить.

## Секреты

Используются секреты репозитория: `TG_API_ID`, `TG_API_HASH`, `SIGNING_KEYSTORE_B64`
(постоянный ключ подписи), `TG_BOT_TOKEN`, `TG_BOT_CHAT`. Без `TG_API_ID/HASH`
сборка идёт на публичном ключе Telegram — так делать не надо. Секреты никогда не
печатать и не коммитить.

Пуш из агентского окружения (токен не сохраняется в remote URL):

```sh
printf '#!/bin/sh\ncase "$1" in *Username*) echo senator-30003;; *) cat "$HOME/.config/opencode/gh_token";; esac\n' > /tmp/opencode/askpass.sh
chmod +x /tmp/opencode/askpass.sh
GIT_ASKPASS=/tmp/opencode/askpass.sh GIT_TERMINAL_PROMPT=0 git push origin main
```

## Соглашения по коду

- Новые настройки: делегат в `ExteraConfig.kt` → пункт в
  `OtherPreferencesActivity` (enum `OtherItem` + `fillItems` + `onClick`) →
  строки в `values/extera.xml` (английский) и `values-ru/extera.xml` (русский).
  ID пункта в меню — `enumEntry.ordinal + 1`; в `onClick` берётся
  `TrItem.entries.getOrNull(item.id - 1)` (см. `TranscriptionPreferencesActivity`).
- Экраны настроек наследуют `BasePreferencesActivity`: `getTitle(): String`,
  `fillItems(...)`, `onClick(...)`; используйте хелперы `uButton`/`uCheck`.
- Строки: в статическом контексте — `LocaleController.getString(...)`; в
  Activity/Fragment — `getString(...)` (резолвится в `Fragment.getString`).
  Строка обязана быть в **default** `values/extera.xml`, иначе `R.string.*` не
  скомпилируется (переводы в `values-ru` недостаточно).
- Даты/время, размеры и форматирование — через `LocaleController`, а не хардкод.
- XML-ресурсы проверять `xmllint --noout file.xml` (особенно animated-vector).
- В AVD (`animated-vector`) анимируются: `pathData`, `fillAlpha`, `strokeAlpha`,
  `strokeWidth`, `trimPath*` у path; `rotation`, `scaleX/Y`, `translateX/Y`,
  `pivotX/Y` у group. Альфу у group анимировать нельзя — только у path.
- Иконка сплэша — стандартная `res/drawable/etg_splash.xml`, подключается в
  `values-v31/styles.xml`, `values-night/styles.xml`, `values-night-v31/styles.xml`
  через `android:windowSplashScreenAnimatedIcon`. Длительность — `@integer/splash_screen_duration`.
  Своя `senator_splash.xml` убрана, анимация запуска как в exteraGram.
- Настройки разделены: «Настройки exteraGram» (`MainPreferencesActivity`, строка
  `Preferences`, пункт в `SettingsActivity` с id `-1`) и отдельный пункт
  «Настройки senatorGram» (`SenatorPreferencesActivity`, строка `SenatorPreferences`,
  id `-2`). Собственные функции форка (локальный Premium, расшифровка звука/авто- и
  live-расшифровка, огонёк, название устройства) — в `SenatorPreferencesActivity`;
  `OtherPreferencesActivity` снова содержит только exteraGram-разделы (Google,
  экспорт, сброс, удаление аккаунта, донаты).
- Имя устройства в сессиях — настройка `customDeviceModel`, применяется в
  `ConnectionsManager`.
- Расшифровка голосовых работает локально через Vosk (`com.alphacephei:vosk-android`).
  Важно: уровень логов — `LogLevel.WARNINGS` (не `WARNING`), см. историю падений CI.
- Огонёк-стрик рядом с ником — `com/exteragram/messenger/streaks/StreakController.java`:
  SharedPreferences `senator_streaks`, ключ `s<account>_<dialogId>`, значение
  `count,day` (номер локального дня); +1 за день с исходящим сообщением, сброс
  после пропуска, по умолчанию показывается 1. Настройка — `showFlameStreak`.
  Вызов `onOutgoingMessage` — в `SendMessagesHelper.sendMessage(SendMessageParams)`.
  Показ: `DialogCell` (суффикс через `ColoredImageSpan`, `recolorDrawable = false`,
  ширина суффикса вычитается из `ellipsizeWidth` до обрезки ника),
  `ChatAvatarContainer.setTitle(value, scam, fake, ...)` (полная перегрузка, не
  простая — чтобы не цеплять WelcomeMessage), `ProfileActivity` (`nameTextView`).
  Иконка — `res/drawable/senator_flame.xml`, цвет `#FF6B35`.
  Не показывается: архив (`currentDialogFolderId != 0` в `DialogCell`), «Избранное»
  (свой `clientUserId`) и вещательные каналы — это отсекает
  `StreakController.canShowFlame(account, dialogId)`.
- Бейдж `DEV` (оранжевая плашка `#FF6B35` рядом с ником) —
  `com/exteragram/messenger/badges/DevBadgeController.java` (`ReplacementSpan`).
  Показывается только пользователю с username `senator_30003`
  (`UserObject.hasPublicUsername`) в `DialogCell`, `ChatAvatarContainer.setTitle`
  и `ProfileActivity`; в «Избранном» (свой dialogId) скрыт через `canShowInChat`.
  Бейдж идёт перед огоньком; ширина суффикса вычитается из `ellipsizeWidth`.

## Git

- Сообщения коммитов — по-русски, в императиве, с префиксом области:
  `Сборка: ...`, `Расшифровка: ...`, `CI: ...`, `Стартовая анимация: ...`.
  В теле — что и зачем, если изменение неочевидное.
- Автор коммитов: `senator <senator@skam.su>` (настроен в репозитории).
- Ветка одна — `main`; пушить туда можно напрямую.
- Не коммитить: `API_KEYS`, `TMessagesProj/config/*.jks`, `build/`, `out/`, APK,
  локальные модели Vosk, секреты/токены.
- Правки только в `**.md`/`.github/**` не запускают сборку APK (paths-ignore).

## Проверка изменений

1. Юнит-тестов в проекте нет; основной контроль — успешная сборка в Actions.
2. Перед пушем: `xmllint --noout` для изменённых XML, быстрый просмотр diff.
3. После пуша: дождаться завершения `build-apk`, при падении — забрать лог через
   API (см. выше) и исправить. Не считать сборку успешной, пока нет артефакта
   `senatorgram-apk`.
4. В логах CI нормально видеть предупреждения: deprecated API Java/Kotlin,
   `Node.js 20 is deprecated` (actions/cache, checkout, setup-java), C++ `-Wparentheses`.
   Это не причины падения.

## Известные грабли

- `LocaleController.getCurrentLocale()` — не статический: нужно
  `LocaleController.getInstance().getCurrentLocale()`.
- Vosk: `LogLevel.WARNING` не существует, есть `WARNINGS` (падение компиляции
  `compileLiteAfatReleaseJavaWithJavac`).
- AGP ищет `platforms/android-37`, а в SDK платформа лежит как `android-37.2`;
  workflow создаёт симлинк — при обновлении SDK учитывать.
- Ключ подписи: без `SIGNING_KEYSTORE_B64` создаётся одноразовый, и обновления
  поверх предыдущих сборок не ставятся.
- `assembleLiteAfatRelease` — вариант `lite` без Python-рантайма, ABI
  `armeabi-v7a` + `arm64-v8a`.
