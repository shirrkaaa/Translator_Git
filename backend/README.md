# Live Translator Backend

Backend-прокси для DeepL Voice API. Он нужен, чтобы бизнес-ключ DeepL не попадал в APK.

## Запуск

1. Установить Node.js 20 или новее.
2. Создать файл `.env` в папке `backend` или отредактировать существующий:

```powershell
notepad .env
```

Внутри должно быть:

```text
PORT=8787
DEEPL_API_KEY=your_deepl_api_key_here
DEEPL_API_BASE_URL=https://api.deepl.com
ALLOWED_ORIGINS=*
```

3. Запустить сервер:

```powershell
cd C:\Users\hanna\Documents\Translator\backend
npm start
```

Сервер слушает `http://0.0.0.0:8787`.

## Проверка

```powershell
Invoke-RestMethod -Uri http://127.0.0.1:8787/health
```

Создание DeepL Voice session:

```powershell
Invoke-RestMethod `
  -Method Post `
  -Uri http://127.0.0.1:8787/api/deepl/voice/session `
  -ContentType "application/json" `
  -Body '{"direction":"ru-to-zh"}'
```

## Endpoint

`POST /api/deepl/voice/session`

```json
{
  "direction": "ru-to-zh",
  "sourceLanguageMode": "fixed",
  "targetLanguage": "zh-HANS"
}
```

Направления:

- `ru-to-zh`: русский -> китайский упрощенный
- `zh-to-ru`: китайский -> русский

`targetLanguage` можно использовать для выбора письменности:

- `zh-HANS`: упрощенный китайский
- `zh-HANT`: традиционный китайский

`POST /api/deepl/voice/reconnect`

```json
{
  "token": "latest-one-time-token"
}
```

Этот endpoint понадобится при восстановлении WebSocket-сессии после обрыва сети.
