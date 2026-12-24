const repository = 'https://github.com/Open-Layer/OpenSMS';
const googlePlay = 'https://play.google.com/store/apps/details?id=app.opensms';

/** The texts in English. src/i18n/es.ts must have the same ones. Only write about what the app already does. */
export const en = {
  title: 'OpenSMS, the messaging app your own systems can use too',
  description:
    'Open source SMS app for Android with an API for your local network. Your systems send texts through your phone, with your SIM and without other servers.',
  skip: 'Skip to the content',
  home: 'OpenSMS, home page',
  otherLanguage: 'Español',
  nav: { label: 'Main', app: 'The app', api: 'The API', limits: 'Before you use it' },
  hero: {
    title: 'The messaging app your own systems can use too',
    lede: 'OpenSMS is an open source SMS app for Android. Turn on its API, and your shop, your server or a script can send texts through your phone, with your SIM.',
    install: { text: 'Get it on Google Play', url: googlePlay },
    code: { text: 'See the project on GitHub', url: repository },
    guide: { text: 'Read the API guide', url: `${repository}/blob/main/docs/api-guide.md` },
  },
  route: {
    label: 'A system of the local network asks the phone to send a message. The phone sends it with its SIM to Julia.',
    network: 'Your local network',
    system: 'Your system',
    message: 'Hi Julia, your order 1024 is ready. We are open until 6 pm.',
    screen: 'List of conversations in OpenSMS',
    exit: 'With your SIM',
    person: 'Julia’s phone',
  },
  app: {
    title: 'For your everyday messages',
    intro: 'It replaces the messaging app of the phone, and the API stays off until you turn it on.',
    screen: 'Conversation in OpenSMS: a message about an order that a system sent, and the answer of Julia',
    points: [
      { name: 'Find any message', detail: 'Search by text, by name or by number.' },
      { name: 'Answer from the notification', detail: 'Or mark it as read, without opening the app.' },
      { name: 'Choose the SIM', detail: 'With two SIMs, you decide which one sends each message.' },
      { name: 'Write to several people', detail: 'Each one receives a separate message, and you see how many SMS it costs.' },
      { name: 'Keep your messages', detail: 'Android stores them, so they are still there if you change to another app.' },
      { name: 'Share only what you want', detail: 'Reading your contacts is optional. Without it, you see the numbers.' },
    ],
  },
  api: {
    title: 'One request, and the phone does the rest',
    intro: 'The API runs inside the phone. Any language that can make an HTTP request can use it.',
    request: 'Request',
    answer: 'Answer',
    follow: 'What happens to the message',
    statuses: [
      { code: 'QUEUED', detail: 'The phone stored it and will send it.' },
      { code: 'SUBMITTED', detail: 'Android has it, without a result yet.' },
      { code: 'SENT', detail: 'The mobile network accepted it.' },
      { code: 'DELIVERED', detail: 'The other phone has it, if the carrier reports it.' },
    ],
    screen: 'Panel of the API in OpenSMS, with the totals of the messages, the SIM and the activity',
    points: [
      { name: 'Many people, one request', detail: 'The phone sends the messages one by one, with a pause that you choose.' },
      { name: 'Send it later', detail: 'Schedule the messages up to a year ahead, and cancel them until they are sent.' },
      { name: 'No duplicates', detail: 'If there is no answer, repeat the request with the same key. For 24 hours, the phone does not send it again.' },
      { name: 'Signed webhooks', detail: 'The phone tells your system what happens to each message. It never includes the text.' },
      { name: 'A key for each system', detail: 'Revoke one, and the others keep working.' },
      { name: 'Two SIMs take turns', detail: 'Or ask for one of them in the request.' },
    ],
    contract: { text: 'See the complete contract (OpenAPI)', url: `${repository}/blob/main/docs/openapi.yaml` },
  },
  limits: {
    title: 'Before you use it',
    points: [
      { name: 'The API does not encrypt', detail: 'Someone else on the same network could read the messages and the API key. Use it only on a network that you trust, or through a VPN. If you turn on Firebase to send from the internet, Google can read them too.' },
      { name: 'Your mobile plan pays', detail: 'Each SMS has the price of your plan. Carriers can block a line that sends the same text to many people.' },
      { name: 'There are no RCS chats', detail: 'Android does not offer them to other apps. If you use them now, turn them off before you change.' },
      { name: 'Some parts are missing', detail: 'MMS, group conversations, blocking numbers and receiving the answers through webhooks do not exist yet.' },
    ],
  },
  privacyLine: 'OpenSMS has no accounts, no telemetry and no server of its own. Your messages go from your phone to your carrier. The requests of your systems go through Google only if you turn on Firebase.',
  footer: {
    label: 'Project',
    license: 'Software of Grupo EFE, S.A., with the Apache 2.0 license.',
    code: { text: 'Code', url: repository },
    guide: { text: 'API guide', url: `${repository}/blob/main/docs/api-guide.md` },
    changes: { text: 'Changes', url: `${repository}/blob/main/CHANGELOG.md` },
  },
  support: {
    title: 'Support',
    description: 'How to ask for help with OpenSMS, and what to do about the most common problems.',
    contact: 'Write to us, in English or Spanish, at',
  },
  legal: {
    draft: 'Draft. Nobody has approved this text, and it is not part of the published website.',
    effective: 'In force since',
    contactTitle: 'Contact',
    pendingEmail: '[address to be defined]',
    privacy: {
      title: 'Privacy policy',
      description: 'What OpenSMS does with your messages, your contacts and the data of the API.',
      contact: 'Grupo EFE, S.A. is responsible for OpenSMS. Write to us about your privacy at',
    },
    terms: {
      title: 'Terms and conditions',
      description: 'What you accept when you use OpenSMS: costs, responsibilities and limits.',
      contact: 'Grupo EFE, S.A. publishes OpenSMS. Write to us about these terms at',
    },
  },
};

export type Texts = typeof en;
