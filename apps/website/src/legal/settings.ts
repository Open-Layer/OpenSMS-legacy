/**
 * The website has the privacy policy and the terms only when a maintainer approves their text.
 * See https://github.com/Open-Layer/OpenSMS/issues/16.
 */
export const legal = {
  /** Where people can write. Google Play requires it for the privacy policy. */
  email: 'admin@opensms.app',
  /** While `approved` is `false`, the page only exists in `npm run dev`. `effective` is its first day, such as `2026-12-31`. */
  privacy: { approved: true, effective: '2026-12-23' },
  terms: { approved: true, effective: '2026-12-23' },
};

const { email, privacy, terms } = legal;

if (privacy.approved && !(email && privacy.effective)) {
  throw new Error('The approved privacy policy needs an email and a date in src/legal/settings.ts');
}
if (terms.approved && !(email && terms.effective && privacy.approved)) {
  throw new Error('The approved terms need an email, a date and the privacy policy in src/legal/settings.ts');
}
