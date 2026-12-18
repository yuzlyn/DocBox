import { execFileSync } from "node:child_process";
import { createHash } from "node:crypto";
import { access, mkdir, readFile, writeFile } from "node:fs/promises";
import path from "node:path";
import unzipper from "unzipper";

const windows = process.platform === "win32";
const gradle = process.env.GRADLE_HOME
  ? path.join(process.env.GRADLE_HOME, "bin", windows ? "gradle.bat" : "gradle")
  : windows
    ? "gradlew.bat"
    : "gradlew";
const options = { cwd: "../desktop-backend", stdio: "inherit" };
if (windows)
  execFileSync("cmd.exe", ["/d", "/c", gradle, "installDist"], options);
else execFileSync("bash", [gradle, "installDist"], options);

const archive = ".runtime/jre.zip";
const checksum =
  "e15ee1e54a5a3b38027a09cedfa87bc3348d7dd3ce50866dd3d9671d7fffc6c1";
const url =
  "https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jre_x64_windows_hotspot_21.0.13.1_2.zip";
await mkdir(".runtime", { recursive: true });
const mobile = "1b4912e9bda27579422474bd0c9f921cc5d7bfa2";
const assets = execFileSync(
  "git",
  [
    "-C",
    "..",
    "archive",
    "--format=zip",
    "-0",
    `${mobile}:app/src/main/assets`,
    "dictionaries",
    "licenses",
  ],
  { maxBuffer: 128 * 1024 * 1024 },
);
const packs = await unzipper.Open.buffer(assets);
await packs.extract({ path: path.resolve(".runtime/mobile"), concurrency: 4 });
const valid = (bytes) =>
  createHash("sha256").update(bytes).digest("hex") === checksum;
let bytes = await readFile(archive).catch(() => Buffer.alloc(0));
if (!valid(bytes)) {
  const response = await fetch(url);
  if (!response.ok) throw Error(`Temurin download: ${response.status}`);
  bytes = Buffer.from(await response.arrayBuffer());
  if (!valid(bytes)) throw Error("Temurin SHA-256 mismatch");
  await writeFile(archive, bytes);
}
const zip = await unzipper.Open.buffer(bytes);
await zip.extract({ path: path.resolve(".runtime"), concurrency: 6 });
await access(".runtime/jdk-21.0.13.1+2-jre/bin/java.exe");
