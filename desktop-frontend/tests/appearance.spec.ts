import { test, expect } from "@playwright/test";

test("sidebar stays within its bounds and notes expand from and return to the selected card", async ({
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
  const between = (width: number) => width > 60 && width < 228;
  expect(close.some(between)).toBe(true);
  expect(close.every((w, i) => w >= 60 && w <= (close[i - 1] ?? 228))).toBe(
    true,
  );
  expect(close.at(-1)).toBe(60);
  const open = await widths(toggle, "aside");
  expect(open.some(between)).toBe(true);
  expect(open.every((w, i) => w <= 228 && w >= (open[i - 1] ?? 60))).toBe(true);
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

test("settings have separate surfaces, local feedback and immediately readable options", async ({
  page,
}) => {
  await page.emulateMedia({ reducedMotion: "no-preference" });
  await page.route("http://127.0.0.1:8765/**", (route) => route.abort());
  await page.goto("/");
  await page.getByRole("button", { name: "Settings", exact: true }).click();
  const group = page.locator(".prefs .managementRows").first();
  await expect(group).toHaveCSS("background-color", "rgba(0, 0, 0, 0)");
  const rows = group.locator(":scope > *");
  await expect(rows.first()).toHaveCSS("border-top-left-radius", "12px");
  await expect(rows.first()).toHaveCSS("border-bottom-left-radius", "4px");
  await expect(rows.last()).toHaveCSS("border-bottom-right-radius", "12px");
  await expect(rows.first()).toHaveCSS("border-width", "0px");
  const palette = page.getByLabel("Color scheme");
  const background = (el: Element) => getComputedStyle(el).backgroundColor;
  await palette.hover();
  const neighbor = await rows.last().evaluate(background);
  const initial = await palette.evaluate(background);
  await page.mouse.down();
  await expect(palette).not.toHaveCSS("background-color", initial);
  await expect(rows.last()).toHaveCSS("background-color", neighbor);
  await expect(group).toHaveCSS("transform", "none");
  await page.mouse.up();
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await expect(page.getByRole("combobox")).toHaveCount(0);
  await expect(page.locator(".choiceRow").last()).toHaveCSS("opacity", "1");
  await page.getByRole("radio", { name: /Mocha/ }).check();
  await expect(page.getByRole("radio", { name: /Mocha/ })).toBeChecked();
  await page.keyboard.press("Escape");
  await expect(palette).toBeFocused();
  await expect(palette).toContainText("Catppuccin Mocha");
  await page.emulateMedia({ reducedMotion: "reduce" });
  await expect(rows.first()).toHaveCSS("transition-duration", "0s");
  await palette.click();
  await page.getByRole("radio", { name: /Latte/ }).check();
  await page.keyboard.press("Alt+ArrowLeft");
  await expect(palette).toContainText("Catppuccin Latte");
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
        await page.getByRole("radio", { name: `Catppuccin ${name}` }).click();
        await page.keyboard.press("Escape");
        await expect(palette).toContainText(name);
        await expect(root).toHaveClass(name === "Latte" ? "" : "dark");
      }
      const accent = page.getByLabel("Accent color");
      await accent.click();
      await expect(page.getByRole("radio")).toHaveCount(14);
      await page.getByRole("radio", { name: "Teal" }).click();
      await page.keyboard.press("Escape");
      await expect(page.locator(".swatch")).toHaveCSS(
        "background-color",
        "rgb(148, 226, 213)",
      );
      await page.reload();
      await page.getByRole("button", { name: "Settings", exact: true }).click();
      await expect(accent).toContainText("Teal");
      await expect(palette).toContainText("Mocha");
      await expect(page.locator(".management").first()).toHaveCSS(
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
      await page.getByRole("radio", { name: /Windows/ }).click();
      await page.keyboard.press("Escape");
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
