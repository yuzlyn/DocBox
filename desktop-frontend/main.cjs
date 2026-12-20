const {
  app,
  BrowserWindow,
  dialog,
  ipcMain,
  screen,
  shell,
  systemPreferences,
} = require("electron");
const { execFile } = require("node:child_process");
const { promisify } = require("node:util");
const path = require("node:path");
const fs = require("node:fs/promises");
const { startBackend } = require("./backend.cjs");
const { homepage } = require("./package.json");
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

function backendError(error) {
  dialog.showErrorBox("DocBox", error.message);
  app.quit();
}

if (app.isPackaged && !app.requestSingleInstanceLock()) app.quit();
else
  app
    .whenReady()
    .then(async () => {
      const backend = app.isPackaged
        ? await startBackend(app, backendError)
        : null;
      const locales = {
        "zh-TW": require("./src/locales/zh-TW.json"),
        "zh-CN": require("./src/locales/zh-CN.json"),
        "en-US": require("./src/locales/en-US.json"),
        "fr-FR": require("./src/locales/fr-FR.json"),
      };
      let ui = locales["en-US"];
      const initialLanguage = await systemLanguage();
      const displayId = process.env.DOCBOX_INACTIVE_DISPLAY;
      const target =
        displayId &&
        screen
          .getAllDisplays()
          .find((display) => String(display.id) === displayId)?.workArea;
      if (displayId && (!target || target.width < 824 || target.height < 604))
        return app.quit();
      const width = target ? Math.min(1360, target.width - 64) : 1360;
      const height = target ? Math.min(882, target.height - 64) : 882;
      const win = new BrowserWindow({
        title: "",
        icon: path.join(
          __dirname,
          "public",
          windows ? "docbox.ico" : "docbox.png",
        ),
        width,
        height,
        ...(target && {
          x: target.x + Math.floor((target.width - width) / 2),
          y: target.y + Math.floor((target.height - height) / 2),
        }),
        minWidth: 760,
        minHeight: 540,
        show: false,
        autoHideMenuBar: true,
        ...(windows && {
          titleBarStyle: "hidden",
          titleBarOverlay: { height: 48, color: "#00000000" },
        }),
        webPreferences: {
          preload: path.join(__dirname, "preload.cjs"),
          additionalArguments: [
            "--docbox-language=" + initialLanguage,
            ...(backend ? ["--docbox-port=" + backend.port] : []),
          ],
          contextIsolation: true,
          sandbox: true,
          nodeIntegration: false,
        },
      });
      const pendingFiles = [];
      let listening = false;
      function receiveFiles(args) {
        for (const file of args.slice(1)) {
          if (
            !path.isAbsolute(file) ||
            !/\.(md|markdown|txt|docx|pdf|html?|epub|mobi|prc|azw3?|fb2)$/i.test(
              file,
            )
          )
            continue;
          if (listening) win.webContents.send("openFile", file);
          else pendingFiles.push(file);
        }
      }
      if (app.isPackaged) receiveFiles(process.argv);
      ipcMain.on("listenFiles", (event) => {
        if (event.sender !== win.webContents) return;
        listening = true;
        for (const file of pendingFiles.splice(0))
          win.webContents.send("openFile", file);
      });
      app.on("second-instance", (_, args) => {
        receiveFiles(args);
        if (win.isMinimized()) win.restore();
        win.focus();
      });
      if (backend) {
        const prefix = `http://127.0.0.1:${backend.port}/api/`;
        win.webContents.session.webRequest.onBeforeSendHeaders(
          (details, callback) => {
            if (
              !win.isDestroyed() &&
              details.webContentsId === win.webContents.id &&
              details.url.startsWith(prefix)
            ) {
              details.requestHeaders["X-DocBox-Token"] = backend.token;
            }
            callback({ requestHeaders: details.requestHeaders });
          },
        );
      }
      if (windows)
        systemPreferences.on("accent-color-changed", () => {
          if (!win.isDestroyed())
            win.webContents.send(
              "accentChanged",
              systemPreferences.getAccentColor().slice(0, 6),
            );
        });
      const sourceNetwork = require("./source-network.cjs");
      const appPage = require("node:url").pathToFileURL(
        path.join(__dirname, "dist/index.html"),
      ).href;
      function checkSourceWindow(event) {
        if (
          event.sender !== win.webContents ||
          event.senderFrame !== win.webContents.mainFrame ||
          event.senderFrame.url.split("#")[0] !== appPage
        )
          throw Error("ADDRESS");
      }
      ipcMain.handle("source-request", (event, input) => {
        checkSourceWindow(event);
        return sourceNetwork.execute(input);
      });
      ipcMain.handle("source-import", async (event, title, format, bytes) => {
        checkSourceWindow(event);
        if (
          !backend ||
          !["epub", "fb2", "mobi", "azw3"].includes(format) ||
          !(bytes instanceof Uint8Array) ||
          bytes.length > 256 * 1024 * 1024
        )
          throw Error("FILE");
        const folder = await fs.mkdtemp(
          path.join(app.getPath("temp"), "docbox-source-"),
        );
        try {
          const name = title
            .replace(/[<>:"/\\|?*\x00-\x1f]/g, "_")
            .slice(0, 96);
          const file = path.join(folder, `${name}.${format}`);
          await fs.writeFile(file, bytes, { flag: "wx" });
          const response = await fetch(
            `http://127.0.0.1:${backend.port}/api/books/import`,
            {
              method: "POST",
              headers: {
                "Content-Type": "application/json",
                "X-DocBox-Token": backend.token,
              },
              body: JSON.stringify({ path: file }),
              redirect: "error",
            },
          );
          const result = await response.json();
          if (!result.ok) throw Error("FILE");
          return result.data;
        } finally {
          await fs.rm(folder, { recursive: true, force: true });
        }
      });
      ipcMain.handle("systemLanguage", systemLanguage);
      const reportFullScreen = () => {
        if (!win.isDestroyed())
          win.webContents.send("fullScreenChanged", win.isFullScreen());
      };
      win.on("enter-full-screen", reportFullScreen);
      win.on("leave-full-screen", reportFullScreen);
      ipcMain.on("fullScreen", (event, enabled) => {
        if (win.isDestroyed() || event.sender !== win.webContents) return;
        if (typeof enabled === "boolean") win.setFullScreen(enabled);
        else reportFullScreen();
      });
      ipcMain.on("setLanguage", (_, locale) => {
        if (!Object.hasOwn(locales, locale)) return;
        ui = locales[locale];
        win.setTitle(ui.appName);
      });
      win.webContents.setWindowOpenHandler(({ url }) => {
        if (url === homepage) shell.openExternal(homepage).catch(console.error);
        return { action: "deny" };
      });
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
        if (
          typeof src !== "string" ||
          !src.startsWith("data:image/png;base64,")
        )
          throw Error(ui.imageError);
        const { filePath } = await dialog.showSaveDialog(win, {
          title: ui.exportNote,
          buttonLabel: ui.exportFile,
          defaultPath: path.basename(title) + ".png",
          filters: [{ name: "PNG", extensions: ["png"] }],
        });
        if (filePath)
          await fs.writeFile(
            filePath,
            Buffer.from(src.split(",")[1], "base64"),
          );
        return filePath;
      });
      ipcMain.handle("openPdf", async (_, file) => {
        if (
          typeof file !== "string" ||
          !path.isAbsolute(file) ||
          path.extname(file).toLowerCase() !== ".pdf" ||
          (windows && !/^[A-Za-z]:[\\/]/.test(file))
        )
          throw Error(ui.unreadable);
        if (!(await fs.stat(file)).isFile()) throw Error(ui.unreadable);
        return shell.openPath(file);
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
      win.once("ready-to-show", () =>
        target ? win.showInactive() : win.show(),
      );
      win.loadFile(path.join(__dirname, "dist/index.html"));
    })
    .catch(backendError);
app.on("window-all-closed", () => app.quit());
