# Fallback для DeepL Free / Developer ключа

На скриншоте ключ заканчивается на `:fx`. Это DeepL API Free key.

Что это значит:

- для обычного Text API нужен endpoint `https://api-free.deepl.com`;
- DeepL Voice API требует платную DeepL API подписку с Voice access;
- поэтому Voice session может возвращать ошибку, даже если лимит символов почти не использован.

## Что сделано

Backend теперь автоматически выбирает endpoint:

- `:fx` key -> `https://api-free.deepl.com`;
- обычный paid key -> `https://api.deepl.com`.

В Android добавлен fallback:

```text
Android SpeechRecognizer -> backend /api/deepl/translate -> DeepL Text API -> Android TTS
```

То есть приложение сначала пробует DeepL Voice. Если Voice недоступен, оно переключается на системное распознавание речи и обычный текстовый перевод.

## Как проверить fallback

1. Перезапустить backend.
2. Переустановить приложение через Android Studio `Run app`.
3. Нажать `Start`.
4. Если Voice API недоступен, на экране появится сообщение про fallback.
5. Сказать короткую фразу.
6. Дождаться завершения фразы.
7. Текст должен появиться в `Сказано`, перевод - в `Перевод`, затем TTS озвучит перевод.

Fallback не такой быстрый, как DeepL Voice streaming, но он позволяет получить рабочий функционал на текущем ключе.
