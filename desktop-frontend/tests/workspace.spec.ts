import { test, expect, type Page } from "@playwright/test";
const button = (p: Page, name: string) =>
  p.getByRole("button", { name, exact: true });
test.use({ locale: "zh-TW" });
const server = "http://127.0.0.1:8765/api/**";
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
  await p.getByLabel("應用程式主題").selectOption("DARK");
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
      settings: {},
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
