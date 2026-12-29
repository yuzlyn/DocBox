import './singleImage.css';

/** Only unwrap a single illustration, preserving mixed text, links and interactive pages. */
export function fitSingleImage(stage: HTMLElement) {
  const image = stage.querySelector<HTMLImageElement>('img[src]');
  const single =
    image &&
    !stage.textContent?.trim() &&
    stage.querySelectorAll(
      'img,svg,video,a[href],a[data-chapter],a[role="link"]',
    ).length === 1;
  stage.classList.toggle('singleImagePage', !!single);
  if (!single) return;
  image.removeAttribute('style');
  image.removeAttribute('width');
  image.removeAttribute('height');
  image.loading = 'eager';
  if (image.parentElement !== stage) stage.replaceChildren(image);
  return image;
}
