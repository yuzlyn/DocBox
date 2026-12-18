import { test, expect } from "@playwright/test";

test("sidebar springs and notes expand from and return to the selected card", async ({
  page,
}) => {
  await page.emulateMedia({ reducedMotion: "no-preference" });
  await page.route("http://127.0.0.1:8765/**", (route) => route.abort());
  await page.goto("/");
  const card = page.locator(".card .open").first();
  await card.waitFor();
  const widths = (button: string, target: string) =>
    page.evaluate(
      async ({ button, target }) => {
        document.querySelector<HTMLElement>(button)!.click();
        const start = performance.now();
        const frames: number[] = [];
        while (performance.now() - start < 550) {
          await new Promise(requestAnimationFrame);
          const node = document.querySelector(target);
          if (node) frames.push(node.getBoundingClientRect().width);
        }
        return frames;
      },
      { button, target },
    );
  const toggle = ".navToggle button";
  const close = await widths(toggle, "aside");
  expect(Math.min(...close)).toBeLessThan(60);
  expect(close.at(-1)).toBe(60);
  const open = await widths(toggle, "aside");
  expect(Math.max(...open)).toBeGreaterThan(228);
  expect(open.at(-1)).toBe(228);
  const surface = '[data-slot="expandable-screen-surface"]';
  const full = page.viewportSize()!.width;
  const intermediate = (width: number) =>
    width > full * 0.35 && width < full * 0.95;
  const entering = await widths(".card .open", surface);
  expect(entering.some(intermediate)).toBe(true);
  expect(entering.at(-1)).toBeCloseTo(full, 0);
  await expect(page.locator(".shell")).toHaveAttribute("inert", "");
  const leaving = await widths(".editorHead button", surface);
  expect(leaving.some(intermediate)).toBe(true);
  await expect(page.locator(".editor")).toHaveCount(0);
  await expect(card).toBeFocused();
  await page.emulateMedia({ reducedMotion: "reduce" });
  await card.click();
  await expect(page.locator(surface)).toHaveCSS("transform", "none");
  await page.locator("textarea").fill("Draft");
  await page.emulateMedia({ reducedMotion: "no-preference" });
  await expect(page.locator("textarea")).toHaveValue("Draft");
});

test("Cult UI staggers cards and select text, then respects reduced motion live", async ({
  page,
}) => {
  await page.emulateMedia({ reducedMotion: "no-preference" });
  await page.route("http://127.0.0.1:8765/**", (route) => route.abort());
  await page.goto("/");
  const card = page.locator('[data-slot="halo-card-surface"]').first();
  await card.waitFor();
  await page.evaluate(() => {
    const observed = new Set<string>();
    const selectors = {
      cards: '.notes [data-slot="halo-card-surface"]',
      options: '[data-slot="halo-select-item"] > div',
      label: '[data-slot="halo-select-value"] > span > span',
    };
    function sample() {
      for (const [name, selector] of Object.entries(selectors)) {
        const elements = document.querySelectorAll(selector);
        if (elements.length < 2) continue;
        const first = Number(getComputedStyle(elements[0]).opacity);
        const last = Number(
          getComputedStyle(elements[elements.length - 1]).opacity,
        );
        if (first > last) observed.add(name);
      }
      document.body.dataset.stagger = [...observed].join(" ");
      if (observed.size < 3) requestAnimationFrame(sample);
    }
    requestAnimationFrame(sample);
  });
  await page.getByRole("button", { name: "List view" }).click();
  const body = page.locator("body");
  await expect(body).toHaveAttribute("data-stagger", /cards/);
  await page.getByRole("button", { name: "Settings", exact: true }).click();
  const palette = page.getByLabel("Color scheme");
  await palette.click();
  await expect(body).toHaveAttribute("data-stagger", /options/);
  await page.getByRole("option", { name: /Mocha/ }).click();
  await expect(body).toHaveAttribute("data-stagger", /label/);
  await expect(palette).toHaveText("Catppuccin Mocha");
  await page.emulateMedia({ reducedMotion: "reduce" });
  await palette.click();
  await expect(
    page.locator('[data-slot="halo-select-item"] > div').last(),
  ).toHaveCSS("opacity", "1");
  await page.getByRole("option", { name: /Latte/ }).click();
  await expect(palette).toHaveText("Catppuccin Latte");
  await expect(
    palette.locator('[data-slot="halo-select-value"] > span'),
  ).toHaveCount(0);
});

for (const deviceScaleFactor of [1, 1.25, 1.5, 2]) {
  test.describe(`${deviceScaleFactor * 100}% display scale`, () => {
    test.use({ deviceScaleFactor, locale: "en-US", colorScheme: "light" });
    test("flat controls and Windows/Catppuccin preferences", async ({
      page,
    }) => {
      await page.route("http://127.0.0.1:8765/**", (route) => route.abort());
      await page.goto("/");
      const root = page.locator("html");
      await page.locator(".notes").waitFor();
      await expect(root).not.toHaveClass(/dark/);
      await page.emulateMedia({ colorScheme: "dark", reducedMotion: "reduce" });
      await expect(root).toHaveClass(/dark/);
      await page.getByRole("button", { name: "Settings", exact: true }).click();
      const palette = page.getByLabel("Color scheme");
      for (const name of ["Latte", "Frappé", "Macchiato", "Mocha"]) {
        await palette.click();
        await page.getByRole("option", { name: `Catppuccin ${name}` }).click();
        await expect(palette).toContainText(name);
        await expect(root).toHaveClass(name === "Latte" ? "" : "dark");
      }
      const accent = page.getByLabel("Accent color");
      await accent.click();
      await expect(page.getByRole("option")).toHaveCount(14);
      await page.getByRole("option", { name: "Teal" }).click();
      await expect(page.locator(".swatch")).toHaveCSS(
        "background-color",
        "rgb(148, 226, 213)",
      );
      await page.reload();
      await page.getByRole("button", { name: "Settings", exact: true }).click();
      await expect(accent).toHaveText("Teal");
      await expect(palette).toContainText("Mocha");
      await expect(page.locator(".panel").first()).toHaveCSS(
        "animation-name",
        "none",
      );
      expect(
        await page.evaluate(() =>
          Array.from(document.querySelectorAll("body *")).some((element) =>
            getComputedStyle(element).backgroundImage.includes("gradient("),
          ),
        ),
      ).toBe(false);
      await palette.click();
      await page.getByRole("option", { name: /Windows/ }).click();
      await page.emulateMedia({ colorScheme: "light" });
      await expect(root).not.toHaveClass(/dark/);
      await expect(accent).toHaveCount(0);
      expect(
        await root.evaluate((element) =>
          element.style.getPropertyValue("--accent"),
        ),
      ).toBe("");
    });
  });
}
