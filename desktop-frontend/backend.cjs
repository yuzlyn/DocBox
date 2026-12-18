const { spawn } = require("node:child_process");
const { randomBytes } = require("node:crypto");
const { createInterface } = require("node:readline");
const path = require("node:path");

function startBackend(app, onFailure) {
  const directory = path.join(process.resourcesPath, "backend");
  const token = randomBytes(32).toString("hex");
  const child = spawn(
    path.join(directory, "jre/bin/java.exe"),
    [
      "-Dfile.encoding=UTF-8",
      "-cp",
      "lib/*",
      "com.yuzlyn.docbox.desktop.MainKt",
    ],
    {
      cwd: directory,
      windowsHide: true,
      env: {
        ...process.env,
        DOCBOX_HOST: "127.0.0.1",
        DOCBOX_PORT: "0",
        DOCBOX_DESKTOP_TOKEN: token,
        DOCBOX_BUNDLED_DICTIONARIES: path.join(directory, "dictionaries"),
      },
    },
  );
  let stopping = false;
  let diagnostic = "";
  child.stderr.setEncoding("utf8").on("data", (message) => {
    diagnostic = (diagnostic + message).slice(-3000);
  });
  app.once("will-quit", () => {
    stopping = true;
    child.stdin.end();
  });
  return new Promise((resolve, reject) => {
    let ready = false;
    const timeout = setTimeout(() => {
      child.stdin.end();
      reject(Error("DocBox backend timeout"));
    }, 90000);
    child.once("error", reject);
    child.once("close", (code) => {
      clearTimeout(timeout);
      if (stopping) return;
      const error = Error(`DocBox backend (${code})\n${diagnostic}`);
      if (ready) onFailure(error);
      else reject(error);
    });
    createInterface({ input: child.stdout }).on("line", (line) => {
      const match = /^DOCBOX_READY=(\d+)$/.exec(line);
      if (!match || ready) return;
      clearTimeout(timeout);
      ready = true;
      resolve({ port: Number(match[1]), token });
    });
  });
}

module.exports = { startBackend };
