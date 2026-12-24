OpenSMS no tiene cuentas, anuncios ni analítica, y el proyecto no tiene ningún servidor que reciba tus datos. Grupo EFE, S.A. nunca ve tus mensajes, tus contactos ni tu número de teléfono.

Tus datos salen del teléfono solo cuando envías un mensaje, o cuando decides conectar tus propios sistemas.

## Qué usa OpenSMS

| Datos | Para qué |
|---|---|
| Tus SMS | Para recibirlos, mostrarlos, buscarlos y enviarlos, porque OpenSMS es tu app de mensajes. |
| Tus contactos | Para mostrar nombres en lugar de números, y elegir a quién escribir. Es opcional. |
| Las tarjetas SIM y su estado | Para elegir cuál envía cada mensaje, y saber si puede enviar. |
| Las notificaciones | Para avisarte que llegó un mensaje. Es opcional. |
| La red | Solo para la API, sus webhooks y Firebase, si los activas. |

OpenSMS no usa tu ubicación, tus archivos, tu cámara ni tu micrófono.

## Qué se queda en el teléfono

| Datos | Por cuánto tiempo |
|---|---|
| Tus mensajes, en el almacén de mensajes de Android | Hasta que los elimines. Siguen ahí si cambias de app o desinstalas OpenSMS. |
| Lo que tus sistemas enviaron por la API: los números, el texto, el resultado y la dirección de cada sistema | 30 días. Puedes elegir de 1 a 365. |
| El resultado de los mensajes que escribes en el teléfono, sin el número ni el texto | Lo mismo. |
| El registro de seguridad: cambios en la API y sus claves, y direcciones bloqueadas | Lo mismo. |
| El registro de los avisos que recibieron tus sistemas, sin números ni textos | 7 días. |

Lo que todavía no ha terminado se queda hasta que termine. Si eliminas un mensaje, OpenSMS también borra su número y su texto de los datos de la API.

OpenSMS guarda estos datos en su almacenamiento privado, que Android cifra. De las claves de API guarda solo un hash, y cifra los secretos de los webhooks con una clave que Android protege. Las copias de seguridad de Android no incluyen nada de esto. Al desinstalar la app, se borra.

Otras apps a las que permitas leer tus SMS también pueden leer los mensajes del almacén de Android.

## Cuándo salen tus datos del teléfono

**Cuando envías un mensaje.** Tu operadora y la de la otra persona reciben el número y el texto. Los SMS no tienen cifrado de extremo a extremo.

**Si activas la API.** Está desactivada por defecto. Los sistemas que tienen una clave pueden enviar mensajes, y leer los que se enviaron por la API. Pueden leer todos los SMS del teléfono solo si además lo permites, con otra opción.

La API funciona en tu red local y no cifra lo que envía. Otra persona en la misma red podría leerlo. Úsala solo en una red de confianza, o por una VPN.

**Si activas Firebase.** Está desactivado por defecto. Tus sistemas pueden enviar las solicitudes por internet, con un proyecto de Firebase que es tuyo. Google las lleva hasta el teléfono y puede leer los números, los textos y la clave de API. También recibe un identificador de esta instalación de la app. Al desactivarlo, el teléfono deja de recibirlas.

**Si añades un webhook.** OpenSMS envía a esa dirección el número de teléfono y el estado de los mensajes de la API, y la referencia que escribió tu sistema. Nunca envía el texto.

Tú eliges esos sistemas y esas direcciones. Lo que hagan con los datos depende de quien los administra.

No vendemos tus datos ni los compartimos con nadie.

## Qué puedes hacer

- Quitar el permiso de los contactos o de las notificaciones, en los ajustes de Android.
- Desactivar la API o Firebase, revocar las claves y eliminar los webhooks.
- Elegir cuántos días conserva OpenSMS la actividad de la API.
- Eliminar mensajes y conversaciones.
- Elegir otra app de mensajes, o desinstalar OpenSMS.

No tenemos una copia de tus datos, así que no hay nada que pedirnos que borremos.

## Este sitio

No usa cookies, analítica ni formularios. Cloudflare, que administra su dirección, y GitHub, que lo aloja, pueden recibir la dirección IP de cada visitante, como pasa con cualquier sitio. GitHub [la conserva por seguridad](https://docs.github.com/en/pages/getting-started-with-github-pages/what-is-github-pages) (en inglés). Nosotros no la recibimos.

## Cambios

Si esta política cambia, publicaremos aquí la nueva versión, con su fecha. El código del proyecto conserva todas las anteriores.
