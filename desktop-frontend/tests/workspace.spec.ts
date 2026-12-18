import { test, expect, type Page } from "@playwright/test";
const button = (p: Page, name: string) =>
  p.getByRole("button", { name, exact: true });
test.use({ locale: "zh-TW" });
const server = "http://127.0.0.1:8765/api/**";
test("the sidebar profile opens separately and saves changes across restarts", async ({
  page,
}) => {
  await page.route(server, (route) => route.abort());
  await page.goto("/");
  await button(page, "設定").click();
  await expect(page.getByLabel("暱稱", { exact: true })).toHaveCount(0);
  await button(page, "本機使用者").click();
  await expect(page.getByRole("heading", { name: "個人資料" })).toBeVisible();
  await expect(button(page, "本機使用者")).toHaveAttribute(
    "aria-current",
    "page",
  );
  await page.getByLabel("暱稱").fill("小雨");
  await page.getByLabel("電子郵件").fill("me@example.com");
  await page.getByLabel("GitHub").fill("rain");
  await button(page, "儲存資料").click();
  await expect(button(page, "小雨")).toBeVisible();
  await page.reload();
  await button(page, "小雨").click();
  await expect(page.getByLabel("電子郵件")).toHaveValue("me@example.com");
  await expect(page.getByLabel("GitHub")).toHaveValue("rain");
  await page.getByLabel("暱稱").clear();
  await button(page, "儲存資料").click();
  await expect(button(page, "本機使用者")).toBeVisible();
});

test("fullscreen keeps all footer tools active and restores the editor", async ({
  page,
}) => {
  await page.emulateMedia({ reducedMotion: "no-preference" });
  await page.route(server, (route) => route.abort());
  await page.goto("/");
  await button(page, "本週待辦事項").click();
  const toggle = button(page, "專注寫作");
  const footer = page.locator(".status");
  const height = (await footer.boundingBox())!.height;
  const sampleTransition = () =>
    page.evaluate(async () => {
      const header = document.querySelector("header")!;
      const editor = document.querySelector(".editor")!;
      const footer = document.querySelector(".status")!;
      const start = performance.now();
      const heights = new Set<number>();
      let aligned = true;
      while (performance.now() - start < 600) {
        await new Promise(requestAnimationFrame);
        const top = header.getBoundingClientRect().bottom;
        if (top > 1 && top < 47) heights.add(Math.round(top));
        if (
          Math.abs(editor.getBoundingClientRect().top - top) > 1 ||
          Math.abs(footer.getBoundingClientRect().bottom - innerHeight) > 1
        )
          aligned = false;
      }
      return { frames: heights.size, aligned };
    });
  const opening = sampleTransition();
  await toggle.click();
  await expect(page.locator("header")).toBeHidden();
  expect((await opening).frames).toBeGreaterThan(1);
  expect((await opening).aligned).toBe(true);
  await expect(toggle).toHaveAttribute("aria-pressed", "true");
  expect((await page.locator(".editor").boundingBox())!.y).toBe(0);
  expect((await footer.boundingBox())!.height).toBe(height);
  await button(page, "本篇排版").click();
  await expect(page.locator(".layoutPanel")).toBeVisible();
  await button(page, "本篇排版").click();
  await button(page, "直排").click();
  await button(page, "分欄預覽").click();
  await expect(page.locator(".prose")).toHaveCSS("writing-mode", "vertical-rl");
  const closing = sampleTransition();
  await toggle.click();
  await expect(page.locator("header")).toBeVisible();
  expect((await closing).frames).toBeGreaterThan(1);
  expect((await closing).aligned).toBe(true);
  await page.emulateMedia({ reducedMotion: "reduce" });
  const immediate = sampleTransition();
  await toggle.click();
  await expect(page.locator("header")).toBeHidden();
  expect((await immediate).frames).toBe(0);
  await page.keyboard.press("Escape");
  await expect(page.getByLabel("筆記標題")).toBeVisible();
});

