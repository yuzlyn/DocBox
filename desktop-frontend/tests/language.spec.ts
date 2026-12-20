import { test, expect } from "@playwright/test";
const server = "http://127.0.0.1:8765/api/**";

for (const [locale, lang, appName, heading] of [
  ["zh-TW", "zh-TW", "文書匣子", "所有筆記"],
  ["zh-HK", "zh-TW", "文書匣子", "所有筆記"],
  ["zh-CN", "zh-CN", "文书匣子", "所有笔记"],
  ["en-GB", "en-US", "DocBox", "All notes"],
  ["fr-CA", "fr-FR", "BoîteDoc", "Toutes les notes"],
  ["ja-JP", "en-US", "DocBox", "All notes"],
]) {
  test.describe(locale, () => {
    test.use({ locale, viewport: { width: 760, height: 540 } });
    test("system locale, brand and compact window", async ({ page }) => {
      await page.route(server, (r) => r.abort());
      await page.goto("/");
      await expect(page.locator("h1")).toHaveText(heading);
      await expect(page.locator("html")).toHaveAttribute("lang", lang);
      await expect(page).toHaveTitle(appName);
      await expect(page.locator("header strong")).toHaveText(appName);
      if (lang !== "en-US")
        await expect(page.locator("body")).not.toContainText("DocBox");
      if (!lang.startsWith("zh"))
        await expect(page.locator("body")).not.toContainText(/\p{Script=Han}/u);
      expect(
        await page
          .locator("main")
          .evaluate((m) => m.scrollWidth <= m.clientWidth),
      ).toBe(true);
      await page.keyboard.press("Control+n");
      await expect(page.getByRole("dialog")).toBeVisible();
      if (!lang.startsWith("zh"))
        await expect(page.locator("input[name=tag]")).toHaveValue(/^[A-Za-z]/);
    });
  });
}

test("offline language changes persist and preserve edited notes", async ({
  page,
}) => {
  await page.route(server, (r) => r.abort());
  await page.goto("/");
  await page.getByRole("button", { name: "Autumn in Kyoto" }).click();
  await page.locator("textarea").fill("保留原文");
  await page.getByRole("button", { name: "Back to notes" }).click();
  await page.getByRole("button", { name: "Settings" }).click();
  await page.getByRole("button", { name: "About" }).click();
  await expect(page.locator(".prefs h1")).toHaveText("About");
  await expect(page.locator(".prefs > :last-child a")).toHaveAttribute(
    "href",
    "https://github.com/yuzlyn/DocBox",
  );
  await page.keyboard.press("Escape");
  await page.getByLabel("Language").click();
  await page.getByRole("radio", { name: "Français" }).click();
  await expect(page).toHaveTitle("BoîteDoc");
  await page.keyboard.press("Escape");
  await expect(page.getByRole("button", { name: "À propos" })).toBeVisible();
  await page.reload();
  await expect(page.locator("h1")).toHaveText("Toutes les notes");
  await page.getByRole("button", { name: "Autumn in Kyoto" }).click();
  await expect(page.locator("textarea")).toHaveValue("保留原文");
  await page.getByRole("button", { name: "Retour aux notes" }).click();
  await page.getByRole("button", { name: "Paramètres" }).click();
  await page.getByLabel("Langue").click();
  await page.getByRole("radio", { name: "Suivre le système" }).click();
  await expect(page).toHaveTitle("DocBox");
  await page.evaluate(() => {
    Object.defineProperty(navigator, "languages", { value: ["zh-Hant-HK"] });
    window.dispatchEvent(new Event("languagechange"));
  });
  await expect(page).toHaveTitle("文書匣子");
});

test("server settings use enum responses and BCP 47 requests", async ({
  page,
}) => {
  let language = "ZH_CN";
  const requests: string[] = [];
  await page.route(server, async (r) => {
    const request = r.request(),
      path = new URL(request.url()).pathname;
    const headers = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "GET,PATCH,OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type",
    };
    if (request.method() === "OPTIONS")
      return r.fulfill({ headers, status: 204 });
    if (request.method() === "PATCH") {
      const body = request.postDataJSON();
      requests.push(body.language);
      language = body.language.toUpperCase().replace("-", "_");
    }
    const responses: Record<string, unknown> = {
      "/api/settings": { language },
      "/api/notes": [],
      "/api/fonts": { fonts: [] },
      "/api/backgrounds": { files: [] },
      "/api/stats": {
        activity: [],
        rankingRead: [],
        rankingEdit: [],
        totals: { readSeconds: 0, booksRead: 0, docsOpened: 0, editCount: 0 },
      },
      "/api/dictionaries": [],
      "/api/books": { books: [], folders: [] },
    };
    const data = responses[path] ?? {};
    await r.fulfill({ headers, json: { ok: true, data } });
  });
  await page.goto("/");
  await page.getByRole("button", { name: "设置" }).click();
  await expect(page.getByLabel("语言")).toContainText("简体中文");
  await page.getByLabel("语言").click();
  await page.getByRole("radio", { name: "Français" }).click();
  await expect(page).toHaveTitle("BoîteDoc");
  await page.setViewportSize({ width: 760, height: 540 });
  for (const name of [
    "Bibliothèque",
    "Dictionnaire",
    "Statistiques",
    "Paramètres",
  ]) {
    await page.getByRole("button", { name, exact: true }).click();
    await expect(page.locator("h1")).toHaveText(name);
    expect(
      await page
        .locator("main")
        .evaluate((m) => m.scrollWidth <= m.clientWidth),
      name,
    ).toBe(true);
  }
  await page.getByLabel("Langue").click();
  await page.getByRole("radio", { name: "Suivre le système" }).click();
  await expect(page).toHaveTitle("DocBox");
  expect(requests).toEqual(["fr-FR", "system"]);
});
