declare module 'foliate-js/mobi.js' {
  export interface MobiLink {
    label: string;
    href: string;
    subitems?: MobiLink[];
  }
  export interface PalmBook {
    metadata: {title?: string; author?: string[]; language?: string};
    toc?: MobiLink[];
    sections: {load?: () => Promise<string>}[];
    splitTOCHref(href: string): [number, unknown];
    getCover(): Promise<Blob | undefined>;
    destroy(): void;
  }
  export class MOBI {
    constructor(options: {unzlib: (bytes: Uint8Array) => Uint8Array});
    open(file: Blob): Promise<PalmBook>;
  }
}
