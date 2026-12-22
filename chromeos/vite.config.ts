import {defineConfig} from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    host: '127.0.0.1',
    port: 5173,
    strictPort: true,
  },
  build: {
    target: 'es2022',
    rollupOptions: {
      output: {
        // Vite 8 走 rolldown，`manualChunks` 只收函式——物件形式會在建置期
        // 直接炸掉（`TypeError: manualChunks is not a function`），
        // 所以這裡改成看路徑分堆。
        manualChunks(id: string) {
          if (!id.includes('node_modules')) return undefined;
          if (/node_modules[\\/](react|react-dom|scheduler)[\\/]/.test(id))
            return 'react';
          if (id.includes('node_modules/highlight.js')) return 'highlight';
          // markdown-it 全家（含外掛）一起放，因為它們互相 require 同一個核心。
          if (id.includes('node_modules/markdown-it')) return 'markdown';
          if (
            id.includes('node_modules/linkify-it') ||
            id.includes('node_modules/mdurl') ||
            id.includes('node_modules/punycode') ||
            id.includes('node_modules/uc.micro') ||
            id.includes('node_modules/entities')
          )
            return 'markdown';
          return undefined;
        },
      },
    },
  },
});