test("one title bar and one compact footer leave the window to the note", async ({
  page,
}) => {
  await page.emulateMedia({ reducedMotion: "reduce" });
  await page.route(server, (route) => route.abort());
  await page.goto("/");
  await button(page, "本週待辦事項").click();
  await expect(page.locator("header img, header strong")).toHaveCount(0);
  const heading = page.locator("header").getByLabel("筆記標題");
  const title = "旅行日記 · 春天的京都".repeat(8);
  await heading.fill(title);
  const field = page.locator("textarea");
  for (const size of [
    { width: 1360, height: 882 },
    { width: 760, height: 540 },
  ]) {
    await page.setViewportSize(size);
    const back = (await button(page, "返回筆記").boundingBox())!;
    expect(back.x).toBeLessThanOrEqual(16);
    expect((await heading.boundingBox())!.x - back.x - back.width).toBeLessThan(
      20,
    );
    const writing = (await field.boundingBox())!;
    expect(writing.y).toBeLessThanOrEqual(64);
    expect(writing.height).toBeGreaterThanOrEqual(size.height - 110);
    for (const selector of [".editorHead", ".format", ".status"]) {
      expect(
        await page
          .locator(selector)
          .evaluate((row) => row.scrollWidth <= row.clientWidth),
      ).toBe(true);
    }
    expect((await heading.boundingBox())!.height).toBeLessThanOrEqual(30);
    expect((await button(page, "匯出").boundingBox())!.y).toBeLessThan(
      writing.y,
    );
    for (const name of ["粗體", "直排", "本篇排版", "分欄預覽", "專注寫作"]) {
      expect((await button(page, name).boundingBox())!.y).toBeGreaterThan(
        writing.y + writing.height,
      );
    }
  }
  await field.fill("正文");
  await field.selectText();
  await button(page, "粗體").click();
  await expect(field).toHaveValue("**正文**");
  await button(page, "返回筆記").click();
  await expect(page.locator("header img")).toBeVisible();
  await expect(page.locator("header strong")).toHaveText("文書匣子");
  await page.reload();
  await button(page, title).click();
  await expect(heading).toHaveValue(title);
  await expect(field).toHaveValue("**正文**");
});

test("vertical writing, guides, wrapping, Markdown and note overrides survive reopening", async ({
  page,
}) => {
  await page.route(server, (route) => route.abort());
  await page.goto("/");
  await button(page, "設定").click();
  await page.getByLabel("書寫方向").click();
  await page.getByRole("option", { name: "直排" }).click();
  await button(page, "所有筆記").click();
  await button(page, "本週待辦事項").click();
  const field = page.locator("textarea");
  await expect(field).toHaveCSS("writing-mode", "vertical-rl");
  await button(page, "本篇排版").click();
  await page.getByLabel("稿紙輔助線").click();
  await page.getByRole("option", { name: "作文格" }).click();
  await button(page, "本篇排版").click();
  const text =
    "==雨夜==\nH~2~O 與 x^2^ 和 $a+b$\n\n" +
    "靜夜思，床前明月光，疑是地上霜。".repeat(90) +
    "\n末行";
  await field.fill(text);
  await button(page, "分欄預覽").click();
  await expect(page.locator(".prose")).toHaveCSS("writing-mode", "vertical-rl");
  await expect(field).toHaveCSS("background-image", /svg/);
  await expect(page.locator(".lineRuler > div")).toHaveCount(5);
  await expect(page.locator(".prose mark")).toHaveText("雨夜");
  await expect(page.locator(".prose sub")).toHaveText("2");
  await expect(page.locator(".prose sup")).toHaveText("2");
  await expect(page.locator(".prose .katex")).toBeVisible();
  await field.evaluate((element) => {
    element.scrollLeft = 0;
  });
  await field.hover();
  await page.mouse.wheel(0, 250);
  await expect
    .poll(() =>
      page.locator(".panes .prose").evaluate((element) => element.scrollLeft),
    )
    .toBeLessThan(0);
  await button(page, "專注寫作").click();
  await page.keyboard.press("Escape");
  await expect(button(page, "本篇排版")).toBeVisible();
  await button(page, "直排").click();
  await button(page, "返回筆記").click();
  await page.reload();
  await button(page, "本週待辦事項").click();
  await expect(field).toHaveCSS("writing-mode", "horizontal-tb");
  await expect(field).toHaveCSS("background-image", /svg/);
  await expect(field).toHaveValue(text);
});

