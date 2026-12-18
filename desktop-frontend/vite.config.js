import { defineConfig } from "vite";
import tailwindcss from "@tailwindcss/vite";
export default defineConfig({
  resolve: { alias: { "@": import.meta.dirname } },
  plugins: [tailwindcss()],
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
