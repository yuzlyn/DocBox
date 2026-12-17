// Exercise the packaged renderer and native save bridge without touching user files.
import { _electron } from "playwright";
import { mkdtemp, readFile, rm } from "node:fs/promises";
import { join } from "node:path";
import { tmpdir } from "node:os";
import assert from "node:assert/strict";
const dir = await mkdtemp(join(tmpdir(), "docbox-test-"));
const app = await _electron.launch({ args: [".", "--user-data-dir=" + dir] });
try {
  const page = await app.firstWindow();
  await page.route("http://127.0.0.1:8765/api/**", (route) => route.abort());
  // Test the actual host preference before imposing a fixed test language.
  await page.reload();
  await page.locator("main h1").first().waitFor({ timeout: 10000 });
  const language = await page.evaluate(() => window.desktop.systemLanguage());
  if (process.env.DOCBOX_TEST_SYSTEM_LANGUAGE) {
    assert.equal(language, process.env.DOCBOX_TEST_SYSTEM_LANGUAGE);
  }
  const host = new Intl.Locale(language);
  const hostTitle =
    host.language === "fr"
      ? "BoîteDoc"
      : host.language !== "zh"
        ? "DocBox"
        : host.script === "Hans" || (!host.script && host.region === "CN")
          ? "文书匣子"
          : "文書匣子";
  assert.equal(await page.title(), hostTitle);
  assert.equal(await page.locator("header strong").textContent(), hostTitle);
  assert.equal(
    await app.evaluate(({ BrowserWindow }) =>
      BrowserWindow.getAllWindows()[0].getTitle(),
    ),
    hostTitle,
  );
  console.log("System language and window title:", language, hostTitle);
  await page.addInitScript(() =>
    localStorage.setItem(
      "sample:settings",
      JSON.stringify({ language: "zh-TW" }),
    ),
  );
  await page.reload();
  await page
    .locator('header img[src="./docbox.svg"]')
    .evaluate((logo) => logo.decode());
  assert.ok(
    await page
      .locator('link[rel="icon"]')
      .evaluate((link) => link.href.endsWith("/docbox.ico")),
  );
  await page.waitForFunction(() => document.title === "文書匣子");
  assert.equal(
    await app.evaluate(({ BrowserWindow }) =>
      BrowserWindow.getAllWindows()[0].getTitle(),
    ),
    "文書匣子",
  );
  await page.getByRole("button", { name: "設定", exact: true }).click();
  for (const [label, locale, title] of [
    ["語言", "fr-FR", "BoîteDoc"],
    ["Langue", "en-US", "DocBox"],
    ["Language", "zh-CN", "文书匣子"],
    ["语言", "zh-TW", "文書匣子"],
  ]) {
    await page.getByLabel(label, { exact: true }).selectOption(locale);
    await page.waitForFunction((name) => document.title === name, title);
    assert.equal(
      await app.evaluate(({ BrowserWindow }) =>
        BrowserWindow.getAllWindows()[0].getTitle(),
      ),
      title,
    );
  }
  await page.getByRole("button", { name: "所有筆記", exact: true }).click();
  await page.getByText("本週待辦事項", { exact: true }).click();
  await page.getByTitle("分欄預覽").click();
  await page.locator(".prose li").first().waitFor();
  for (const [type, signature] of [
    ["pdf", "%PDF"],
    ["png", "PNG"],
  ]) {
    const path = join(dir, "note." + type);
    await app.evaluate(({ dialog }, filePath) => {
      dialog.showSaveDialog = async () => ({ filePath });
    }, path);
    await page.getByText("匯出", { exact: true }).click();
    await page.getByText(type.toUpperCase(), { exact: true }).click();
    await page.getByText("已匯出至 " + path).waitFor({ timeout: 10000 });
    assert.ok((await readFile(path)).subarray(0, 8).includes(signature));
  }
  console.log("Electron localized titles, PDF and PNG exports passed");
} finally {
  await app.close();
  await rm(dir, { recursive: true, force: true, maxRetries: 3 });
}
