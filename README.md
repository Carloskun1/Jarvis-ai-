# DCM JARVIS

Asistente personal para Android con interfaz holográfica, voz en español, conversación con IA
y automatización del teléfono mediante Intents del sistema.

Desarrollado por DCM · DCM SOFTWARE
Paquete: `com.dcm.jarvis` · Versión 1.0.0 · Android 8.0+ (minSdk 26, targetSdk 35)

---

## 1. Qué hace

| Función | Estado | Qué usa |
|---|---|---|
| Hablar (STT español) | Real | `SpeechRecognizer` del sistema, detección de fin de habla |
| Responder hablando (TTS) | Real | `TextToSpeech`, selector de voz, velocidad y tono |
| Conversación con IA | Real | API OpenAI-compatible o Google Gemini (clave del usuario) |
| Memoria contextual | Real | Historial enviado al modelo (ventana configurable) |
| Historial local | Real | Room (borrable) |
| Ajustes persistentes | Real | DataStore |
| Claves API | Real | AES-GCM + AndroidKeyStore (nunca en el APK ni en el repo) |
| Abrir apps, linterna, hora, cámara, ubicación, búsqueda web | Real | Intents, `CameraManager`, `FusedLocationProviderClient`, `ACTION_WEB_SEARCH` |
| Llamar / WhatsApp / SMS | Real con confirmación | `ACTION_DIAL` (el usuario pulsa llamar), `wa.me`, `ACTION_SENDTO` |
| Visión (describir fotos) | Real | CameraX + proveedor con visión (base64) |
| Servicio en primer plano | Real, opcional | `startForeground` tipo `microphone`, notificación persistente |
| Arranque animado + núcleo reactivo | Real | Compose Canvas, animación ligada al estado del asistente |

**No hay IA simulada.** Todas las respuestas de conversación proceden del proveedor configurado.
Si no hay clave o no hay red, la app lo dice y solo funcionan los comandos locales del teléfono.

---

## 2. Requisitos

- Android Studio Ladybug o superior (o JDK 17 + Android SDK 35).
- Dispositivo u emulador con Android 8.0 (API 26) o superior.
- Conexión a Internet para la conversación con IA y la búsqueda web.
- Una clave API de OpenAI (o cualquier endpoint compatible) **o** de Google Gemini.

---

## 3. Compilar

```bash
# local.properties con la ruta del SDK
echo "sdk.dir=/ruta/a/Android/Sdk" > local.properties

./gradlew testDebugUnitTest   # tests del intérprete de comandos
./gradlew assembleDebug       # APK de depuración
./gradlew assembleRelease     # APK release (firmado solo si hay keystore)
```

El APK de depuración queda en `app/build/outputs/apk/debug/app-debug.apk`.

### Instalación en el teléfono

1. Descarga `app-debug.apk` (o el artifact `dcm-jarvis-debug` de GitHub Actions).
2. Activa «Instalar apps de origen desconocido» para el navegador o el explorador de archivos.
3. Instala y abre. El paquete de depuración es `com.dcm.jarvis.debug`, así que puede convivir
   con la versión release.

O por cable:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## 4. GitHub Actions

`.github/workflows/android.yml` se ejecuta en cada push a `main`/`master`, en pull requests y
manualmente (`workflow_dispatch`):

1. JDK 17 + Gradle con caché.
2. `./gradlew testDebugUnitTest` (si falla, el workflow falla y muestra el error).
3. `./gradlew assembleDebug` → artifact **dcm-jarvis-debug**.
4. `./gradlew assembleRelease` → artifact **dcm-jarvis-release**.
5. Informe de tests como artifact.

Para firmar el APK release, añade estos secretos al repositorio
(Settings › Secrets and variables › Actions):

| Secreto | Contenido |
|---|---|
| `KEYSTORE_BASE64` | tu `.jks` codificado: `base64 -w0 mi-release.jks` |
| `KEYSTORE_PASSWORD` | contraseña del almacén |
| `KEY_ALIAS` | alias de la clave |
| `KEY_PASSWORD` | contraseña de la clave |

Sin esos secretos el APK release se genera **sin firmar** (útil para revisar, no para instalar).

Descarga: pestaña **Actions** › última ejecución › **Artifacts**.

---

## 5. Configurar la IA

Abre **Ajustes › Inteligencia artificial** dentro de la app.

**OpenAI o compatible** (OpenAI, Azure OpenAI, Groq, OpenRouter, Ollama/LM Studio expuesto en red):

