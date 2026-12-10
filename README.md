# Senator Gram

Telegram-клиент для Android на базе [exteraGram](https://github.com/exteraSquad/exteraGram)
(**Telegram 13.2.2**, ноябрь 2026) с собственным именем, пакетом и API-ключом.

Это не exteraGram и не связано с его авторами: другой идентификатор пакета
(`org.senator.gram`), другая иконка, другая сборка. Всё, что делает exteraGram —
плагины на Python, темы, иконки, настройки интерфейса — на месте.

## Чем отличается от официального Telegram

Ровно тем же, чем exteraGram и другие клиенты такого рода: дополнительные настройки
интерфейса, темы, плагины. В части приватности поведение как у официального клиента:
ничего не скрывается от собеседников, история удалённых и изменённых сообщений не
сохраняется.

## Сборка

APK собирается в GitHub Actions на каждый пуш (workflow `build-apk`):
`ubuntu-latest`, JDK 17, Android SDK 37, build-tools 36.0.0, NDK 29.0.14206865,
сборка `assembleLiteAfatRelease` — вариант `lite` без Python-рантайма, ABI
`armeabi-v7a` + `arm64-v8a`.

`api_id` и `api_hash` берутся из секретов репозитория `TG_API_ID` и `TG_API_HASH`
(создаются на <https://my.telegram.org> → API development tools). Без них сборка
соберётся на общеизвестном ключе Telegram — так делать не надо, такой клиент легко
попадает под блокировки.

Локальная сборка — как в exteraGram:

```sh
git clone --recursive --shallow-submodules https://github.com/senator-30003/SenatorGram.git
cd SenatorGram
# API_KEYS в корне: APP_ID, APP_HASH, MAPS_V2_API, SIGNING_KEY_*
# ключ: TMessagesProj/config/exteraGram.jks
./gradlew :TMessagesProj:assembleLiteAfatRelease
```

## Установка

Ставится рядом с Telegram и другими клиентами — пакет свой. Подпись самоподписанная,
поэтому поверх другого клиента этот APK не встанет, и наоборот.

## Лицензия

GPL-3.0-or-later, как у exteraGram, вместе с его
[дополнительными условиями](ADDITIONAL_TERMS.md): авторство exteraGram указано в
настройках, имя и логотип проекта не используются. Исходный код Telegram — © Telegram
FZ-LLC и участники Telegram for Android; exteraGram — © его авторы.
