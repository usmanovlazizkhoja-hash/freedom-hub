# Freedom Hub

Любимые сайты в одном приложении, у каждого свой отдельный вход.
Полное описание: [проспект 4.0](https://claude.ai/artifact/QwcG4ta5CH67GDe2iQYZWB).

| Папка | Что внутри |
| --- | --- |
| `ios` | Приложение для iPhone (iOS 17 и новее, SwiftUI, WKWebView) |
| `node` | Сетевой узел на Go, пока только для испытаний |

## Файл для iPhone

После каждого изменения GitHub проверяет код на Mac и кладёт `Freedom-Hub.ipa` в раздел
Releases, выпуск `iphone-build`. Файл без подписи: её ставит Sideloadly при установке.

Собрать самому на Mac: `cd ios && brew install xcodegen && xcodegen generate`, затем открыть проект в Xcode.

## Сетевой узел

```
cd node && go build
./node newkey anna        # ключ для приложения и строка для users.txt
./node -users users.txt -cert server.crt -key server.key -listen :8443
```

Узел пускает только людей из `users.txt`, не ходит во внутренние сети, не расшифровывает
трафик и не записывает названия сайтов.

Проверки приложения собирают узел с `-tags hubtest`: такой узел пишет в журнал адреса и пускает на
локальные сайты. Для людей его собирать нельзя. Сайт для проверок лежит в `ios/TestSite`.
