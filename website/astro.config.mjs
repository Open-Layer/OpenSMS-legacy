// @ts-check
import { defineConfig } from 'astro/config';

// https://docs.astro.build/en/reference/configuration-reference/
export default defineConfig({
  site: 'https://opensms.app',
  i18n: {
    locales: ['en', 'es'],
    defaultLocale: 'en',
  },
  // The security policy of src/layouts/Base.astro does not allow styles or fonts inside the page.
  build: { inlineStylesheets: 'never' },
  vite: { build: { assetsInlineLimit: 0 } },
  devToolbar: { enabled: false },
});
