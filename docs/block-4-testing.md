# Блок 4: тестирование backend-прокси DeepL

## Что проверяем

- DeepL API key не хранится в Android-приложении.
- Backend стартует локально.
- `/health` отвечает.
- `POST /api/deepl/voice/session` создает Voice session.
- Ошибки DeepL возвращаются понятно.
- Направления `ru-to-zh` и `zh-to-ru` формируют корректный request body.

## Шаги

1. Открыть PowerShell.
2. Перейти в папку backend:

```powershell
cd C:\Users\hanna\Documents\Translator\backend
```

3. Указать DeepL key:

```powershell
$env:DEEPL_API_KEY="your_deepl_api_key_here"
```

4. Запустить сервер:

```powershell
npm start
```

5. В новом PowerShell проверить health:

```powershell
Invoke-RestMethod -Uri http://127.0.0.1:8787/health
```

6. Создать сессию русский -> китайский:

```powershell
Invoke-RestMethod `
  -Method Post `
  -Uri http://127.0.0.1:8787/api/deepl/voice/session `
  -ContentType "application/json" `
  -Body '{"direction":"ru-to-zh"}'
```

7. Создать сессию китайский -> русский:

```powershell
Invoke-RestMethod `
  -Method Post `
  -Uri http://127.0.0.1:8787/api/deepl/voice/session `
  -ContentType "application/json" `
  -Body '{"direction":"zh-to-ru"}'
```

## Ожидаемый результат

Успешный ответ содержит:

```json
{
  "streaming_url": "wss://...",
  "token": "...",
  "session_id": "..."
}
```

Если DeepL key неверный или Voice API недоступен на тарифе, backend вернет ошибку `deepl_error` с HTTP-статусом DeepL.

## Проверка без DeepL key

Если запустить backend без `$env:DEEPL_API_KEY`, `/health` должен ответить `deeplConfigured: false`, а создание сессии должно вернуть ошибку `deepl_not_configured`.
