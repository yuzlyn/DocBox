import {defineConfig} from 'vite';
import tailwindcss from '@tailwindcss/vite';
export default defineConfig({
  resolve: {alias: {'@': import.meta.dirname}},
  plugins: [tailwindcss()],
  base: './',
  build: {
    rolldownOptions: {
      output: {
        codeSplitting: {
          groups: [
            {
              name: 'react',
              test: /node_modules[\\/](react|react-dom|scheduler)[\\/]/,
            },
            {
              name: 'motion',
              test: /node_modules[\\/](motion|motion-dom|motion-utils|framer-motion)[\\/]/,
            },
            {
              name: 'controls',
              test: /node_modules[\\/](@base-ui|@floating-ui)[\\/]/,
            },
            {
              name: 'icons',
              test: /node_modules[\\/](@fluentui|@hugeicons|lucide-react)[\\/]/,
            },
            {
              name: 'markdown',
              test: /node_modules[\\/]markdown-it[^\\/]*[\\/]/,
            },
            {name: 'highlight', test: /node_modules[\\/]highlight\.js[\\/]/},
            {name: 'math', test: /node_modules[\\/]katex[\\/]/},
            {
              name: 'sources',
              test: /node_modules[\\/](re2js|htmlparser2|css-select|domutils|domhandler|entities)[\\/]/,
            },
          ],
        },
      },
      onLog(level, log, handler) {
        if (
          log.code === 'MODULE_LEVEL_DIRECTIVE' &&
          log.message.includes('use client') &&
          log.message.includes('node_modules')
        )
          return;
        handler(level, log);
      },
    },
  },
});
