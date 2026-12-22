import {createNote} from './note';
import {putBlob} from './db';

async function pdfText(file: File) {
  const pdf = await import('pdfjs-dist');
  pdf.GlobalWorkerOptions.workerSrc = (
    await import('pdfjs-dist/build/pdf.worker.min.mjs?url')
  ).default;
  const task = pdf.getDocument({
    data: await file.arrayBuffer(),
    useSystemFonts: true,
  });
  try {
    const doc = await task.promise;
    const pages: string[] = [];
    for (let i = 1; i <= doc.numPages; i++) {
      const page = await doc.getPage(i);
      const {items} = await page.getTextContent();
      pages.push(
        items
          .map(item =>
            'str' in item ? item.str + (item.hasEOL ? '\n' : '') : '',
          )
          .join(''),
      );
      page.cleanup();
    }
    return pages.join('\n\n');
  } finally {
    await task.destroy();
  }
}

export async function importDocument(file: File, notebookTag: string) {
  const note = createNote({
    title: file.name.replace(/\.[^.]+$/, ''),
    notebookTag,
  });
  const ext = file.name.split('.').pop()?.toLowerCase() || '';
  if (ext === 'pdf' || file.type === 'application/pdf') {
    note.sourceFormat = 'pdf';
    note.content = await pdfText(file);
    await putBlob('pdf:' + note.id, file);
  } else if (['docx', 'htm', 'html', 'xhtml'].includes(ext)) {
    const {default: Turndown} = await import('turndown');
    const html =
      ext === 'docx'
        ? (
            await (
              await import('mammoth')
            ).convertToHtml({arrayBuffer: await file.arrayBuffer()})
          ).value
        : await file.text();
    note.sourceFormat = ext === 'docx' ? 'docx' : 'html';
    note.content = new Turndown({headingStyle: 'atx', codeBlockStyle: 'fenced'})
      .remove(['script', 'style', 'iframe'])
      .turndown(html);
  } else {
    note.sourceFormat = ['md', 'markdown'].includes(ext) ? 'markdown' : 'text';
    note.content = await file.text();
  }
  return note;
}
