import type { Texts } from './en';

const repository = 'https://github.com/Open-Layer/OpenSMS';
const googlePlay = 'https://play.google.com/store/apps/details?id=app.opensms';

/** Los textos en español. Usa las mismas palabras que la app (values-es/strings.xml). */
export const es: Texts = {
  title: 'OpenSMS, la app de mensajes que también usan tus sistemas',
  description:
    'App de SMS de código abierto para Android, con una API para tu red local. Tus sistemas envían mensajes con tu teléfono y tu SIM, sin otros servidores.',
  skip: 'Ir al contenido',
  home: 'OpenSMS, página principal',
  otherLanguage: 'English',
  nav: { label: 'Principal', app: 'La app', api: 'La API', limits: 'Antes de usarla' },
  hero: {
    title: 'La app de mensajes que también usan tus sistemas',
    lede: 'OpenSMS es una app de SMS de código abierto para Android. Activa su API, y tu tienda, tu servidor o un script podrán enviar mensajes con tu teléfono y tu SIM.',
    install: { text: 'Descargar en Google Play', url: googlePlay },
    code: { text: 'Ver el proyecto en GitHub', url: repository },
    guide: { text: 'Leer la guía de la API (en inglés)', url: `${repository}/blob/main/docs/api-guide.md` },
  },
  route: {
    label: 'Un sistema de la red local le pide al teléfono que envíe un mensaje. El teléfono se lo envía a Julia con su SIM.',
    network: 'Tu red local',
    system: 'Tu sistema',
    message: 'Hola, Julia. Tu pedido 1024 ya está listo. Te esperamos hasta las 6.',
    screen: 'Lista de conversaciones en OpenSMS',
    exit: 'Con tu SIM',
    person: 'El teléfono de Julia',
  },
  app: {
    title: 'Para los mensajes de todos los días',
    intro: 'Reemplaza la app de mensajes del teléfono, y la API está desactivada hasta que tú la actives.',
    screen: 'Conversación en OpenSMS: un mensaje sobre un pedido que envió un sistema, y la respuesta de Julia',
    points: [
      { name: 'Encuentra cualquier mensaje', detail: 'Busca por texto, por nombre o por número.' },
      { name: 'Responde desde la notificación', detail: 'O márcalo como leído, sin abrir la app.' },
      { name: 'Elige la SIM', detail: 'Con dos SIM, tú decides cuál envía cada mensaje.' },
      { name: 'Escribe a varias personas', detail: 'Cada una recibe su propio mensaje, y ves cuántos SMS cuesta.' },
      { name: 'Conserva tus mensajes', detail: 'Los guarda Android, así que siguen ahí si cambias de app.' },
      { name: 'Comparte solo lo que quieras', detail: 'Leer tus contactos es opcional. Sin ese permiso, ves los números.' },
    ],
  },
  api: {
    title: 'Una solicitud, y el teléfono hace el resto',
    intro: 'La API funciona dentro del teléfono. La puede usar cualquier lenguaje que haga solicitudes HTTP.',
    request: 'Solicitud',
    answer: 'Respuesta',
    follow: 'Qué pasa con el mensaje',
    statuses: [
      { code: 'QUEUED', detail: 'El teléfono lo guardó y lo enviará.' },
      { code: 'SUBMITTED', detail: 'Android lo tiene, todavía sin resultado.' },
      { code: 'SENT', detail: 'La red móvil lo aceptó.' },
      { code: 'DELIVERED', detail: 'El otro teléfono lo tiene, si la operadora lo informa.' },
    ],
    screen: 'Panel de la API en OpenSMS, con los totales de los mensajes, la SIM y la actividad',
    points: [
      { name: 'Muchas personas, una solicitud', detail: 'El teléfono envía los mensajes uno por uno, con la pausa que elijas.' },
      { name: 'Envíalo después', detail: 'Programa los mensajes hasta con un año de anticipación, y cancélalos mientras no se envíen.' },
      { name: 'Sin duplicados', detail: 'Si no hay respuesta, repite la solicitud con la misma clave. Durante 24 horas, el teléfono no la envía otra vez.' },
      { name: 'Webhooks firmados', detail: 'El teléfono le avisa a tu sistema qué pasa con cada mensaje. Nunca incluye el texto.' },
      { name: 'Una clave para cada sistema', detail: 'Revoca una, y las demás siguen funcionando.' },
      { name: 'Dos SIM se turnan', detail: 'O pide una de ellas en la solicitud.' },
    ],
    contract: { text: 'Ver el contrato completo (OpenAPI, en inglés)', url: `${repository}/blob/main/docs/openapi.yaml` },
  },
  limits: {
    title: 'Antes de usarla',
    points: [
      { name: 'La API no cifra', detail: 'Otra persona en la misma red podría leer los mensajes y la clave de API. Úsala solo en una red de confianza, o por una VPN. Si activas Firebase para enviar desde internet, Google también puede leerlos.' },
      { name: 'Paga tu plan móvil', detail: 'Cada SMS tiene el precio de tu plan. Las operadoras pueden bloquear una línea que envía el mismo texto a muchas personas.' },
      { name: 'No hay chats RCS', detail: 'Android no los ofrece a otras apps. Si los usas ahora, desactívalos antes de cambiar.' },
      { name: 'Faltan algunas partes', detail: 'Los MMS, las conversaciones de grupo, el bloqueo de números y recibir las respuestas por webhooks todavía no existen.' },
    ],
  },
  privacyLine: 'OpenSMS no tiene cuentas, telemetría ni servidores propios. Tus mensajes van de tu teléfono a tu operadora. Las solicitudes de tus sistemas pasan por Google solo si activas Firebase.',
  footer: {
    label: 'Proyecto',
    license: 'Software de Grupo EFE, S.A., con la licencia Apache 2.0.',
    code: { text: 'Código', url: repository },
    guide: { text: 'Guía de la API', url: `${repository}/blob/main/docs/api-guide.md` },
    changes: { text: 'Cambios', url: `${repository}/blob/main/CHANGELOG.md` },
  },
  support: {
    title: 'Soporte',
    description: 'Cómo pedir ayuda con OpenSMS, y qué hacer con los problemas más comunes.',
    contact: 'Escríbenos, en español o en inglés, a',
  },
  legal: {
    draft: 'Borrador. Nadie ha aprobado este texto, y no forma parte del sitio publicado.',
    effective: 'En vigor desde el',
    contactTitle: 'Contacto',
    pendingEmail: '[dirección por definir]',
    privacy: {
      title: 'Política de privacidad',
      description: 'Qué hace OpenSMS con tus mensajes, tus contactos y los datos de la API.',
      contact: 'Grupo EFE, S.A. es responsable de OpenSMS. Escríbenos sobre tu privacidad a',
    },
    terms: {
      title: 'Términos y condiciones',
      description: 'Qué aceptas cuando usas OpenSMS: costos, responsabilidades y límites.',
      contact: 'Grupo EFE, S.A. publica OpenSMS. Escríbenos sobre estos términos a',
    },
  },
};
