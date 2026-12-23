export async function loadPdf(file: Blob | string) {
  const pdf = await import('pdfjs-dist');
  pdf.GlobalWorkerOptions.workerSrc = (
    await import('pdfjs-dist/build/pdf.worker.min.mjs?url')
  ).default;
  return pdf.getDocument({
    ...(typeof file === 'string'
      ? {url: file}
      : {data: await file.arrayBuffer()}),
    useSystemFonts: true,
  });
}
