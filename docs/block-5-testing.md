# Блок 5: тестирование DeepL Voice WebSocket

## Что проверяем

- Android-приложение получает Voice session у backend-а.
- WebSocket подключается к DeepL.
- Микрофонные PCM-чанки отправляются в DeepL.
- DeepL возвращает распознанный текст и перевод.
- `Stop` отправляет `end_of_source_media` и закрывает WebSocket.

## Подготовка backend URL для телефона

Физический телефон не может обращаться к `127.0.0.1` компьютера. Нужно указать LAN IP компьютера.

1. На компьютере открыть PowerShell.
2. Узнать IP:

```powershell
ipconfig
```

3. Найти IPv4 адрес Wi-Fi или Ethernet, например `192.168.1.50`.
4. В файле `local.properties` добавить строку:

```properties
backend.baseUrl=http://192.168.1.50:8787
```

5. В Android Studio нажать `Sync Project with Gradle Files`.

## Запуск backend

```powershell
cd C:\Users\hanna\Documents\Translator\backend
$env:DEEPL_API_KEY="your_deepl_api_key_here"
npm start
```

Проверка:

```powershell
Invoke-RestMethod -Uri http://127.0.0.1:8787/health
```

## Проверка на телефоне

1. Компьютер и POCO X6 Pro должны быть в одной Wi-Fi сети.
2. Запустить backend.
3. Запустить приложение через Android Studio `Run app`.
4. Нажать `Start`.
5. В уведомлении должно появиться `Подключение к DeepL`, затем `DeepL подключен`.
6. Сказать короткую фразу по-русски.
7. В уведомлении должен появиться распознанный текст или перевод.
8. Нажать `Stop`.
9. Уведомление исчезает, WebSocket закрывается.

## Если не подключается

- Проверить, что в `local.properties` указан IP компьютера, а не `127.0.0.1`.
- Проверить, что firewall Windows не блокирует порт `8787`.
- Проверить, что backend отвечает с телефона. Для этого можно открыть в браузере телефона:

```text
http://192.168.1.50:8787/health
```

- Проверить, что DeepL key имеет доступ к Voice API.
