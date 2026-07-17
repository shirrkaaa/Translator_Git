import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

loadEnvFile();

const PORT = Number.parseInt(process.env.PORT ?? "8787", 10);
const DEEPL_API_KEY = process.env.DEEPL_API_KEY;
const DEEPL_API_BASE_URL = process.env.DEEPL_API_BASE_URL ?? getDefaultDeepLApiBaseUrl(DEEPL_API_KEY);
const ALLOWED_ORIGINS = process.env.ALLOWED_ORIGINS ?? "*";

export const DIRECTIONS = {
  "ru-to-zh": {
    sourceLanguage: "ru",
    targetLanguage: "zh-HANS",
  },
  "zh-to-ru": {
    sourceLanguage: "zh",
    targetLanguage: "ru",
  },
};

const SOURCE_MEDIA_CONTENT_TYPE = "audio/pcm;encoding=s16le;rate=16000";

function getDefaultDeepLApiBaseUrl(apiKey) {
  return apiKey?.endsWith(":fx") ? "https://api-free.deepl.com" : "https://api.deepl.com";
}

function loadEnvFile() {
  const currentFile = fileURLToPath(import.meta.url);
  const backendRoot = path.resolve(path.dirname(currentFile), "..");
  const envPath = path.join(backendRoot, ".env");

  if (!fs.existsSync(envPath)) return;

  const lines = fs.readFileSync(envPath, "utf8").split(/\r?\n/);
  for (const line of lines) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith("#")) continue;

    const equalsIndex = trimmed.indexOf("=");
    if (equalsIndex === -1) continue;

    const key = trimmed.slice(0, equalsIndex).trim();
    const rawValue = trimmed.slice(equalsIndex + 1).trim();
    const value = rawValue.replace(/^["']|["']$/g, "");

    if (key && process.env[key] === undefined) {
      process.env[key] = value;
    }
  }
}

export function createServer() {
  return http.createServer(async (request, response) => {
    try {
      setCorsHeaders(response);

      if (request.method === "OPTIONS") {
        sendJson(response, 204, null);
        return;
      }

      const url = new URL(request.url ?? "/", `http://${request.headers.host}`);

      if (request.method === "GET" && url.pathname === "/health") {
        sendJson(response, 200, {
          ok: true,
          deeplConfigured: Boolean(DEEPL_API_KEY),
          deeplApiBaseUrl: DEEPL_API_BASE_URL,
        });
        return;
      }

      if (request.method === "GET" && url.pathname === "/api/deepl/usage") {
        await handleDeepLUsage(response);
        return;
      }

      if (request.method === "POST" && url.pathname === "/api/deepl/translate") {
        await handleTextTranslate(request, response);
        return;
      }

      if (request.method === "POST" && url.pathname === "/api/deepl/voice/session") {
        await handleCreateVoiceSession(request, response);
        return;
      }

      if (request.method === "POST" && url.pathname === "/api/deepl/voice/reconnect") {
        await handleReconnectVoiceSession(request, response);
        return;
      }

      sendJson(response, 404, { error: "not_found" });
    } catch (error) {
      if (error instanceof RequestError) {
        sendJson(response, error.statusCode, {
          error: error.code,
          message: error.message,
        });
        return;
      }

      sendJson(response, 500, {
        error: "internal_error",
        message: error instanceof Error ? error.message : "Unknown error",
      });
    }
  });
}

