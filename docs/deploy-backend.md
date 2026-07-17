# Деплой backend в интернет

Локальный адрес `http://192.168.x.x:8787` нужен только дома. Для использования на улице нужен публичный HTTPS backend:

```text
Телефон -> https://your-backend.example.com -> DeepL
```

## Вариант 1: Render

Render умеет запускать Node.js web service и выдает публичный `onrender.com` URL.

1. Залить проект в GitHub.
2. В Render создать `New -> Web Service`.
3. Подключить репозиторий.
4. Указать:

```text
Root Directory: backend
Build Command: npm install
Start Command: npm start
Health Check Path: /health
```

5. В Environment Variables добавить:

```text
DEEPL_API_KEY=your_deepl_api_key
ALLOWED_ORIGINS=*
```

6. После деплоя Render даст URL вида:

```text
https://live-translator-backend.onrender.com
```

7. В `local.properties` заменить:

```properties
backend.baseUrl=https://live-translator-backend.onrender.com
```

8. В Android Studio нажать `Sync Project with Gradle Files` и `Run app`.

## Вариант 2: Railway

1. Создать Railway project.
2. Подключить GitHub repo.
3. Выбрать backend service.
4. В Variables добавить:

```text
DEEPL_API_KEY=your_deepl_api_key
ALLOWED_ORIGINS=*
```

5. В Settings включить публичный domain.
6. В `local.properties` поставить публичный HTTPS URL Railway.
7. Пересобрать приложение.

## Вариант 3: VPS

На сервере:

```bash
cd backend
npm start
```

Но для реального телефона обязательно поставить HTTPS через Nginx/Caddy/Traefik. Не стоит использовать голый HTTP в продакшене.

## Проверка после деплоя

Открыть на телефоне:

```text
https://your-backend-url/health
```

Должно вернуться:

```json
{
  "ok": true,
  "deeplConfigured": true
}
```

После этого приложение можно использовать вне домашней Wi-Fi сети.
