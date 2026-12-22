/**
 * 編輯頁。
 *
 * 對應 `ui/screen/EditorScreen.kt`（2559 行，全 App 最大的一頁）。這裡做的取捨：
 *
 * **編輯／預覽是二選一，不是左右並排。** 手機上並排等於兩邊都窄到不能用，
 * 平板並排又要處理「游標在不同窗格」的焦點問題。Android 版用
 * `Crossfade(targetState = isPreview)` 做模式切換，這裡照做。
 *
 * **工具列動作全部靠左，標題佔滿剩下的寬度。** 把動作放在右邊的話，
 * 每出現／消失一個動作鈕（例如撤銷、全螢幕），標題的可打字區域就會跳動一次，
 * 打到一半的字會晃。
 *
 * **自動儲存是節流 + 閒置補寫，不是純 debounce。** 純 debounce 在連續輸入時
 * 永遠不存檔，使用者打十分鐘後當掉就全沒了。所以 400ms 節流先寫一次，
 * 停手 1.2 秒再補一次，背景每 5 秒兜底。
 */

import {useEditorFullscreen} from './useEditorFullscreen';
import {Caret} from './Caret';
import {
  useCallback,
  useLayoutEffect,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';

import {navigate, goBack, useRoute} from '../shell';
import {useApp} from '../state/app';
import {getBlob, putBlob} from '../data/db';
import {deriveTitle, type Note} from '../data/note';
import {recordNoteSaved, recordNoteOpened} from '../data/stats';
import {
  MarkdownRenderer,
  previewCss,
  applyCornerQuotes,
} from '../preview/renderer';
import {
  loadPreviewConfig,
  savePreviewConfig,
  FONT_SCALE_OPTIONS,
  type PreviewConfig,
} from '../settings/preview';
import {hasMath, typeset} from '../preview/mathjax';
import {
  BottomSheet,
  Button,
  Dialog,
  IconButton,
  Pressable,
  RadioRow,
  Switch,
  useSnackbar,
} from '../ui/components';
import {Icon} from '../ui/Icon';
import './editor.css';

/** 自動儲存的時間常數，與 `data/NoteAutoSaver.kt:362-374` 一致。 */
/** 同一個檔案兩筆「修改」之間至少隔三分鐘，對齊 Android `EDIT_COOLDOWN_MS`。 */
const EDIT_COOLDOWN_MS = 3 * 60 * 1000;
const DRAFT_THROTTLE_MS = 400;

type Sheet = 'insert' | 'style' | 'format' | 'more' | 'export' | null;

/**
 * 關聯原始 PDF 在 IndexedDB `blobs` 裡的鍵。
 *
 * 前綴 `pdf:` 不是裝飾：`blobs` 這個 store 同時放字型、背景圖、頭像與書的位元組
 * （`books.ts` 用 `book:`），沒有前綴就會跟別人的鍵撞在一起。
 */
const PDF_BLOB_PREFIX = 'pdf:';

/** 目前選取範圍，以及選取選單上要顯示的「選了幾個字、幾行」。 */
interface SelectionState {
  start: number;
  end: number;
  chars: number;
  lines: number;
}

/** 選取選單的動作，與 Android `strings.cutSelection` 那一組一一對應。 */
type SelectionAction =
  'cut' | 'copy' | 'paste' | 'duplicate' | 'selectAll' | 'share';

export function EditorScreen() {
  const {noteId} = useRoute();
  const {strings: s, settings, notes, upsertNote, removeNotes} = useApp();
  const snackbar = useSnackbar();

  const note = useMemo(() => notes.find(n => n.id === noteId), [notes, noteId]);

  const [title, setTitle] = useState('');
  const [body, setBody] = useState('');
  const [isPreview, setIsPreview] = useState(false);
  const {fullscreen, toggle, leave} = useEditorFullscreen();
  const [historyState, setHistoryState] = useState({undo: false, redo: false});
  useEffect(() => {
    const escape = (event: KeyboardEvent) => {
      if (
        event.key === 'Escape' &&
        fullscreen &&
        !document.querySelector('dialog[open]')
      )
        void leave();
    };
    document.addEventListener('keydown', escape);
    return () => document.removeEventListener('keydown', escape);
  });
  function openPanel(next: Sheet) {
    setSel(null);
    setSheet(next);
    if (document.activeElement instanceof HTMLElement)
      document.activeElement.blur();
  }
  const [sheet, setSheet] = useState<Sheet>(null);
  const [saveState, setSaveState] = useState<
    'idle' | 'pending' | 'saved' | 'failed'
  >('idle');
  const [previewSettingsOpen, setPreviewSettingsOpen] = useState(false);
  const [insertOpen, setInsertOpen] = useState(false);
  const [previewCfg, setPreviewCfg] =
    useState<PreviewConfig>(loadPreviewConfig);
  // 格式命令選中的佔位文字仍可直接覆寫，但不需要再彈出選取選單。
  const commandRange = useRef<[number, number] | null>(null);
  function selectResult(el: HTMLTextAreaElement, start: number, end: number) {
    commandRange.current = [start, end];
    el.setSelectionRange(start, end);
  }
  const [sel, setSel] = useState<SelectionState | null>(null);
  /** 已關聯的原始 PDF 檔名；`null` = 這篇沒有關聯。 */
  const [pdfName, setPdfName] = useState<string | null>(null);

  const bodyRef = useRef<HTMLTextAreaElement>(null);
  const dirty = useRef(false);
  const throttleTimer = useRef(0);
  const lastEditAt = useRef(0);
  // 統計要讀的是「當下」的設定，不是 flush 建立當下的那份；
  // 放進 ref 才不會讓 flush 因為設定變動而重建（重建會清掉節流計時器）。
  const latestSettings = useRef({settings});
  latestSettings.current = {settings};

  // 筆記第一次載入時把內容灌進來。之後不再覆寫，否則存檔回寫會把打字中的內容蓋掉。
  const loadedFor = useRef<string | null>(null);
  useEffect(() => {
    if (!note || loadedFor.current === note.id) return;
    loadedFor.current = note.id;
    setTitle(note.title);
    setBody(note.content);
    // 打開就算「看過」，不論有沒有改（同 Android `onNoteLoaded`）。
    if (settings.statsEnabled && settings.statsTrackDocuments) {
      recordNoteOpened(note.id, note.title || '');
    }
    // 只在換筆記時記一次，settings 變動不該補記一筆「打開」。
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [note]);

  /**
   * 記錄「這篇被編輯過」，給統計頁的「文件修改」用。
   *
   * 節流是必要的：自動存檔每 400ms 就寫一次，若每次都記一筆，
   * 打十分鐘字會有上千筆「修改」，統計就變成在量打字速度而不是在量寫作。
   * Android 版用同一組常數（`EDIT_COOLDOWN_MS = 3 * 60 * 1000L`）。
   */
  const recordEdit = useCallback((target: Note) => {
    const now = Date.now();
    if (now - lastEditAt.current < EDIT_COOLDOWN_MS) return;
    lastEditAt.current = now;
    const {settings} = latestSettings.current;
    if (!settings.statsEnabled || !settings.statsTrackDocuments) return;
    recordNoteSaved(target.id, target.title || '');
  }, []);

  const revision = useRef(0);
  const flush = useCallback(() => {
    if (!note || !dirty.current) return;
    dirty.current = false;
    const next: Note = {
      ...note,
      title,
      content: body,
      lastModified: Date.now(),
    };
    const current = revision.current;
    void upsertNote(next).then(ok => {
      if (revision.current !== current) return;
      if (!ok) {
        dirty.current = true;
        setSaveState('failed');
        return;
      }
      recordEdit(next);
      setSaveState('saved');
      window.setTimeout(() => {
        if (revision.current === current) setSaveState('idle');
      }, 1000);
    });
  }, [note, title, body, upsertNote]);

  // Read the committed draft, including the last input before navigation.
  const save = useRef(flush);
  save.current = flush;
  const markDirty = () => {
    queueMicrotask(() =>
      setHistoryState({
        undo: document.queryCommandEnabled('undo'),
        redo: document.queryCommandEnabled('redo'),
      }),
    );
    revision.current++;
    dirty.current = true;
    setSaveState('pending');
    if (!throttleTimer.current) {
      throttleTimer.current = window.setTimeout(() => {
        throttleTimer.current = 0;
        save.current();
      }, DRAFT_THROTTLE_MS);
    }
  };

  useEffect(() => {
    const onHide = () => save.current();
    document.addEventListener('visibilitychange', onHide);
    window.addEventListener('pagehide', onHide);
    return () => {
      document.removeEventListener('visibilitychange', onHide);
      window.removeEventListener('pagehide', onHide);
      window.clearTimeout(throttleTimer.current);
      onHide();
    };
  }, []);

  /**
   * 在游標處插入片段，並把選取範圍換成下一個 `$1` 佔位符。
   * 沒有佔位符時，游標停在片段結尾（插入表格、分隔線就是這種）。
   */
  const insert = (snippet: string, selectPlaceholder?: string) => {
    const el = bodyRef.current;
    if (!el) {
      setBody(prev => prev + snippet);
      markDirty();
      return;
    }
    const start = el.selectionStart;
    const end = el.selectionEnd;
    const selected = body.slice(start, end);
    const text = selectPlaceholder
      ? snippet.replace(selectPlaceholder, selected || selectPlaceholder)
      : snippet;
    const next = body.slice(0, start) + text + body.slice(end);
    replaceRange(start, end, text, start + text.length);
    const marker = selected || (selectPlaceholder ?? '');
    const at = marker ? next.indexOf(marker, start) : -1;
    requestAnimationFrame(() => {
      el.focus();
      if (at >= 0) selectResult(el, at, at + marker.length);
      else el.setSelectionRange(start + text.length, start + text.length);
    });
  };

  /** 把選取的文字包起來（粗體、斜體、行內程式碼…）。沒有選取時插入佔位字。 */
  const wrap = (before: string, after = before, placeholder = '文字') => {
    const el = bodyRef.current;
    if (!el) return;
    const start = el.selectionStart;
    const end = el.selectionEnd;
    const selected = body.slice(start, end) || placeholder;
    replaceRange(start, end, before + selected + after, start + before.length);
    const at = start + before.length;
    requestAnimationFrame(() => {
      el.focus();
      selectResult(el, at, at + selected.length);
    });
  };

  /** 在每一行前面加前綴；已經有同樣前綴就移除，這樣同一個按鈕可以切換。 */
  const prefixLines = (prefix: string | ((index: number) => string)) => {
    const el = bodyRef.current;
    if (!el) return;
    const start = body.slice(0, el.selectionStart).lastIndexOf('\n') + 1;
    const endIdx = body.indexOf('\n', el.selectionEnd);
    const end = endIdx < 0 ? body.length : endIdx;
    const lines = body.slice(start, end).split('\n');
    const make = typeof prefix === 'string' ? () => prefix : prefix;
    const allHave = lines.every((line, i) => line.startsWith(make(i)));
    const next = lines
      .map((line, i) => (allHave ? line.slice(make(i).length) : make(i) + line))
      .join('\n');
    replaceRange(start, end, next, start + next.length);
    requestAnimationFrame(() => {
      el.focus();
      selectResult(el, start, start + next.length);
    });
  };

  const undo = () => {
    const el = bodyRef.current;
    if (!el) return;
    el.focus();
    document.execCommand('undo');
  };
  const redo = () => {
    const el = bodyRef.current;
    if (!el) return;
    el.focus();
    document.execCommand('redo');
  };

  /**
   * 依 textarea 目前的選取範圍更新選取選單。
   *
   * 只在「有選到東西」時顯示，所以順手把字數／行數算好——
   * 選了什麼比動作本身更難確認，先把摘要放出來。
   * 字數用 `Array.from` 算 code point：emoji 在 UTF-16 是兩個單位，
   * 直接取長度會多算一倍（同 Android `codePointCount`）。
   */
  const syncSelection = useCallback(() => {
    const el = bodyRef.current;
    if (!el) return;
    const start = el.selectionStart;
    const end = el.selectionEnd;
    const range = commandRange.current;
    if (range && range[0] === start && range[1] === end) {
      setSel(null);
      return;
    }
    commandRange.current = null;
    if (end <= start) {
      setSel(null);
      return;
    }
    const picked = el.value.slice(start, end);
    setSel({
      start,
      end,
      chars: Array.from(picked).length,
      lines: picked.split('\n').length,
    });
  }, []);

  /**
   * 把 `[start, end)` 換成 `text`，游標停在 `caret`。
   *
   * 為什麼不走上面 `insert`／`wrap` 那套 `setBody(next)`：那條路是直接設定
   * React 的 state，瀏覽器只看到「textarea 的 value 被換掉了」，不會記進 undo
   * 堆疊——實測 `execCommand('undo')` 完全不會還原。選取選單的剪下／貼上／
   * 建立副本都是「就地改一段文字」，使用者按了之後一定會想撤銷，所以這裡改用
   * `document.execCommand('insertText')`：它走的是瀏覽器原生的輸入路徑，會正常
   * 進 undo 堆疊，而且會照樣觸發 `input` 事件讓 React 收得到。
   *
   * 拿不到 execCommand 時（非 Chromium 的舊瀏覽器）退回 `setBody`：功能正確、
   * 只是沒有 undo。這是刻意選的退化方向——寧可「能用但撤銷不了」，
   * 也不要「按了沒反應」。
   */
  const replaceRange = (
    start: number,
    end: number,
    text: string,
    caret: number,
  ) => {
    const el = bodyRef.current;
    if (!el) {
      setBody(prev => prev.slice(0, start) + text + prev.slice(end));
      markDirty();
      return;
    }
    el.focus();
    el.setSelectionRange(start, end);
    // execCommand 在「沒有任何可改的東西」時會回 false，所以要看成敗再決定。
    const ok = document.execCommand('insertText', false, text);
    if (!ok) {
      const next = body.slice(0, start) + text + body.slice(end);
      setBody(next);
      markDirty();
      requestAnimationFrame(() => {
        el.focus();
        el.setSelectionRange(caret, caret);
      });
      return;
    }
    /*
     * execCommand 已經改完 DOM，但它觸發的 `input` 事件會讓 React 的 onChange
     * 走一次；這裡再從 DOM 讀回來對齊 state，是防「onChange 沒收到」那條路
     * （受控元件一旦 state 落後，下一次 render 就會把使用者的修改蓋回去）。
     */
    setBody(el.value);
    markDirty();
    el.setSelectionRange(caret, caret);
    syncSelection();
  };

  // 選取範圍會因為拖曳、鍵盤、滑鼠、以及程式自己 setSelectionRange 而變。
  // `select` 事件只涵蓋 textarea 自己的變動；`selectionchange` 掛在 document 上，
  // 才收得到「點一下把選取收起來」這種收合事件（收合時要立刻隱藏選單）。
  useEffect(() => {
    const onSelectionChange = () => {
      if (document.activeElement === bodyRef.current) syncSelection();
    };
    document.addEventListener('selectionchange', onSelectionChange);
    return () =>
      document.removeEventListener('selectionchange', onSelectionChange);
  }, [syncSelection]);

  /**
   * 剪下／複製／貼上／建立副本／全選／傳送。
   *
   * 全部收在一個函式裡而不是六個獨立 handler：它們共用同一段
   * 「目前選取範圍 → 動作 → 把選單收掉」的流程，拆開會讓每個都要重寫一次
   * 邊界檢查（選取在打字途中被內容縮短時要夾回範圍內）。
   */
  const runSelectionAction = (action: SelectionAction) => {
    const el = bodyRef.current;
    if (!el) return;
    const raw = body;
    // 內容可能在選單開著的時候被存檔回寫，索引一律夾回目前長度。
    const from = Math.min(sel?.start ?? el.selectionStart, raw.length);
    const to = Math.min(sel?.end ?? el.selectionEnd, raw.length);
    const picked = raw.slice(from, to);
    const close = () => setSel(null);

    switch (action) {
      case 'copy':
        // 複製不會動到內容，失敗也不必擋：剪貼簿不存在時就不要假裝成功。
        if (navigator.clipboard?.writeText) {
          navigator.clipboard.writeText(picked).then(
            () => snackbar(s.copied),
            () => snackbar(s.msgSystemUnsupported),
          );
        } else {
          snackbar(s.msgSystemUnsupported);
        }
        close();
        break;
      case 'cut':
        // 先把文字放進剪貼簿再刪；順序反過來就只剩空字串可複製
        // （同 Android 版那句註解的教訓）。
        if (!navigator.clipboard?.writeText) {
          snackbar(s.msgSystemUnsupported);
          break;
        }
        navigator.clipboard.writeText(picked).then(
          () => {
            replaceRange(from, to, '', from);
            close();
          },
          () => snackbar(s.msgSystemUnsupported),
        );
        break;
      case 'paste':
        /*
         * `readText()` 要使用者授權，被拒絕時會 reject（NotAllowedError）。
         * 這裡不能吞掉：使用者按了「貼上」卻什麼都沒發生，最難判斷是壞了還是沒權限。
         * 所以失敗一律走既有的 snackbar 講清楚，而不是靜靜地不做事。
         */
        if (!navigator.clipboard?.readText) {
          snackbar(s.msgSystemUnsupported);
          break;
        }
        navigator.clipboard.readText().then(
          text => {
            if (!text) {
              close();
              return;
            }
            replaceRange(from, to, text, from + text.length);
            close();
          },
          () => snackbar(s.msgSystemUnsupported),
        );
        break;
      case 'duplicate':
        // 接在原選取後面：`x` → `xx`，選取範圍留在新產生那一段，
        // 這樣連按兩次會變成四份，而不是一直在原地打轉。
        replaceRange(to, to, picked, to + picked.length);
        close();
        break;
      case 'selectAll': {
        const all = el.value.length;
        el.focus();
        el.setSelectionRange(0, all);
        // 全選之後選單要繼續開著（Android 版也是這樣），所以不 close()。
        syncSelection();
        break;
      }
      case 'share':
        /*
         * `navigator.share` 只有部分瀏覽器有（行動版 Safari／Chrome 有，
         * 桌面 Firefox 沒有）。沒有的話這個選項根本不會渲染出來，
         * 這裡只是防禦性檢查，避免型別上仍可能進來的呼叫。
         */
        if (!navigator.share) {
          snackbar(s.msgNoShareTarget);
          break;
        }
        navigator.share({text: picked}).then(
          () => close(),
          error => {
            // 使用者按取消也會 reject（AbortError）；那不算失敗，不要跳訊息。
            if (error instanceof DOMException && error.name === 'AbortError') {
              close();
              return;
            }
            snackbar(
              s.msgShareFailed(
                error instanceof Error ? error.message : String(error),
              ),
            );
            close();
          },
        );
        break;
    }
  };

  /**
   * 插入一個數學符號：包成行內公式 `$…$`，游標留在第一個 `{}` 裡。
   *
   * 為什麼要特地放游標：這些片段幾乎都帶著空括號（`\frac{}{}`、`\sqrt{}`），
   * 使用者按下去之後**下一步一定是打字**。游標若停在片段尾巴，就得自己按好幾次
   * 左方向鍵才進得了括號，而且很容易打到 `$` 外面去，變成一段壞掉的公式。
   * 所以有 `{}` 就把游標送進去，沒有就停在 `$` 內側的最後（同 Android 版行為）。
   *
   * 走 `replaceRange` 而不是 `insert`：`insert` 那套是 `setBody` 之後用
   * `requestAnimationFrame` 補設游標，但受控 textarea 在 React 寫回 value 時
   * 會把游標重置到結尾，rAF 常常晚一步——實測 `\frac{}{}` 的游標會落在整個
   * 片段的尾巴而不是括號裡。`replaceRange` 用 execCommand，游標由瀏覽器自己
   * 放在插入點，不需要搶時序（順便也進了 undo 堆疊）。
   */
  const insertMathSymbol = (snippet: string) => {
    const el = bodyRef.current;
    if (!el) {
      setBody(prev => `${prev}$${snippet}$`);
      markDirty();
      return;
    }
    const start = el.selectionStart;
    const end = el.selectionEnd;
    const wrapped = `$${snippet}$`;
    const brace = snippet.indexOf('{}');
    // `+1` 是 `$` 的位移；沒有 `{}` 就停在 `$` 內側最後。
    const caret = start + 1 + (brace >= 0 ? brace + 1 : snippet.length);
    replaceRange(
      start,
      end,
      wrapped,
      Math.min(caret, start + wrapped.length - 1),
    );
  };

  /**
   * 「關聯原始 PDF」。
   *
   * Android 版走 SAF 取得常駐權限後只記 URI；瀏覽器沒有跨工作階段的檔案授權，
   * 所以直接把整份 PDF 存成 Blob 進 IndexedDB（`blobs` store 早就存在，
   * 書櫃的電子書也是存這裡）。用 `File` 存而不是純 `Blob`：IndexedDB 會保留
   * `name`，下次開頁面就不必另外再存一份檔名對照表。
   */
  const linkPdf = async (file: File) => {
    try {
      await putBlob(`${PDF_BLOB_PREFIX}${noteId ?? ''}`, file);
      setPdfName(file.name);
      snackbar(s.msgPdfLinked);
    } catch {
      // 存不進去多半是配額爆掉（PDF 可能幾十 MB），不要讓它靜靜失敗。
      snackbar(s.msgCannotReadFile);
    }
  };

  /**
   * 「開啟原始 PDF」。
   *
   * 跟匯出用同一套 object URL 手法：`noopener` 讓新分頁拿不到 opener，
   * URL 留 10 秒才 revoke —— 立刻 revoke 的話 Safari 會開到空白頁
   * （`SettingsDetail.tsx` 的匯出踩過同一個坑）。
   */
  const openPdf = async () => {
    try {
      const blob = await getBlob(`${PDF_BLOB_PREFIX}${noteId ?? ''}`);
      if (!blob) {
        snackbar(s.pdfOpenFailed);
        return;
      }
      // 舊資料可能只有 Blob 沒有型別；開 PDF 一定要 `application/pdf`，
      // 否則瀏覽器會當成純下載而不是用內建閱讀器打開。
      const typed = blob.type
        ? blob
        : new Blob([blob], {type: 'application/pdf'});
      const url = URL.createObjectURL(typed);
      window.open(url, '_blank', 'noopener');
      window.setTimeout(() => URL.revokeObjectURL(url), 10_000);
    } catch {
      snackbar(s.pdfOpenFailed);
    }
  };

  // 換筆記時同步一次「這篇有沒有關聯 PDF」。只讀 key 不夠：要拿到檔名顯示在列上，
  // 所以直接 get 一次 Blob（IndexedDB 的 Blob 是 lazy reference，不會整份載進記憶體）。
  useEffect(() => {
    let alive = true;
    setPdfName(null);
    if (!noteId) return;
    getBlob(`${PDF_BLOB_PREFIX}${noteId}`)
      .then(blob => {
        if (!alive) return;
        setPdfName(
          blob instanceof File ? blob.name : blob ? s.editorOpenPdf : null,
        );
      })
      .catch(() => {
        if (alive) setPdfName(null);
      });
    return () => {
      alive = false;
    };
  }, [noteId, s.editorOpenPdf]);

  if (!note) {
    return (
      <div className="editor-missing">
        <Icon name="error" size={48} />
        <div className="t-body-large">{s.noNotes}</div>
        <Button variant="filled" onClick={() => navigate('/')}>
          {s.allNotes}
        </Button>
      </div>
    );
  }

  const noteLayoutVertical = note.verticalLayout ?? settings.verticalLayout;
  const guide = note.writingGuide ?? settings.writingGuide;

  return (
    <div className={`editor-root ${fullscreen ? 'fullscreen' : ''}`.trim()}>
      <div className="editor-header" inert={fullscreen}>
        <div className="editor-topbar">
          <IconButton
            icon="arrow_back"
            label={s.backToEdit}
            onClick={() => {
              flush();
              goBack();
            }}
          />
          {/* 動作全部靠左，讓標題的可打字寬度固定。
              只有「有未儲存內容」或「剛存好」時才佔位，其餘時間標題吃滿。 */}
          <button
            className="editor-mode-toggle"
            onClick={() => {
              flush();
              setIsPreview(v => !v);
            }}
            aria-label={isPreview ? s.backToEdit : s.preview}
            title={isPreview ? s.backToEdit : s.preview}
          >
            <Icon name={isPreview ? 'edit' : 'visibility'} size={20} />
          </button>
          {isPreview ? (
            <IconButton
              icon="tune"
              label={s.previewSettings}
              onClick={() => setPreviewSettingsOpen(true)}
            />
          ) : null}
          <div className="editor-title-wrap">
            <input
              className="editor-title t-title-large"
              value={title}
              placeholder={s.titlePlaceholder}
              onChange={e => {
                setTitle(e.target.value);
                markDirty();
              }}
            />
            {saveState !== 'idle' ? (
              <span className={`editor-save-hint t-label-small ${saveState}`}>
                {saveState === 'saved'
                  ? s.editorSaved
                  : saveState === 'failed'
                    ? s.editorSaveFailed
                    : '…'}
              </span>
            ) : null}
          </div>
        </div>
      </div>

      <div className="editor-body">
        {isPreview ? (
          <PreviewPane
            title={title}
            content={body}
            vertical={noteLayoutVertical}
            noteFont={note.noteFont}
            guide={guide}
            config={previewCfg}
            tocTitle={s.previewToc}
            copyLabel={s.copySelection}
            copiedLabel={s.copied}
          />
        ) : (
          <EditPane
            onFormat={() => openPanel('format')}
            bodyRef={bodyRef}
            value={body}
            vertical={noteLayoutVertical}
            guide={guide}
            showLineNumbers={settings.showLineNumbers}
            placeholder={s.bodyPlaceholder}
            onChange={value => {
              setBody(value);
              markDirty();
            }}
            onBlur={() => setSel(null)}
          />
        )}
      </div>
      {!isPreview && !sheet && sel ? (
        <div
          className="selection-menu"
          role="toolbar"
          aria-label={s.selectionSummary(sel.chars, sel.lines)}
          // 按下時不要搶焦點：textarea 一旦失焦，行動版會把選取整個收起來，
          // 使用者點了「複製」就會拿到空的。
          onMouseDown={e => e.preventDefault()}
        >
          <span className="selection-menu-summary t-label-small">
            {s.selectionSummary(sel.chars, sel.lines)}
          </span>
          <SelectionButton
            label={s.cutSelection}
            onClick={() => runSelectionAction('cut')}
          />
          <SelectionButton
            label={s.copySelection}
            onClick={() => runSelectionAction('copy')}
          />
          <SelectionButton
            label={s.pasteSelection}
            onClick={() => runSelectionAction('paste')}
          />
          <SelectionButton
            label={s.duplicate}
            onClick={() => runSelectionAction('duplicate')}
          />
          <SelectionButton
            label={s.selectAll}
            onClick={() => runSelectionAction('selectAll')}
          />
          {/* `navigator.share` 不存在時整顆收起來，不留一顆按了只會被 snackbar 打回票的鈕。 */}
          {typeof navigator.share === 'function' ? (
            <SelectionButton
              label={s.send}
              onClick={() => runSelectionAction('share')}
            />
          ) : null}
        </div>
      ) : null}

      <div className="editor-toolbar" onMouseDown={e => e.preventDefault()}>
        <div className="editor-toolbar-group">
          <IconButton
            icon="add"
            label={s.insert}
            onClick={() => openPanel('insert')}
          />
          <IconButton
            icon="palette"
            label={s.style}
            onClick={() => openPanel('style')}
          />
          <IconButton
            icon="format_size"
            label={s.format}
            onClick={() => openPanel('format')}
          />
        </div>
        <div className="editor-toolbar-group">
          {(historyState.undo || historyState.redo) && (
            <>
              <IconButton
                disabled={!historyState.undo}
                icon="undo"
                label={s.editorUndo}
                onClick={undo}
              />
              <IconButton
                disabled={!historyState.redo}
                icon="redo"
                label={s.editorRedo}
                onClick={redo}
              />
            </>
          )}
          <IconButton
            icon={fullscreen ? 'fullscreen_exit' : 'fullscreen'}
            label={
              fullscreen ? s.editorExitFullscreen : s.editorEnterFullscreen
            }
            onClick={toggle}
          />
          <IconButton
            icon="more_vert"
            label={s.more}
            onClick={() => openPanel('more')}
          />
        </div>
      </div>

      <InsertSheet
        open={sheet === 'insert'}
        onClose={() => setSheet(null)}
        onAction={action => {
          setSheet(null);
          requestAnimationFrame(() =>
            runInsert(action, insert, wrap, prefixLines, () =>
              setInsertOpen(true),
            ),
          );
        }}
        onMathSymbol={snippet => {
          setSheet(null);
          // 等彈層收完再動 textarea：彈層關閉時焦點會跑回 body，
          // 太早設游標會被隨後的 focus 事件蓋掉。
          requestAnimationFrame(() => insertMathSymbol(snippet));
        }}
        pdfName={pdfName}
        onLinkPdf={file => {
          setSheet(null);
          void linkPdf(file);
        }}
        onOpenPdf={() => {
          setSheet(null);
          void openPdf();
        }}
      />
      <StyleSheet
        open={sheet === 'style'}
        onClose={() => setSheet(null)}
        note={note}
        onNoteChange={patch =>
          upsertNote({...note, title, content: body, ...patch})
        }
      />
      <FormatSheet
        onMathSymbol={snippet => {
          setSheet(null);
          requestAnimationFrame(() => insertMathSymbol(snippet));
        }}
        open={sheet === 'format'}
        onClose={() => setSheet(null)}
        onAction={action => {
          setSheet(null);
          requestAnimationFrame(() =>
            runFormat(action, wrap, prefixLines, insert),
          );
        }}
      />
      <MoreSheet
        open={sheet === 'more'}
        onClose={() => setSheet(null)}
        onPreviewSettings={() => {
          setSheet(null);
          setPreviewSettingsOpen(true);
        }}
        onExport={format => {
          setSheet(null);
          void exportNote(
            {...note, title, content: body},
            s,
            snackbar,
            format,
            noteLayoutVertical,
          );
        }}
        onDelete={() => {
          setSheet(null);
          if (
            !window.confirm(
              `${s.delete}「${note.title.trim() || s.untitled}」？`,
            )
          )
            return;
          dirty.current = false;
          removeNotes([note.id]);
          navigate('/');
        }}
      />

      <PreviewSettingsDialog
        open={previewSettingsOpen}
        onClose={() => setPreviewSettingsOpen(false)}
        config={previewCfg}
        onChange={next => {
          setPreviewCfg(next);
          savePreviewConfig(next);
        }}
      />
      <ImageInsertDialog
        open={insertOpen}
        onClose={() => setInsertOpen(false)}
        onPick={dataUrl => {
          setInsertOpen(false);
          insert(`\n![圖片](${dataUrl})\n`);
        }}
      />
    </div>
  );
}

// ---------------------------------------------------------------- 編輯區

/**
 * 編輯區。
 *
 * 用 `<textarea>` 而不是 contenteditable：contenteditable 會把使用者打的
 * Markdown 記號變成 HTML（打 `#` 就變標題），那就不是 Markdown 編輯器了。
 * 代價是沒法做行內語法上色，所以書寫輔助線改用背景漸層疊在 textarea 後面。
 */
function EditPane({
  bodyRef,
  onFormat,
  value,
  vertical,
  guide,
  showLineNumbers,
  placeholder,
  onChange,
  onBlur,
}: {
  onFormat: () => void;
  bodyRef: React.RefObject<HTMLTextAreaElement | null>;
  value: string;
  vertical: boolean;
  guide: string;
  showLineNumbers: boolean;
  placeholder: string;
  onChange: (value: string) => void;
  onBlur: () => void;
}) {
  // desktop-port 的直排尺規。每段只標一次號，折行的欄位由瀏覽器排版留空。
  const ruler = useRef<HTMLDivElement>(null);
  const numbered = vertical && showLineNumbers;
  const lines = useMemo(
    () =>
      numbered &&
      value.split('\n').map((line, i) => (
        <div key={i} data-line={i + 1}>
          {line || '\u200b'}
        </div>
      )),
    [numbered, value],
  );

  const syncScroll = useCallback(() => {
    if (ruler.current && bodyRef.current) {
      ruler.current.style.transform = `translateX(${-bodyRef.current.scrollLeft}px)`;
    }
  }, [bodyRef]);
  useLayoutEffect(() => {
    const area = bodyRef.current;
    const mirror = ruler.current;
    if (!numbered || !area || !mirror) return;
    const observer = new ResizeObserver(([entry]) => {
      mirror.style.height = entry.contentRect.height + 'px';
      syncScroll();
    });
    observer.observe(area);
    return () => observer.disconnect();
  }, [numbered, bodyRef, syncScroll]);

  return (
    <div
      className={`edit-pane ${vertical ? 'vertical' : ''} guide-${guide}`.trim()}
    >
      {numbered && (
        <div className="edit-gutter" aria-hidden>
          <div className="line-ruler t-body-large" ref={ruler}>
            {lines}
          </div>
        </div>
      )}
      <textarea
        onContextMenu={event => {
          if (event.shiftKey) return;
          event.preventDefault();
          onFormat();
        }}
        ref={bodyRef}
        onScroll={syncScroll}
        className={`edit-textarea t-body-large ${vertical ? 'vertical' : ''}`.trim()}
        value={value}
        placeholder={placeholder}
        spellCheck={false}
        onChange={e => onChange(e.target.value)}
        // 失焦就收起選取選單：點到別處時選取已經沒有意義，留著只會擋住正文。
        // 選單按鈕本身用 `onMouseDown` 攔掉預設行為，所以按它們不會走到這裡。
        onBlur={onBlur}
        // Enter 不要自動縮排清單：Markdown 的清單縮排是語意的一部分，
        // 自動延續會讓使用者拿到的原始碼跟預期不同（貼到別的編輯器就壞了）。
      />
      <Caret target={bodyRef} />
    </div>
  );
}

/**
 * 預覽區。
 *
 * 直接重用 `preview/renderer.ts`（就是 Android 版 `preview.js` 的移植），
 * 所以語法支援、目錄、程式碼高亮、直角引號的行為完全一致。
 */
function PreviewPane({
  title,
  content,
  vertical,
  noteFont,
  guide,
  config,
  tocTitle,
  copyLabel,
  copiedLabel,
}: {
  title: string;
  content: string;
  vertical: boolean;
  noteFont: string | null;
  guide: string;
  config: PreviewConfig;
  tocTitle: string;
  copyLabel: string;
  copiedLabel: string;
}) {
  const {strings: s} = useApp();
  const host = useRef<HTMLDivElement>(null);
  const renderer = useMemo(() => new MarkdownRenderer(), []);

  // 標題當一級標題併進預覽：筆記的標題欄與正文是兩個輸入框，
  // 但對讀者來說它們是同一篇文章。
  const full = title.trim() ? `# ${title}\n\n${content}` : content;

  useEffect(() => {
    const el = host.current;
    if (!el) return;
    renderer.applyConfig({
      flavor: config.flavor,
      showToc: config.showToc,
      syntaxHighlight: config.syntaxHighlight,
      headingAnchors: config.headingAnchors,
      tocTitle,
    });
    el.innerHTML = '';
    const article = renderer.render(el, full, {
      showToc: config.showToc,
      headingAnchors: config.headingAnchors,
      tocTitle,
      copyLabel,
      copiedLabel,
    });
    if (config.cornerQuotes) applyCornerQuotes(article);
    /*
     * 公式排版是**按需**的：只有這篇筆記真的含 `$...$` / `$$...$$` 才去載
     * MathJax（2.1 MB）。載不到（離線、檔案缺）就讓公式保持原始的 LaTeX
     * 文字——那仍然可讀，總比整個預覽卡在載入中好。
     */
    if (config.math && hasMath(full)) {
      void typeset([article]);
    }
  }, [full, vertical, renderer, config, tocTitle, copyLabel, copiedLabel]);

  const cardBg = `var(--md-surface-container-lowest, var(--md-surface))`;

  return (
    <div
      className={`preview-pane ${vertical ? 'vertical' : ''} guide-${guide}`.trim()}
    >
      <style>{previewCss}</style>
      <div
        ref={host}
        className="preview-host"
        style={{
          background: cardBg,
          fontSize: `${Math.round(16 * config.fontScale)}px`,
          ...(noteFont && noteFont !== 'system'
            ? {
                fontFamily: `DocBoxFont_${noteFont.replace(/\.[^.]+$/, '')}, serif`,
              }
            : {}),
        }}
      />
      {!full.trim() ? (
        <div className="t-body-medium preview-empty">{s.bodyPlaceholder}</div>
      ) : null}
    </div>
  );
}

// ---------------------------------------------------------------- 彈層

/**
 * 數學符號。
 *
 * 前 12 個是「一按就完成」的單一符號，後 6 個是帶空括號的結構片段。
 * 兩類混在一起排，是因為使用者是「找一個符號」而不是「找一個分類」；
 * 分兩區只會多一次捲動。片段的 `{}` 由 `insertMathSymbol` 負責把游標送進去。
 */
const ALL_SYMBOLS: Array<{snippet: string; glyph: string}> = [
  {snippet: '\\alpha', glyph: 'α'},
  {snippet: '\\beta', glyph: 'β'},
  {snippet: '\\gamma', glyph: 'γ'},
  {snippet: '\\pi', glyph: 'π'},
  {snippet: '\\theta', glyph: 'θ'},
  {snippet: '\\lambda', glyph: 'λ'},
  {snippet: '\\infty', glyph: '∞'},
  {snippet: '\\pm', glyph: '±'},
  {snippet: '\\times', glyph: '×'},
  {snippet: '\\div', glyph: '÷'},
  {snippet: '\\leq', glyph: '≤'},
  {snippet: '\\geq', glyph: '≥'},
  {snippet: '\\neq', glyph: '≠'},
  {snippet: '\\approx', glyph: '≈'},
  {snippet: '\\in', glyph: '∈'},
  {snippet: '\\subset', glyph: '⊂'},
  {snippet: '\\cup', glyph: '∪'},
  {snippet: '\\cap', glyph: '∩'},
  {snippet: '\\to', glyph: '→'},
  {snippet: '\\Rightarrow', glyph: '⇒'},
  {snippet: '\\frac{}{}', glyph: 'a/b'},
  {snippet: '\\sqrt{}', glyph: '√'},
  {snippet: '^{}', glyph: 'x²'},
  {snippet: '_{}', glyph: 'xₙ'},
  {snippet: '\\int_{}^{}', glyph: '∫'},
  {snippet: '\\sum_{}^{}', glyph: '∑'},
  {snippet: '\\lim_{x \\to }', glyph: 'lim'},
];

const MATH_SYMBOLS = [
  'α',
  'β',
  'θ',
  'π',
  '∞',
  '×',
  '≤',
  '≥',
  '≠',
  '≈',
  '→',
  '∂',
  '√',
  '∑',
  '∫',
  'a/b',
].map(
  glyph =>
    ALL_SYMBOLS.find(item => item.glyph === glyph) ?? {
      glyph,
      snippet: '\\partial',
    },
);

function SelectionButton({
  label,
  onClick,
}: {
  label: string;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      className="selection-menu-item t-label-medium"
      onClick={onClick}
    >
      {label}
    </button>
  );
}

type InsertAction = 'image' | 'code' | 'table' | 'link' | 'rule';

function InsertSheet({
  open,
  onClose,
  onAction,
  onMathSymbol,
  pdfName,
  onLinkPdf,
  onOpenPdf,
}: {
  open: boolean;
  onClose: () => void;
  onAction: (action: InsertAction) => void;
  onMathSymbol: (snippet: string) => void;
  /** 已關聯的 PDF 檔名；`null` = 還沒有關聯。 */
  pdfName: string | null;
  onLinkPdf: (file: File) => void;
  onOpenPdf: () => void;
}) {
  const {strings: s} = useApp();
  const pdfInput = useRef<HTMLInputElement>(null);
  return (
    <BottomSheet open={open} onClose={onClose} title={s.insert}>
      <div className="sheet-grid">
        {(
          [
            ['image', s.image, 'image'],
            ['code', s.codeBlock, 'code'],
            ['table', s.table, 'table'],
            ['link', s.link, 'link'],
            ['rule', s.divider, 'horizontal_rule'],
          ] as Array<[InsertAction, string, string]>
        ).map(([action, label, icon]) => (
          <Pressable
            key={action}
            className="sheet-chip"
            onClick={() => onAction(action)}
          >
            <Icon name={icon} size={20} />
            <span className="t-label-medium">{label}</span>
          </Pressable>
        ))}
      </div>

      <div className="t-label-large sheet-section">{s.editorMathSymbols}</div>
      <div className="math-symbol-grid">
        {ALL_SYMBOLS.map(symbol => (
          <Pressable
            key={symbol.snippet}
            className="math-symbol-chip"
            title={symbol.snippet}
            onClick={() => onMathSymbol(symbol.snippet)}
          >
            <span className="math-symbol-glyph t-title-medium">
              {symbol.glyph}
            </span>
          </Pressable>
        ))}
      </div>

      {/*
        關聯／開啟原始 PDF。Android 版是頂欄一顆鈕（有關聯才變「開啟」），
        這裡改成彈層裡的兩列：頂欄在手機上已經很窄，再多一顆圖示會壓縮標題；
        而且「關聯」是一次性動作、不需要常駐，放在插入彈層更不容易誤按。
      */}
      <div className="sheet-list">
        <Pressable
          className="sheet-row"
          onClick={() => pdfInput.current?.click()}
        >
          <Icon name="picture_as_pdf" size={20} />
          <span className="t-body-large">{s.editorLinkPdf}</span>
          {pdfName ? (
            <span className="t-label-small sheet-row-hint">{pdfName}</span>
          ) : null}
        </Pressable>
        {pdfName ? (
          <Pressable className="sheet-row" onClick={onOpenPdf}>
            <Icon name="open_in_new" size={20} />
            <span className="t-body-large">{s.editorOpenPdf}</span>
          </Pressable>
        ) : null}
      </div>
      <input
        ref={pdfInput}
        type="file"
        accept="application/pdf"
        hidden
        onChange={e => {
          const file = e.target.files?.[0];
          if (!file) return;
          // 選完馬上清掉 value：同一個檔案連選兩次（例如換一篇筆記再關聯同一份 PDF）
          // 不會觸發 change，就等於按了沒反應。
          e.target.value = '';
          onLinkPdf(file);
        }}
      />
    </BottomSheet>
  );
}

function StyleSheet({
  open,
  onClose,
  note,
  onNoteChange,
}: {
  open: boolean;
  onClose: () => void;
  note: Note;
  onNoteChange: (patch: Partial<Note>) => void;
}) {
  const {strings: s, settings} = useApp();
  return (
    <BottomSheet open={open} onClose={onClose} title={s.style}>
      <div className="sheet-list">
        <div className="t-label-large sheet-section">{s.layoutHint}</div>
        <RadioRow
          selected={(note.verticalLayout ?? settings.verticalLayout) === false}
          onClick={() => onNoteChange({verticalLayout: false})}
          label={s.horizontalLayout}
        />
        <RadioRow
          selected={(note.verticalLayout ?? settings.verticalLayout) === true}
          onClick={() => onNoteChange({verticalLayout: true})}
          label={s.verticalLayoutLabel}
        />
        <div className="t-label-large sheet-section">{s.writingGuide}</div>
        <RadioRow
          selected={(note.writingGuide ?? settings.writingGuide) === 'none'}
          onClick={() => onNoteChange({writingGuide: 'none'})}
          label={s.guideNone}
        />
        <RadioRow
          selected={(note.writingGuide ?? settings.writingGuide) === 'ruled'}
          onClick={() => onNoteChange({writingGuide: 'ruled'})}
          label={s.guideRuled}
        />
        <RadioRow
          selected={(note.writingGuide ?? settings.writingGuide) === 'grid'}
          onClick={() => onNoteChange({writingGuide: 'grid'})}
          label={s.guideGrid}
        />
      </div>
    </BottomSheet>
  );
}

type FormatAction =
  | 'h1'
  | 'h2'
  | 'h3'
  | 'bold'
  | 'italic'
  | 'strike'
  | 'highlight'
  | 'code'
  | 'quote'
  | 'bullet'
  | 'ordered'
  | 'task'
  | 'inlineMath'
  | 'blockMath';

function FormatSheet({
  onMathSymbol,
  open,
  onClose,
  onAction,
}: {
  open: boolean;
  onClose: () => void;
  onMathSymbol: (snippet: string) => void;
  onAction: (action: FormatAction) => void;
}) {
  const {strings: s} = useApp();
  const rows: Array<[FormatAction, string, string]> = [
    ['h1', s.editorFormatH1, 'H1'],
    ['h2', s.editorFormatH2, 'H2'],
    ['h3', s.editorFormatH3, 'H3'],
    ['bold', s.editorFormatBold, 'B'],
    ['italic', s.editorFormatItalic, 'I'],
    ['strike', s.editorFormatStrike, 'S'],
    ['highlight', s.editorFormatHighlight, '=='],
    ['code', s.editorFormatInlineCode, '<>'],
    ['quote', s.editorFormatQuote, '❝'],
    ['bullet', s.editorFormatBullet, '•'],
    ['ordered', s.editorFormatOrdered, '1.'],
    ['task', s.editorFormatTask, '☑'],
    ['inlineMath', s.editorFormatMath, '∑'],
    ['blockMath', s.editorFormatMathBlock, '$$'],
  ];
  return (
    <BottomSheet open={open} onClose={onClose} title={s.format}>
      <div className="sheet-grid">
        {rows.map(([action, label, badge]) => (
          <Pressable
            key={action}
            className="sheet-chip format-chip"
            onClick={() => onAction(action)}
          >
            <span className="format-chip-badge t-label-medium">{badge}</span>
            <span className="t-label-small">{label}</span>
          </Pressable>
        ))}
      </div>
      <div className="t-label-large sheet-section">{s.editorMathSymbols}</div>
      <div className="math-symbol-grid">
        {MATH_SYMBOLS.map(symbol => (
          <Pressable
            key={symbol.snippet}
            className="math-symbol-chip"
            title={symbol.snippet}
            onClick={() => onMathSymbol(symbol.snippet)}
          >
            <span className="math-symbol-glyph t-title-medium">
              {symbol.glyph}
            </span>
          </Pressable>
        ))}
      </div>
    </BottomSheet>
  );
}

function MoreSheet({
  open,
  onClose,
  onPreviewSettings,
  onExport,
  onDelete,
}: {
  open: boolean;
  onClose: () => void;
  onPreviewSettings: () => void;
  onExport: (format: ExportFormat) => void;
  onDelete: () => void;
}) {
  const {strings: s} = useApp();
  return (
    <BottomSheet open={open} onClose={onClose}>
      <div className="sheet-list">
        <Pressable className="sheet-row" onClick={onPreviewSettings}>
          <Icon name="tune" size={20} />
          <span className="t-body-large">{s.previewSettings}</span>
        </Pressable>
        {(
          [
            ['md', 'Markdown'],
            ['txt', s.formatPlainText],
            ['docx', s.formatWord],
            ['pdf', s.formatPdf],
            ['png', s.formatImage],
          ] as const
        ).map(([format, label]) => (
          <Pressable
            key={format}
            className="sheet-row"
            onClick={() => onExport(format)}
          >
            <Icon name="download" size={20} />
            <span className="t-body-large">
              {s.export} · {label}
            </span>
          </Pressable>
        ))}
        <Pressable className="sheet-row danger" onClick={onDelete}>
          <Icon name="delete" size={20} />
          <span className="t-body-large">{s.delete}</span>
        </Pressable>
      </div>
    </BottomSheet>
  );
}

function PreviewSettingsDialog({
  open,
  onClose,
  config,
  onChange,
}: {
  open: boolean;
  onClose: () => void;
  config: PreviewConfig;
  onChange: (next: PreviewConfig) => void;
}) {
  const {strings: s} = useApp();
  const set = (patch: Partial<PreviewConfig>) =>
    onChange({...config, ...patch});

  return (
    <Dialog
      open={open}
      onClose={onClose}
      title={s.previewSettings}
      actions={
        <Button variant="text" onClick={onClose}>
          {s.cancel}
        </Button>
      }
    >
      <div className="dialog-switch-list">
        <div className="t-label-large sheet-section">{s.previewFontSize}</div>
        <div className="chip-row">
          {FONT_SCALE_OPTIONS.map(opt => (
            <button
              key={opt.value}
              className={`chip ${config.fontScale === opt.value ? 'selected' : ''}`.trim()}
              onClick={() => set({fontScale: opt.value})}
            >
              {s[opt.key]}
            </button>
          ))}
        </div>
        <label className="dialog-switch-row">
          <span className="t-body-large">{s.previewToc}</span>
          <Switch checked={config.showToc} onChange={v => set({showToc: v})} />
        </label>
        <label className="dialog-switch-row">
          <span className="t-body-large">{s.previewCodeHighlight}</span>
          <Switch
            checked={config.syntaxHighlight}
            onChange={v => set({syntaxHighlight: v})}
          />
        </label>
        <label className="dialog-switch-row">
          <span className="t-body-large">{s.previewHeadingAnchors}</span>
          <Switch
            checked={config.headingAnchors}
            onChange={v => set({headingAnchors: v})}
          />
        </label>
        <label className="dialog-switch-row">
          <span className="t-body-large">{s.previewMath}</span>
          <Switch checked={config.math} onChange={v => set({math: v})} />
        </label>
        <label className="dialog-switch-row">
          <span className="t-body-large">{s.previewCornerQuotes}</span>
          <Switch
            checked={config.cornerQuotes}
            onChange={v => set({cornerQuotes: v})}
          />
        </label>
      </div>
    </Dialog>
  );
}

/** 圖片插入。瀏覽器可以直接讀檔成 data URL，不必像 Android 版那樣先複製到沙盒。 */
function ImageInsertDialog({
  open,
  onClose,
  onPick,
}: {
  open: boolean;
  onClose: () => void;
  onPick: (dataUrl: string) => void;
}) {
  const {strings: s} = useApp();
  const input = useRef<HTMLInputElement>(null);
  return (
    <Dialog
      open={open}
      onClose={onClose}
      title={s.insert + ' ' + s.image}
      actions={
        <>
          <Button variant="text" onClick={onClose}>
            {s.cancel}
          </Button>
          <Button variant="text" onClick={() => input.current?.click()}>
            {s.insert}
          </Button>
        </>
      }
    >
      <input
        ref={input}
        type="file"
        accept="image/*"
        hidden
        onChange={e => {
          const file = e.target.files?.[0];
          if (!file) return;
          const reader = new FileReader();
          reader.onload = () => onPick(String(reader.result));
          reader.readAsDataURL(file);
        }}
      />
      <div className="t-body-medium">{s.exportHint}</div>
    </Dialog>
  );
}

// ---------------------------------------------------------------- 動作

function runInsert(
  action: InsertAction,
  insert: (snippet: string, selectPlaceholder?: string) => void,
  _wrap: (before: string, after?: string, placeholder?: string) => void,
  _prefixLines: (prefix: string | ((index: number) => string)) => void,
  openImagePicker: () => void,
) {
  switch (action) {
    case 'image':
      openImagePicker();
      break;
    case 'code':
      insert('\n```kotlin\n// code\n```\n', '// code');
      break;
    case 'table':
      insert('\n| Column | Column |\n| :--- | ---: |\n| Cell | Cell |\n');
      break;
    case 'link':
      insert('[文字](https://example.com)', '文字');
      break;
    case 'rule':
      insert('\n---\n');
      break;
  }
}

function runFormat(
  action: FormatAction,
  wrap: (before: string, after?: string, placeholder?: string) => void,
  prefixLines: (prefix: string | ((index: number) => string)) => void,
  insert: (snippet: string, selectPlaceholder?: string) => void,
) {
  switch (action) {
    case 'h1':
      prefixLines('# ');
      break;
    case 'h2':
      prefixLines('## ');
      break;
    case 'h3':
      prefixLines('### ');
      break;
    case 'bold':
      wrap('**', '**');
      break;
    case 'italic':
      wrap('*', '*');
      break;
    case 'strike':
      wrap('~~', '~~');
      break;
    case 'highlight':
      wrap('==', '==');
      break;
    case 'code':
      wrap('`', '`', 'code');
      break;
    case 'quote':
      prefixLines('> ');
      break;
    case 'bullet':
      prefixLines('- ');
      break;
    case 'ordered':
      prefixLines(i => `${i + 1}. `);
      break;
    case 'task':
      prefixLines('- [ ] ');
      break;
    case 'inlineMath':
      wrap('$', '$', 'x');
      break;
    case 'blockMath':
      insert('\n$$\n\n$$\n');
      break;
  }
}

type ExportFormat = 'md' | 'txt' | 'docx' | 'pdf' | 'png';
async function exportNote(
  note: Note,
  strings: ReturnType<typeof useApp>['strings'],
  snackbar: (text: string) => void,
  format: ExportFormat,
  vertical: boolean,
): Promise<void> {
  try {
    const text = note.title.trim()
      ? `# ${note.title}\n\n${note.content}`
      : note.content;
    const name = (
      note.title.trim() ||
      deriveTitle(note.content) ||
      'note'
    ).replace(/[\\/:*?"<>|]/g, '_');
    const blob = await makeExport(format, text, vertical);
    if (!blob) return;
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = name + '.' + format;
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 30000);
    snackbar(strings.msgCopySaved);
  } catch (error) {
    snackbar(strings.msgExportFailed(String(error)));
  }
}

async function makeExport(
  format: ExportFormat,
  text: string,
  vertical: boolean,
) {
  if (format === 'md')
    return new Blob([text], {type: 'text/markdown;charset=utf-8'});
  const paper = document.createElement('article');
  paper.className = 'export-paper';
  paper.style.writingMode = vertical ? 'vertical-rl' : 'horizontal-tb';
  const renderer = new MarkdownRenderer();
  renderer.render(paper, text, {
    showToc: false,
    headingAnchors: false,
    tocTitle: '',
    copyLabel: '',
    copiedLabel: '',
  });
  paper.querySelectorAll('button').forEach(button => button.remove());
  document.body.append(paper);
  try {
    if (format === 'txt')
      return new Blob([paper.innerText], {type: 'text/plain;charset=utf-8'});
    if (format === 'docx') {
      const {Document, Paragraph, Packer, HeadingLevel} = await import('docx');
      const children = Array.from(paper.children).map(
        node =>
          new Paragraph({
            text: (node as HTMLElement).innerText,
            heading:
              node.tagName === 'H1'
                ? HeadingLevel.HEADING_1
                : node.tagName === 'H2'
                  ? HeadingLevel.HEADING_2
                  : undefined,
          }),
      );
      return await Packer.toBlob(new Document({sections: [{children}]}));
    }
    if (hasMath(text)) await typeset([paper]);
    await document.fonts.ready;
    if (format === 'pdf') {
      window.print();
      return;
    }
    const {toBlob} = await import('html-to-image');
    const image = await toBlob(paper, {
      pixelRatio: 2,
      style: {position: 'static'},
    });
    if (!image) throw Error('PNG');
    return image;
  } finally {
    paper.remove();
  }
}
