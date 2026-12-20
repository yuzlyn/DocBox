const { contextBridge, ipcRenderer } = require("electron");
contextBridge.exposeInMainWorld("desktop", {
  sourceRequest: (input) => ipcRenderer.invoke("source-request", input),
  importSource: (title, format, bytes) =>
    ipcRenderer.invoke("source-import", title, format, bytes),
  onOpenFile: (callback) => {
    const handler = (_, file) => callback(file);
    ipcRenderer.on("openFile", handler);
    ipcRenderer.send("listenFiles");
    return () => ipcRenderer.off("openFile", handler);
  },
  port: Number(
    process.argv.find((arg) => arg.startsWith("--docbox-port="))?.split("=")[1],
  ),
  onAccentChanged: (notify) => {
    const listener = (_, color) => notify(color);
    ipcRenderer.on("accentChanged", listener);
    return () => ipcRenderer.off("accentChanged", listener);
  },
  initialLanguage: process.argv
    .find((arg) => arg.startsWith("--docbox-language="))
    ?.split("=")[1],
  systemLanguage: () => ipcRenderer.invoke("systemLanguage"),
  setFullScreen: (enabled) => ipcRenderer.send("fullScreen", enabled),
  onFullScreenChanged: (notify) => {
    const listener = (_, enabled) => notify(enabled);
    ipcRenderer.on("fullScreenChanged", listener);
    ipcRenderer.send("fullScreen");
    return () => ipcRenderer.off("fullScreenChanged", listener);
  },
  setLanguage: (locale) => ipcRenderer.send("setLanguage", locale),
  appearance: (dark) => ipcRenderer.invoke("appearance", dark),
  choose: (type, extensions, multiple) =>
    ipcRenderer.invoke("choose", type, extensions, multiple),
  png: (title, src) => ipcRenderer.invoke("png", title, src),
  pdf: (title) => ipcRenderer.invoke("pdf", title),
  openPdf: (file) => ipcRenderer.invoke("openPdf", file),
});
