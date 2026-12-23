import {loadPdf} from '../pdf/loadPdf';

export async function pdfCover(file: Blob) {
  const task = await loadPdf(file);
  try {
    const page = await (await task.promise).getPage(1);
    const size = page.getViewport({scale: 1});
    const viewport = page.getViewport({
      scale: 360 / Math.max(size.width, size.height),
    });
    const canvas = document.createElement('canvas');
    canvas.width = Math.ceil(viewport.width);
    canvas.height = Math.ceil(viewport.height);
    await page.render({canvas, viewport}).promise;
    return await new Promise<Blob | undefined>(resolve =>
      canvas.toBlob(blob => resolve(blob ?? undefined), 'image/jpeg', 0.82),
    );
  } finally {
    await task.destroy();
  }
}
