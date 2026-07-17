import assert from "node:assert/strict";
import test from "node:test";
import { buildDeepLSessionRequest } from "../src/server.mjs";

test("builds Russian to simplified Chinese session request by default", () => {
  assert.deepEqual(buildDeepLSessionRequest(), {
    source_media_content_type: "audio/pcm;encoding=s16le;rate=16000",
    message_format: "json",
    source_language: "ru",
    source_language_mode: "fixed",
    target_languages: ["zh-HANS"],
  });
});

test("builds Chinese to Russian session request", () => {
  assert.equal(buildDeepLSessionRequest({ direction: "zh-to-ru" }).source_language, "zh");
  assert.deepEqual(
    buildDeepLSessionRequest({ direction: "zh-to-ru" }).target_languages,
    ["ru"]
  );
});

test("allows traditional Chinese target for Russian source", () => {
  assert.deepEqual(
    buildDeepLSessionRequest({
      direction: "ru-to-zh",
      targetLanguage: "zh-HANT",
    }).target_languages,
    ["zh-HANT"]
  );
});

test("rejects unsupported direction", () => {
  assert.throws(
    () => buildDeepLSessionRequest({ direction: "en-to-ru" }),
    /Direction must be ru-to-zh or zh-to-ru/
  );
});
