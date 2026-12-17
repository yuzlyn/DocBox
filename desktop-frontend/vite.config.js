import { defineConfig } from "vite";
export default defineConfig({
  base: "./",
  build: {
    rolldownOptions: {
      onLog(level, log, handler) {
        if (
          log.code === "MODULE_LEVEL_DIRECTIVE" &&
          log.message.includes("use client") &&
          log.message.includes("node_modules")
        )
          return;
        handler(level, log);
      },
    },
  },
});
