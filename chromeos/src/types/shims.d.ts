/**
 * 第三方外掛的型別宣告。
 *
 * markdown-it 的這幾個外掛沒有官方 `@types`（或只有社群維護、落後版本），
 * 而我們只用到 `md.use(plugin)` 這一個入口，所以宣告成寬鬆的函式型別就夠，
 * 比裝一整包 `@types/*` 乾淨，也不會把型別鎖在某個版本上。
 *
 * 用 `(md: any, ...)` 而不是 `PluginSimple`：`@types/markdown-it` 內部有兩份
 * 互不相容的宣告（`lib/index` 與 `dist/index.cjs`），拿它當跨模組的型別會
 * 讓 `md.use()` 的每一個參數都被判成不相容。這裡只要它「是個函式」。
 */

type AnyPlugin = (md: any, options?: any) => void;

declare module 'markdown-it-task-lists' {
  const plugin: AnyPlugin;
  export default plugin;
}

declare module 'markdown-it-footnote' {
  const plugin: AnyPlugin;
  export default plugin;
}

declare module 'markdown-it-mark' {
  const plugin: AnyPlugin;
  export default plugin;
}

declare module 'markdown-it-sub' {
  const plugin: AnyPlugin;
  export default plugin;
}

declare module 'markdown-it-sup' {
  const plugin: AnyPlugin;
  export default plugin;
}

declare module 'markdown-it-deflist' {
  const plugin: AnyPlugin;
  export default plugin;
}

declare module 'markdown-it-attrs' {
  const plugin: AnyPlugin;
  export default plugin;
}

declare module 'markdown-it-anchor' {
  const plugin: AnyPlugin;
  export default plugin;
}

// ── File System Access API ──────────────────────────────────────────────
// TS 的 lib.dom 還沒收錄這些（showDirectoryPicker、權限查詢、目錄的非同步迭代）。
// 在 shims 補宣告，而不是在每個呼叫點 cast 成 any：型別只在這裡寫一次，
// 之後如果真的改了 API 形狀，只有這一個地方要動。
interface FileSystemHandlePermissionDescriptor {
  mode?: 'read' | 'readwrite';
}

interface FileSystemDirectoryHandle {
  queryPermission(
    descriptor?: FileSystemHandlePermissionDescriptor,
  ): Promise<PermissionState>;
  requestPermission(
    descriptor?: FileSystemHandlePermissionDescriptor,
  ): Promise<PermissionState>;
  entries(): AsyncIterableIterator<[string, FileSystemHandle]>;
  keys(): AsyncIterableIterator<string>;
  values(): AsyncIterableIterator<FileSystemHandle>;
  [Symbol.asyncIterator](): AsyncIterableIterator<[string, FileSystemHandle]>;
}

interface FileSystemFileHandle {
  createWritable(options?: {
    keepExistingData?: boolean;
  }): Promise<FileSystemWritableFileStream>;
}

interface DirectoryPickerOptions {
  id?: string;
  mode?: 'read' | 'readwrite';
  startIn?: string;
}

interface Window {
  showDirectoryPicker(
    options?: DirectoryPickerOptions,
  ): Promise<FileSystemDirectoryHandle>;
}
