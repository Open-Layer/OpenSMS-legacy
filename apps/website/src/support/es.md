Cuéntanos qué querías hacer, qué pasó, el modelo de tu teléfono, y tus versiones de Android y de OpenSMS.

**No nos envíes tus mensajes, números de teléfono ni claves de API**, tampoco en una captura de pantalla. No los necesitamos para ayudarte.

También puedes [informar de un error en GitHub](https://github.com/Open-Layer/OpenSMS/issues), donde cualquiera puede leerlo. Si es un problema de seguridad, no lo publiques: sigue [estos pasos](https://github.com/Open-Layer/OpenSMS/security/policy) (en inglés).

## No recibo mensajes

- Abre OpenSMS y comprueba que es la app de mensajes predeterminada. Si no lo es, la app te avisa y te deja elegirla.
- Activa las notificaciones. Sin ellas, los mensajes llegan, pero OpenSMS no puede avisarte.
- Si usabas los chats RCS en otra app, desactívalos allí. OpenSMS solo recibe SMS.
- Las fotos y los mensajes de grupo son MMS, y OpenSMS todavía no puede recibirlos. Se pierden mientras es la app predeterminada. Si los necesitas, usa otra app de mensajes por ahora.

## Un mensaje no se envió

- Abre la conversación. Debajo del mensaje, OpenSMS dice por qué: por ejemplo, no había señal o la SIM no estaba disponible.
- Comprueba con tu operadora que tienes saldo, y que tu plan permite enviar SMS a ese número.

## Mi sistema no se conecta a la API

- Comprueba que la API está activada, y que el teléfono y tu sistema están en la misma red.
- Vuelve a copiar la dirección desde la app. La red puede darle otra al teléfono.
- Prueba con otra red. Algunas redes Wi-Fi para invitados no dejan que los dispositivos se vean entre sí.
- Si la respuesta es `401`, revisa la clave de API. Después de 10 incorrectas, el teléfono bloquea esa dirección durante 15 minutos.

La [guía de la API](https://github.com/Open-Layer/OpenSMS/blob/main/docs/api-guide.md#errors) (en inglés) explica los demás errores.

## La API se detiene sola

Algunos teléfonos detienen las apps que no estás usando. En OpenSMS, abre **Ajustes > Conexión > Ahorro de batería**. Ahí se explica qué cambiar en tu teléfono.