test("paginated and scrolling books resume in vertical writing", async ({
  page,
}) => {
  const mockData = await mock(page);
  await page.route("**/api/books/chapter?*", (route) =>
    route.fulfill({
      headers: { "Access-Control-Allow-Origin": "*" },
      json: {
        ok: true,
        data: { html: "<p>閱讀進度，測試直排。</p>".repeat(120) },
      },
    }),
  );
  await button(page, "書庫").click();
  await button(page, "書名").click();
  const view = page.locator(".reader .prose");
  await button(page, "下一頁").click();
  await expect
    .poll(() => view.evaluate((element) => element.scrollLeft))
    .toBeGreaterThan(0);
  await button(page, "直排").click();
  await expect(view).toHaveCSS("writing-mode", "vertical-rl");
  await page.keyboard.press("ArrowLeft");
  await expect
    .poll(() => view.evaluate((element) => element.scrollLeft))
    .toBeLessThan(0);
  await button(page, "閱讀設定").click();
  await page.getByLabel("翻頁方式").click();
  await page.getByRole("option", { name: "左右捲動" }).click();
  await expect(view).toHaveCSS("overflow-x", "auto");
  await expect
    .poll(() => view.evaluate((element) => element.scrollLeft))
    .toBeLessThan(0);
  await button(page, "返回書庫").click();
  await expect(page.locator(".books")).toBeVisible();
  expect(
    mockData.calls
      .filter((call) => call.path === "books/progress" && call.method === "PUT")
      .at(-1)?.body.fraction,
  ).toBeGreaterThan(0);
});
test("isolated sample, edit, preview, persistence, search and compact navigation", async ({
  page: p,
}) => {
  await p.route(server, (r) => r.abort());
  await p.goto("/");
  await expect(p.locator(".card")).toHaveCount(9);
  await p.keyboard.press("Control+n");
  await p.getByPlaceholder("未命名筆記").fill("週報");
  await button(p, "建立").click();
  await p.locator("textarea").fill("## 進度\n\n**完成**");
  await button(p, "分欄預覽").click();
  await expect(p.locator(".prose strong")).toHaveText("完成");
  await button(p, "返回筆記").click();
  await p.reload();
  await button(p, "週報").waitFor();
  await p.keyboard.press("Control+k");
  await p.getByPlaceholder("搜尋筆記").fill("週報");
  await expect(p.locator(".card")).toHaveCount(1);
  await button(p, "清單檢視").click();
  await expect(p.locator(".list")).toBeVisible();
  await p.setViewportSize({ width: 760, height: 540 });
  await button(p, "設定").click();
  await p.getByLabel("應用程式主題").click();
  await p.getByRole("option", { name: "深色" }).click();
  await expect(p.locator("html")).toHaveClass("dark");
  await button(p, "所有筆記").click();
  await expect(p.locator(".card")).toHaveCount(10);
  expect(
    await p.locator("main").evaluate((m) => m.scrollWidth <= m.clientWidth),
  ).toBe(true);
  await button(p, "刪除筆記").first().click();
  await button(p, "刪除").click();
  await expect(p.locator(".card")).toHaveCount(9);
});
async function mock(p: Page) {
  const note = {
    id: "測試/筆記 & #1.md",
    title: "測試",
    notebookTag: "課堂",
    content: "原文",
    lastModified: Date.now(),
    createdAt: Date.now(),
  };
  const calls: {
    path: string;
    method: string;
    body: any;
    id: string | null;
  }[] = [];
  let fail = true;
  await p.route(server, async (r) => {
    const req = r.request(),
      url = new URL(req.url()),
      path = url.pathname.slice(5),
      method = req.method(),
      body = req.postDataJSON();
    const headers = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Headers": "Content-Type",
      "Access-Control-Allow-Methods": "GET,PUT,PATCH,POST,DELETE",
    };
    if (method === "OPTIONS") return r.fulfill({ headers, status: 204 });
    calls.push({ path, method, body, id: url.searchParams.get("id") });
    const responses: Record<string, unknown> = {
      health: { version: "test", dataDir: "D:", notesDir: "E:" },
      settings: method === "PATCH" ? body : {},
      fonts: { fonts: [] },
      backgrounds: { files: [] },
      profile: { nickname: "小雨" },
      notes: [note],
      "notes/item":
        method === "PUT"
          ? { state: fail ? "FAILED" : "SAVED", note: { ...note, ...body } }
          : note,
      "notes/draft":
        method === "GET" ? { title: "測試", content: "草稿" } : { saved: true },
      books: {
        books: [{ id: "a", title: "書名", displayName: "a.epub" }],
        folders: [],
      },
      "books/meta": { metadata: { title: "書名" }, chapterCount: 2, toc: [] },
      "books/progress": { progress: { chapter: 1, fraction: 0 } },
      "books/chapter": {
        html:
          "<h1>第" +
          url.searchParams.get("index") +
          "章</h1><script>document.body.remove()</script>",
      },
      dictionaries: [],
      "dictionaries/lookup": {
        hits: [
          {
            info: { id: "test", name: "詞典" },
            entries: [{ headword: "apple", definition: "蘋果" }],
          },
        ],
        suggestions: [],
      },
      stats: {
        totals: { readSeconds: 120, booksRead: 1, docsOpened: 2, editCount: 3 },
        activity: [],
        rankingRead: [],
        rankingEdit: [],
      },
    };
    return r.fulfill({
      headers,
      json: { ok: true, data: responses[path] || {} },
    });
  });
  await p.goto("/");
  await button(p, "測試").waitFor();
  return {
    calls,
    note,
    allow: () => {
      fail = false;
    },
  };
}
test("switch thumb springs across a stationary track", async ({ page }) => {
  await page.emulateMedia({ reducedMotion: "no-preference" });
  await mock(page);
  await button(page, "設定").click();
  const toggle = page.getByRole("switch", { name: "記錄使用統計" });
  await expect(toggle).toBeChecked();
  const track = await toggle.boundingBox();
  const thumb = toggle.locator('[data-slot="halo-switch-thumb"] > span');
  const positions = await thumb.evaluate(async (element) => {
    const samples = [element.getBoundingClientRect().left];
    element.closest<HTMLElement>('[role="switch"]')!.click();
    const start = performance.now();
    while (performance.now() - start < 600) {
      await new Promise(requestAnimationFrame);
      samples.push(element.getBoundingClientRect().left);
    }
    return samples;
  });
  await expect(toggle).not.toBeChecked();
  expect(positions[0]).toBeGreaterThan(positions.at(-1)!);
  expect(Math.min(...positions)).toBeLessThan(positions.at(-1)!);
  expect(await toggle.boundingBox()).toEqual(track);
});
test("health first, encoded id, draft recovery, failed write blocks navigation, retry", async ({
  page: p,
}) => {
  const m = await mock(p);
  expect(m.calls[0].path).toBe("health");
  await button(p, "測試").click();
  await button(p, "恢復草稿").click();
  await expect(p.locator("textarea")).toHaveValue("草稿");
  await button(p, "返回筆記").click();
  await expect(p.getByText("儲存失敗", { exact: true })).toBeVisible();
  expect(m.calls.find((c) => c.path === "notes/item")?.id).toBe(m.note.id);
  m.allow();
  await p.locator("textarea").fill("第二版");
  await button(p, "返回筆記").click();
  await expect(p.locator(".summary")).toHaveText("第二版");
  const writes = m.calls.filter((c) => c.method === "PUT");
  expect(writes.slice(-2).map((c) => c.path)).toEqual([
    "notes/draft",
    "notes/item",
  ]);
  expect(writes.at(-1)?.body.content).toBe("第二版");
});
test("reader resumes and records chapter, lookup and stats", async ({
  page: p,
}) => {
  const m = await mock(p);
  await button(p, "書庫").click();
  await button(p, "書名").click();
  await expect(p.locator(".prose")).toHaveText("第1章");
  await button(p, "上一章").click();
  await expect(p.locator(".prose")).toHaveText("第0章");
  await button(p, "返回書庫").click();
  await expect(p.locator(".books")).toBeVisible();
  expect(
    m.calls.some(
      (c) =>
        c.path === "books/progress" &&
        c.method === "PUT" &&
        c.body.chapter === 0,
    ),
  ).toBe(true);
  await button(p, "詞典").click();
  await p.getByPlaceholder("輸入要查詢的字詞").fill("apple");
  await button(p, "查詢").click();
  await expect(p.getByText("蘋果")).toBeVisible();
  await button(p, "統計").click();
  await expect(p.locator(".heat div")).toHaveCount(90);
});
