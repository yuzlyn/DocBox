const { contextBridge, ipcRenderer } = require("electron");
contextBridge.exposeInMainWorld("desktop", {
  initialLanguage: process.argv
    .find((arg) => arg.startsWith("--docbox-language="))
    ?.split("=")[1],
  systemLanguage: () => ipcRenderer.invoke("systemLanguage"),
  setLanguage: (locale) => ipcRenderer.send("setLanguage", locale),
  appearance: (dark) => ipcRenderer.invoke("appearance", dark),
  choose: (type, extensions, multiple) =>
    ipcRenderer.invoke("choose", type, extensions, multiple),
  png: (title, src) => ipcRenderer.invoke("png", title, src),
  pdf: (title) => ipcRenderer.invoke("pdf", title),
});