async function handleCreateVoiceSession(request, response) {
  ensureDeepLConfigured();

  const body = await readJsonBody(request);
  const sessionRequest = buildDeepLSessionRequest(body);

  const deeplResponse = await fetch(`${DEEPL_API_BASE_URL}/v3/voice/realtime`, {
    method: "POST",
    headers: {
      "Authorization": `DeepL-Auth-Key ${DEEPL_API_KEY}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify(sessionRequest),
  });

  await forwardDeepLResponse(response, deeplResponse);
}

async function handleDeepLUsage(response) {
  ensureDeepLConfigured();

  const deeplResponse = await fetch(`${DEEPL_API_BASE_URL}/v2/usage`, {
    method: "GET",
    headers: {
      "Authorization": `DeepL-Auth-Key ${DEEPL_API_KEY}`,
    },
  });

  await forwardDeepLResponse(response, deeplResponse);
}

async function handleTextTranslate(request, response) {
  ensureDeepLConfigured();

  const body = await readJsonBody(request);
  const text = typeof body.text === "string" ? body.text.trim() : "";
  const targetLang = typeof body.targetLang === "string" ? body.targetLang.trim() : "";
  const sourceLang = typeof body.sourceLang === "string" ? body.sourceLang.trim() : "";

  if (!text) {
    throw new RequestError(400, "invalid_text", "Field text is required.");
  }

  if (!targetLang) {
    throw new RequestError(400, "invalid_target_lang", "Field targetLang is required.");
  }

  const deeplRequest = {
    text: [text],
    target_lang: normalizeTextTargetLanguage(targetLang),
  };

  const normalizedSourceLang = normalizeTextSourceLanguage(sourceLang);
  if (normalizedSourceLang) {
    deeplRequest.source_lang = normalizedSourceLang;
  }

  const deeplResponse = await fetch(`${DEEPL_API_BASE_URL}/v2/translate`, {
    method: "POST",
    headers: {
      "Authorization": `DeepL-Auth-Key ${DEEPL_API_KEY}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify(deeplRequest),
  });

  await forwardDeepLResponse(response, deeplResponse);
}

async function handleReconnectVoiceSession(request, response) {
  ensureDeepLConfigured();

  const body = await readJsonBody(request);
  const token = typeof body.token === "string" ? body.token.trim() : "";

  if (!token) {
    sendJson(response, 400, {
      error: "invalid_token",
      message: "Field token is required.",
    });
    return;
  }

  const url = new URL(`${DEEPL_API_BASE_URL}/v3/voice/realtime`);
  url.searchParams.set("token", token);

  const deeplResponse = await fetch(url, {
    method: "GET",
    headers: {
      "Authorization": `DeepL-Auth-Key ${DEEPL_API_KEY}`,
    },
  });

  await forwardDeepLResponse(response, deeplResponse);
}

export function buildDeepLSessionRequest(body = {}) {
  const directionKey = typeof body.direction === "string" ? body.direction : "ru-to-zh";
  const direction = DIRECTIONS[directionKey];

  if (!direction) {
    throw new RequestError(
      400,
      "invalid_direction",
      "Direction must be ru-to-zh or zh-to-ru."
    );
  }

  const sourceLanguageMode = body.sourceLanguageMode === "auto" ? "auto" : "fixed";
  const targetLanguage = normalizeTargetLanguage(body.targetLanguage) ?? direction.targetLanguage;

  return {
    source_media_content_type: SOURCE_MEDIA_CONTENT_TYPE,
    message_format: "json",
    source_language: direction.sourceLanguage,
    source_language_mode: sourceLanguageMode,
    target_languages: [targetLanguage],
  };
}

function normalizeTargetLanguage(value) {
  if (value === "zh-HANS" || value === "zh-HANT" || value === "ru") {
    return value;
  }

  return null;
}

function normalizeTextTargetLanguage(value) {
  if (value === "zh-HANS" || value === "ZH-HANS" || value === "ZH") {
    return "ZH-HANS";
  }

  if (value === "zh-HANT" || value === "ZH-HANT") {
    return "ZH-HANT";
  }

  if (value === "ru" || value === "RU") {
    return "RU";
  }

  return value.toUpperCase();
}

function normalizeTextSourceLanguage(value) {
  if (!value) return null;

  if (value === "zh" || value === "zh-CN" || value === "ZH" || value === "ZH-HANS") {
    return "ZH";
  }

  if (value === "ru" || value === "RU") {
    return "RU";
  }

  return value.toUpperCase();
}

async function forwardDeepLResponse(response, deeplResponse) {
  const responseText = await deeplResponse.text();
  const parsedBody = parseJsonOrNull(responseText);

  if (!deeplResponse.ok) {
    const normalizedError = normalizeDeepLError(deeplResponse.status, parsedBody ?? responseText);
    sendJson(response, deeplResponse.status, {
      error: normalizedError.code,
      message: normalizedError.message,
      status: deeplResponse.status,
      details: parsedBody ?? responseText,
    });
    return;
  }

  sendJson(response, deeplResponse.status, parsedBody ?? {});
}

async function readJsonBody(request) {
  const chunks = [];

  for await (const chunk of request) {
    chunks.push(chunk);
  }

  const rawBody = Buffer.concat(chunks).toString("utf8").trim();
  if (!rawBody) return {};

  try {
    return JSON.parse(rawBody);
  } catch {
    throw new RequestError(400, "invalid_json", "Request body must be valid JSON.");
  }
}

function parseJsonOrNull(value) {
  try {
    return JSON.parse(value);
  } catch {
    return null;
  }
}

function normalizeDeepLError(status, details) {
  if (status === 456) {
    return {
      code: "deepl_quota_exceeded",
      message:
        "DeepL quota exceeded. Check your DeepL usage or Cost Control limit.",
    };
  }

  if (status === 403) {
    return {
      code: "deepl_forbidden",
      message:
        "DeepL rejected the request. Check the API key, endpoint, and Voice API access.",
    };
  }

  if (status === 401) {
    return {
      code: "deepl_unauthorized",
      message: "DeepL API key is invalid or missing.",
    };
  }

  return {
    code: "deepl_error",
    message:
      typeof details === "string" && details
        ? details
        : `DeepL returned HTTP ${status}.`,
  };
}

function ensureDeepLConfigured() {
  if (!DEEPL_API_KEY) {
    throw new RequestError(
      500,
      "deepl_not_configured",
      "DEEPL_API_KEY environment variable is not configured."
    );
  }
}

function setCorsHeaders(response) {
  response.setHeader("Access-Control-Allow-Origin", ALLOWED_ORIGINS);
  response.setHeader("Access-Control-Allow-Methods", "GET,POST,OPTIONS");
  response.setHeader("Access-Control-Allow-Headers", "Content-Type");
}

function sendJson(response, statusCode, payload) {
  response.statusCode = statusCode;

  if (payload === null) {
    response.end();
    return;
  }

  response.setHeader("Content-Type", "application/json; charset=utf-8");
  response.end(JSON.stringify(payload));
}

class RequestError extends Error {
  constructor(statusCode, code, message) {
    super(message);
    this.statusCode = statusCode;
    this.code = code;
  }
}

process.on("uncaughtException", (error) => {
  console.error(error);
  process.exitCode = 1;
});

if (fileURLToPath(import.meta.url) === process.argv[1]) {
  const server = createServer();
  server.listen(PORT, "0.0.0.0", () => {
    console.log(`Live Translator backend listening on http://0.0.0.0:${PORT}`);
  });
}
