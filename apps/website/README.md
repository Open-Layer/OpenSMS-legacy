# Website

The website of the project, for `https://opensms.app`. It is static, in English and Spanish, and has no JavaScript. [ADR 0025](../../docs/adr/0025-website.md) explains the decisions, and [the deployment guide](../../docs/deployment.md#website) how it is published.

## Use it

You need Node.js 22.23.4 or later.

```bash
npm ci
npm run dev
```

`npm run dev` shows it at `http://localhost:4321`, also with the drafts of the privacy policy and the terms. `npm run check` finds errors, and `npm run build` creates the files to publish in `dist/`. GitHub Pages publishes each change that reaches `main`.

## Change it

| What | Where |
|---|---|
| Texts | `src/i18n/en.ts` and `src/i18n/es.ts`. `npm run check` fails if one of them does not have all the texts. |
| Privacy policy and terms | `src/legal/`, one file for each language |
| Support | `src/support/`, one file for each language |
| Screenshots | `src/assets/`, one for each language |
| Images for the shared links | `public/og-en.png` and `public/og-es.png` |

- Only write about what the available version of the app does.
- The screenshots only have invented names, texts and `555-01xx` numbers.
- The page blocks scripts, styles and images from other places, with the policy of `src/layouts/Base.astro`.

## Google Play

The badge of the home page opens the address of the app. Google Play answers "not found" until the app is public.

Google Play [asks for a privacy policy](https://support.google.com/googleplay/android-developer/answer/10144311) in a public address before it accepts the app. For this reason, publish the website before you send the app to review.

The badges in `src/assets/google-play-*.png` belong to Google, and the license of the project does not cover them. Follow [its rules](https://partnermarketinghub.withgoogle.com/brands/google-play/google-play/lockups-icons-badges/): do not change them, and use the one of each language.

## Change the privacy policy or the terms

A maintainer approved both texts on December 23, 2026. They must say what the app does, so review them when the app starts to use other data, or keeps it for a different time.

To change them, edit the two languages in `src/legal/`, ask a maintainer to approve the new text, and change its date in `src/legal/settings.ts`. With `approved: false`, a page exists only in `npm run dev`.

The settings of the app open `/privacy` and `/terms`, and `/es/privacy` and `/es/terms`. Google Play has the address of `/support`. Do not change these addresses.