- Dirección base: `https://api.openai.com/v1` (o la de tu proveedor)
- Modelo: `gpt-4o-mini` por defecto
- Modelo de visión: el que admita imágenes
- Clave API: se guarda cifrada con AndroidKeyStore

**Google Gemini**:

- Modelo: `gemini-2.0-flash` por defecto
- Clave API de Google AI Studio

La clave nunca se escribe en el código, en el repositorio ni en los logs: se cifra con
AES-256-GCM usando una clave del AndroidKeyStore (`SecureKeyStore`) y se puede borrar desde
Ajustes › Privacidad.

---

## 6. Permisos y privacidad

Se piden solo al usar la función correspondiente, desde **Ajustes › Permisos** o desde la
pantalla que los necesita:

- `RECORD_AUDIO` — hablar con el asistente.
- `CAMERA` — función Ver.
- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` — función Lugar.
- `POST_NOTIFICATIONS` (Android 13+) — notificación del servicio en primer plano.
- `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` — «Siempre activo» (API 34+).
- `CALL_PHONE` y `READ_CONTACTS` son opcionales y solo se piden desde **Ajustes › Permisos**:
  sin `CALL_PHONE` la llamada se abre en el marcador para que el usuario la confirme; sin
  `READ_CONTACTS` se puede dictar el número a mano.
- `QUERY_ALL_PACKAGES` no se usa; las apps se resuelven con `<queries>` para los paquetes conocidos
  y con `ACTION_MAIN` para el resto.

Privacidad:

- Nada se envía a ningún servidor salvo el texto (y la foto, si usas Ver) al proveedor que configures.
- El historial se guarda solo en el teléfono, en Room; se puede desactivar o borrar.
- El micrófono solo se abre cuando pulsas hablar o cuando el servicio «Siempre activo» está
  activado y visible en la notificación. La app nunca afirma estar escuchando si el servicio está apagado.
- La captura de cámara se envía al proveedor de visión solo cuando pides la descripción.

---

## 7. Comandos de voz/texto que se ejecutan sin IA

- «abre WhatsApp / YouTube / <app instalada>»
- «llama a <contacto>» (abre el marcador con el número)
- «envía un mensaje a <contacto>» / «WhatsApp a <contacto>»
- «reproduce música»
- «qué hora es» / «qué día es hoy»
- «activa / desactiva la linterna»
- «abre la cámara»
- «dónde estoy» / «consulta mi ubicación»
- «busca en Internet <tema>»
- «nueva conversación», «deja de hablar»

Todo lo demás se envía al modelo de IA configurado, que responde en español y mantiene el contexto.

---

## 8. Estructura

```
app/src/main/java/com/dcm/jarvis/
├── MainActivity.kt / JarvisApplication.kt
├── core/AppContainer.kt                 inyección manual, una instancia por proceso
├── data/
│   ├── db/                              Room: entidades, DAO, base de datos
│   ├── prefs/SettingsRepository.kt      DataStore
│   ├── security/SecureKeyStore.kt       AES-GCM + AndroidKeyStore
│   └── conversation/                    persistencia de mensajes
├── domain/
│   ├── ai/                              proveedores OpenAI-compatible y Gemini
│   ├── command/                         intérprete y ejecutor de comandos
│   └── assistant/                       máquina de estados del asistente
├── system/
│   ├── speech/                          SpeechRecognizer y TextToSpeech
│   ├── device/                          linterna, apps, contactos, ubicación, medios
│   └── service/                         servicio en primer plano + notificación
└── ui/                                  Compose: tema, componentes, pantallas, navegación
```

Arquitectura MVVM con `StateFlow`: `JarvisViewModel` expone el estado y `AssistantEngine`
coordina voz, comandos y IA. La app no depende de servicios de Google Play para funcionar
(la ubicación usa Play Services si está disponible y el proveedor del sistema como respaldo).

---

## 9. Límites conocidos

- El reconocimiento de voz depende del motor del teléfono; sin Google/Speech Services no funciona.
- Las voces TTS disponibles dependen de las instaladas en el sistema.
- El servicio «Siempre activo» abre el micrófono brevemente por turnos; Android no permite
  escucha continua sin mostrar el aviso de micrófono.
- La reproducción de música delega en la app de música del sistema.
- No hay modelo local incluido; la arquitectura (`AiRepository` + `AiProviderId`) permite añadir
  uno implementando el mismo contrato.
- El APK de depuración usa el sufijo `.debug` y no sustituye a la versión release firmada.

---

© DCM SOFTWARE — DCM JARVIS
