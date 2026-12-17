const {
  app,
  BrowserWindow,
  dialog,
  ipcMain,
  systemPreferences,
} = require("electron");
const { execFile } = require("node:child_process");
const { promisify } = require("node:util");
const path = require("node:path");
const fs = require("node:fs/promises");
const windows = process.platform === "win32";
if (windows) app.setAppUserModelId("com.yuzlyn.docbox.desktop");

// WSLg reports the Linux locale (often C.UTF-8) even on a Chinese desktop.
// Coalesce startup and focus requests so refocusing never spawns a shell per event.
const inWSL = process.platform === "linux" && !!process.env.WSL_DISTRO_NAME;
let preferredLanguage;
let refreshAfter = 0;
function systemLanguage() {
  const fallback = () =>
    app.getPreferredSystemLanguages()[0] || app.getLocale();
  if (!inWSL) return fallback();
  if (Date.now() >= refreshAfter) {
    refreshAfter = Date.now() + 60_000;
    preferredLanguage = promisify(execFile)(
      "powershell.exe",
      [
        "-NoProfile",
        "-NonInteractive",
        "-Command",
        "(Get-WinUserLanguageList)[0].LanguageTag",
      ],
      { timeout: 3000, windowsHide: true },
    ).then(({ stdout }) => stdout.trim() || fallback(), fallback);
  }
  return preferredLanguage;
}

app.whenReady().then(async () => {
  const locales = {
    "zh-TW": require("./src/locales/zh-TW.json"),
    "zh-CN": require("./src/locales/zh-CN.json"),
    "en-US": require("./src/locales/en-US.json"),
    "fr-FR": require("./src/locales/fr-FR.json"),
  };
  let ui = locales["en-US"];
  const initialLanguage = await systemLanguage();
  const win = new BrowserWindow({
    title: "",
    icon: path.join(__dirname, "public", windows ? "docbox.ico" : "docbox.png"),
    width: 1360,
    height: 882,
    minWidth: 760,
    minHeight: 540,
    show: false,
    autoHideMenuBar: true,
    ...(windows && {
      titleBarStyle: "hidden",
      titleBarOverlay: { height: 48, color: "#00000000" },
      backgroundMaterial: "mica",
    }),
    webPreferences: {
      preload: path.join(__dirname, "preload.cjs"),
      additionalArguments: ["--docbox-language=" + initialLanguage],
      contextIsolation: true,
      sandbox: true,
      nodeIntegration: false,
    },
  });
  ipcMain.handle("systemLanguage", systemLanguage);
  ipcMain.on("setLanguage", (_, locale) => {
    if (!Object.hasOwn(locales, locale)) return;
    ui = locales[locale];
    win.setTitle(ui.appName);
  });
  win.webContents.setWindowOpenHandler(() => ({ action: "deny" }));
  win.webContents.on("will-navigate", (e) => e.preventDefault());
  win.webContents.on("will-prevent-unload", (e) => {
    if (
      dialog.showMessageBoxSync(win, {
        type: "warning",
        message: ui.leaveWarning,
        buttons: [ui.keepEditing, ui.discard],
        cancelId: 0,
      }) === 1
    )
      e.preventDefault();
  });
  ipcMain.handle("appearance", (_, dark) => {
    if (windows)
      win.setTitleBarOverlay({ symbolColor: dark ? "#ffffff" : "#202020" });
    return windows ? systemPreferences.getAccentColor().slice(0, 6) : null;
  });
  ipcMain.handle("choose", async (_, type, extensions, multiple) => {
    const result = await dialog.showOpenDialog(win, {
      properties: [
        type === "folder" ? "openDirectory" : "openFile",
        ...(multiple ? ["multiSelections"] : []),
      ],
      filters: extensions.length ? [{ name: ui.appName, extensions }] : [],
    });
    return result.filePaths;
  });
  ipcMain.handle("png", async (_, title, src) => {
    if (typeof src !== "string" || !src.startsWith("data:image/png;base64,"))
      throw Error(ui.imageError);
    const { filePath } = await dialog.showSaveDialog(win, {
      title: ui.exportNote,
      buttonLabel: ui.exportFile,
      defaultPath: path.basename(title) + ".png",
      filters: [{ name: "PNG", extensions: ["png"] }],
    });
    if (filePath)
      await fs.writeFile(filePath, Buffer.from(src.split(",")[1], "base64"));
    return filePath;
  });
  ipcMain.handle("pdf", async (_, title) => {
    const { filePath } = await dialog.showSaveDialog(win, {
      title: ui.exportNote,
      buttonLabel: ui.exportFile,
      defaultPath: path.basename(title) + ".pdf",
      filters: [{ name: "PDF", extensions: ["pdf"] }],
    });
    if (filePath)
      await fs.writeFile(
        filePath,
        await win.webContents.printToPDF({
          printBackground: true,
          pageSize: "A4",
        }),
      );
    return filePath;
  });
  win.once("ready-to-show", () => win.show());
  win.loadFile(path.join(__dirname, "dist/index.html"));
});
app.on("window-all-closed", () => app.quit());
