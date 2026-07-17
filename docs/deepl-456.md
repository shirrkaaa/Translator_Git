# DeepL HTTP 456

`456` означает `quota exceeded`.

Что это значит:

- для DeepL API Free: исчерпан месячный лимит;
- для DeepL API Pro: достигнут лимит Cost Control;
- также это может означать, что для текущего ключа/плана недоступен нужный объем использования.

## Быстрая проверка

Запустить backend:

```powershell
cd C:\Users\hanna\Documents\Translator\backend
npm start
```

В новом PowerShell:

```powershell
Invoke-RestMethod -Uri http://127.0.0.1:8787/api/deepl/usage
```

Если снова приходит `456`, проблема не в телефоне и не в приложении. Нужно открыть DeepL account и проверить Usage / Cost Control / Voice API access.

## Что делать

1. Проверить, что в `backend/.env` указан правильный ключ.
2. Если ключ заканчивается на `:fx`, это Free API key. Для него может понадобиться endpoint `https://api-free.deepl.com`, но Voice API может быть недоступен на Free.
3. Проверить лимиты в DeepL account.
4. Проверить доступ к DeepL Voice API для business/API плана.
