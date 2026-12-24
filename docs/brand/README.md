# Brand

The name is **OpenSMS**, in one word. The project is not related to [daslearning-org/OpenSMS](https://github.com/daslearning-org/OpenSMS), which has the same name.

| File | What it is |
|---|---|
| [logo.svg](logo.svg) | The logo without a background. Its colors change with the light or dark theme. |
| [icon.svg](icon.svg) | The icon of the app, with its background. Android cuts the edges, so nothing important is near them. |

## Colors

| Use | Light | Dark |
|---|---|---|
| Line of the logo | `#13211A` | `#E6EFE9` |
| Dot of the logo | `#0E5C42` | `#63CFA2` |
| Background of the icon | `#EEF2EE` | |

The titles of the website use Roboto Slab, with the Apache-2.0 license. The other texts use the font of each system.

## Copies

The app and the website need their own copy. If the logo changes, change these files too:

- `apps/mobile/app/src/main/res/drawable/ic_launcher_foreground.xml`, and `ic_launcher_background` in `values/colors.xml`.
- `apps/website/public/`: `favicon.svg`, `apple-touch-icon.png`, `og-en.png` and `og-es.png`.
- `apps/website/src/components/Logo.astro`.
