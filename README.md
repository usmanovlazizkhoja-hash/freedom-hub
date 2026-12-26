# Freedom Hub

Любимые сервисы в одном приложении. Если сайт закрыт в вашей сети, он открывается через свой сервер в другой стране.
Полное описание: [проспект 4.0](https://claude.ai/artifact/QwcG4ta5CH67GDe2iQYZWB).
Как поставить сервер: [инструкция](https://claude.ai/artifact/5bmvnwjHBBBddVyFhD7EAt).

| Папка | Что внутри |
| --- | --- |
| `ios` | Приложение для iPhone (iOS 17 и новее, SwiftUI, WKWebView) |
| `android` | Приложение для Android (10 и новее, Kotlin, Compose, Android WebView) |
| `node` | Программа сервера на Go |
| `server` | Установка сервера одним текстом и страница с кодом для телефона |

## Файл для iPhone

После каждого изменения GitHub проверяет код на Mac и кладёт `Freedom-Hub.ipa` в раздел
Releases, выпуск `iphone-build`. Файл без подписи: её ставит Sideloadly при установке.

Собрать самому на Mac: `cd ios && brew install xcodegen && xcodegen generate`, затем открыть проект в Xcode.

## Файл для Android

`cd android && ./gradlew assembleRelease`. Чтобы новая версия встала поверх старой, нужен тот же ключ подписи:
переменные `HUB_KEYSTORE` и `HUB_KEYSTORE_PASSWORD`. Ключа в репозитории нет.

## Сервер

`server/build.sh ПАПКА` собирает `Freedom-Hub-Server.html`. Эта страница создаёт ключ, даёт текст для хостинга
и показывает код для телефона. Текст содержит исходники программы: сервер собирает её сам.

Сервер пускает только людей из `/etc/freedomhub/users.txt`, не ходит во внутренние сети, не расшифровывает
трафик и не записывает названия сайтов. Сертификат на свой IP-адрес он получает у Let's Encrypt и продлевает сам.
Журнал: `journalctl -u freedomhub`, установка: `http://АДРЕС`, пока она идёт, и `/var/lib/freedomhub-install/index.html`.

Проверки приложений собирают сервер с `-tags hubtest`: такой пишет в журнал адреса и пускает на
локальные сайты. Для людей его собирать нельзя. Сайт для проверок лежит в `ios/TestSite`.
