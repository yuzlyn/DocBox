/**
 * PDF 檢視器（`#/pdf/<noteId>`）。
 *
 * Android 版用 `PdfRenderer` 逐頁點陣化，那是因為 Android 沒有內建檢視器可用。
 * 瀏覽器**本來就有** PDF 檢視器（pdf.js／預覽外掛），做得比我們自己重寫一份好得多，
 * 所以這裡的正確做法是把它嵌進 iframe，而不是在 JS 裡重造 PDFBox。
 *
 * 幾個刻意的決定：
 * 1. PDF 的位元組存在 IndexedDB 的 `blobs`／`pdf:<noteId>`（與筆記分開，
 *    不然幾 MB 的二進位會跟著每次 `loadAllNotes()` 一起被讀出來）。
 * 2. 用 object URL 而不是 data URL：data URL 要把整份檔案 base64 編碼一次，
 *    10MB 的 PDF 會在編碼時卡住主執行緒，而且 Safari 對它的長度有意見。
 * 3. object URL 一定要 revoke。它把整個 Blob 釘在記憶體裡，
 *    不釋放的話每開一份 PDF 就多留一份，開十本就爆。
 */
import {useCallback, useEffect, useRef, useState} from 'react';
import {getBlob, getNote} from '../data/db';
import {goBack} from '../shell';
import {useApp} from '../state/app';
import {IconButton, Spinner, TopAppBar} from '../ui/components';
import {Icon} from '../ui/Icon';
import './library.css';

/** 與 `books.ts` 的 `BLOB_PREFIX` 不同：PDF 是筆記的附件，不是書櫃裡的書。 */
const PDF_BLOB_PREFIX = 'pdf:';

/**
 * 從網址取得筆記 id。
 *
 * `shell.tsx` 的 `parsePath` 只認 `#/reader/:id` 與 `#/note/:id`，而這支檔案
 * 不在可以改動的範圍內，所以 PDF 的 id 由這裡自己解析。兩種寫法都接受，
 * 呼叫端用哪一種都不會壞：
 *   `#/pdf/<noteId>`      —— 與 `/reader/:id` 同一個形狀
 *   `#/pdf?note=<noteId>` —— 查詢參數，之後要加 `&page=3` 之類的延伸比較容易
 */
function readNoteIdFromHash(): string {
  const hash = window.location.hash.replace(/^#/, '');
  const [path, query = ''] = hash.split('?');
  const segments = path.split('/').filter(Boolean);
  if (segments[0] === 'pdf' && segments[1])
    return decodeURIComponent(segments[1]);
  try {
    const params = new URLSearchParams(query);
    return params.get('note') ?? params.get('id') ?? '';
  } catch {
    return '';
  }
}

export function PdfScreen() {
  const {strings: s} = useApp();
  /** 路由物件本身不帶 PDF 的 id（理由見 `readNoteIdFromHash`），所以直接讀網址。 */
  const noteId = useRef(readNoteIdFromHash()).current;
  const [url, setUrl] = useState('');
  const [title, setTitle] = useState('');
  const [loading, setLoading] = useState(true);
  const [failed, setFailed] = useState(false);

  /**
   * 存一份給卸載時撤銷。
   *
   * 不能只靠 effect 的區域變數：`revokeObjectURL` 要在「新的 URL 已經確定會被丟掉」
   * 的那一刻執行，而 cleanup 執行的時間點與 React 的重繪順序綁在一起，
   * 用 ref 保存目前這一個才不會撤銷到剛建立的那一份。
   */
  const urlRef = useRef('');

  useEffect(() => {
    let alive = true;
    setLoading(true);
    setFailed(false);

    const release = () => {
      if (urlRef.current) {
        URL.revokeObjectURL(urlRef.current);
        urlRef.current = '';
      }
    };

    void (async () => {
      try {
        const blob = await getBlob(`${PDF_BLOB_PREFIX}${noteId}`);
        if (!alive) return;
        if (!blob) {
          setFailed(true);
          return;
        }
        // 型別用 blob 自己的；某些舊筆記存進來時沒帶 MIME，補一個才不會被瀏覽器下載。
        const typed =
          blob.type === 'application/pdf'
            ? blob
            : new Blob([blob], {type: 'application/pdf'});
        release();
        const next = URL.createObjectURL(typed);
        urlRef.current = next;
        setUrl(next);

        // 標題只是錦上添花：筆記讀不到時仍然要能看 PDF，所以不進同一個 try。
        try {
          const note = await getNote(noteId);
          if (alive && note?.title) setTitle(note.title);
        } catch {
          // 標題拿不到就留空，頂欄會退成檔名。
        }
      } catch {
        if (alive) setFailed(true);
      } finally {
        if (alive) setLoading(false);
      }
    })();

    return () => {
      alive = false;
      release();
    };
  }, [noteId]);

  /**
   * 下載。
   *
   * 直接給 `<a download>` 一個 object URL 就好：filenames 由 `download` 屬性給，
   * 不必自己讀 Blob 再組 data URL。Safari 會忽略 `download` 而在新分頁開，
   * 那也還是「看得到、存得下來」，比假裝下載成功好。
   */
  const download = useCallback(() => {
    if (!url) return;
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = `${(title || noteId || 'document').replace(/[/\\:*?"<>|]/g, '_')}.pdf`;
    anchor.rel = 'noopener';
    document.body.appendChild(anchor);
    anchor.click();
    anchor.remove();
  }, [url, title, noteId]);

  return (
    <div className="pdf-root">
      <TopAppBar
        /* 筆記標題讀不到時退回「PDF 文件」這個型別名：空字串的頂欄看起來像壞掉。 */
        title={title || s.formatPdf}
        onBack={goBack}
        backLabel={s.back}
        actions={
          <IconButton
            /* 字串表沒有獨立的「下載」鍵，取 `downloadUpdate` 的值（就是「下載」／
               「Download」／「Télécharger」）；比借 `export`（匯出）貼近這個動作。 */
            icon="download"
            label={s.downloadUpdate}
            onClick={download}
            disabled={!url}
          />
        }
      />

      <div className="pdf-body">
        {loading ? (
          <div className="pdf-status">
            <Spinner />
            <div className="t-body-medium pdf-status-text">
              {s.readerOpening}
            </div>
          </div>
        ) : failed || !url ? (
          <div className="pdf-status">
            <Icon name="picture_as_pdf" size={48} />
            <div className="t-title-medium pdf-status-text">
              {s.readerOpenFailed}
            </div>
          </div>
        ) : (
          /*
            原生檢視器。`title` 是給螢幕閱讀器的：iframe 裡的內容屬於另一個文件，
            我們拿不到它的可及性樹，只能在外層描述這裡是什麼。
          */
          <iframe
            className="pdf-frame"
            src={url}
            title={title || s.formatPdf}
          />
        )}
      </div>
    </div>
  );
}
