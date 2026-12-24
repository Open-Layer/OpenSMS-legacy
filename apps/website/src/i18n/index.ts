import { en } from './en';
import { es } from './es';

export type Language = 'en' | 'es';

export const texts = { en, es };

/** The address of each page in each language. They end in a slash because each page is a folder. The app opens the legal ones. */
export const paths = {
  home: { en: '/', es: '/es/' },
  support: { en: '/support/', es: '/es/support/' },
  privacy: { en: '/privacy/', es: '/es/privacy/' },
  terms: { en: '/terms/', es: '/es/terms/' },
};

export type Page = keyof typeof paths;
