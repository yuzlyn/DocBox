import {PdfPages} from '../pdf/PdfPages';
import {useBookSettings} from '../pdf/useBookSettings';
import {ReadingOptions} from './ReadingOptions';
import {BottomSheet, Button} from '../ui/components';
import {useCallback, useEffect, useRef, useState} from 'react';
import {openShelfPdf, type ShelfBook} from '../data/books';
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

export function PdfScreen({book}: {book?: ShelfBook} = {}) {
  const {strings: s, settings: defaults} = useApp();
  /** 路由物件本身不帶 PDF 的 id（理由見 `readNoteIdFromHash`），所以直接讀網址。 */
  const noteId = book?.id ?? readNoteIdFromHash();
  const {settings, update, custom} = useBookSettings(
    book?.id ?? 'note:' + noteId,
    defaults,
  );
  const [layout, open] = useState(false);
  const [file, setFile] = useState<Blob>();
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
        const blob = book
          ? await openShelfPdf(book)
          : await getBlob(`${PDF_BLOB_PREFIX}${noteId}`);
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
        setFile(typed);
        if (book) {
          setTitle(book.title);
          return;
        }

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
  }, [noteId, book]);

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
          <>
            <IconButton
              icon="tune"
              label={s.readerLayout}
              onClick={() => open(true)}
            />
            <IconButton
              /* 字串表沒有獨立的「下載」鍵，取 `downloadUpdate` 的值（就是「下載」／
               「Download」／「Télécharger」）；比借 `export`（匯出）貼近這個動作。 */
              icon="download"
              label={s.downloadUpdate}
              onClick={download}
              disabled={!url}
            />
          </>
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
        ) : failed || !url || !file ? (
          <div className="pdf-status">
            <Icon name="picture_as_pdf" size={48} />
            <div className="t-title-medium pdf-status-text">
              {s.readerOpenFailed}
            </div>
          </div>
        ) : (
          <PdfPages
            id={book?.id ?? 'note:' + noteId}
            title={title || s.formatPdf}
            file={file}
            settings={settings}
            blocked={layout}
            loading={
              <div className="pdf-status">
                <Spinner />
              </div>
            }
            fallback={
              <iframe
                className="pdf-frame"
                src={url}
                title={title || s.formatPdf}
              />
            }
          />
        )}
      </div>
      <BottomSheet
        open={layout}
        onClose={() => open(false)}
        title={s.readerLayout}
      >
        <ReadingOptions pdf settings={settings} updateSettings={update} />
        {custom && <Button onClick={() => update()}>{s.readerInherit}</Button>}
      </BottomSheet>
    </div>
  );
}
