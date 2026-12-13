# DCM JARVIS

Asistente personal para Android con interfaz holográfica, voz en español y automatización del
teléfono mediante Intents del sistema. Funciona en **modo local**: interpreta y ejecuta las
órdenes con reglas en el propio teléfono, sin proveedores de IA ni claves API.

Desarrollado por DCM · DCM SOFTWARE
Paquete: `com.dcm.jarvis` · Versión 1.0.0 · Android 8.0+ (minSdk 26, targetSdk 35)

---

## 1. Qué hace

| Función | Estado | Qué usa |
|---|---|---|
| Hablar (STT español) | Real | `SpeechRecognizer` del sistema; usa el reconocedor en el dispositivo si existe |
| Responder hablando (TTS) | Real | `TextToSpeech`, selector de voz, velocidad y tono |
| Modo local (sin IA) | Real, por defecto | `LocalCommandProcessor` (reglas) + `AndroidActionManager` |
| Wake word «Jarvis» | Real, local | Porcupine: audio procesado en el teléfono |
| Conversación con IA | Real, opcional | API OpenAI-compatible o Google Gemini (clave del usuario) |
| Memoria contextual | Real | Historial enviado al modelo (ventana configurable) |
| Historial local | Real | Room (borrable) |
| Ajustes persistentes | Real | DataStore |
| Claves API | Real, opcionales | AES-GCM + AndroidKeyStore (nunca en el APK ni en el repo) |
| Abrir apps, linterna, hora, fecha, cámara, ubicación, batería, conexión, música y volumen | Real | Intents, `CameraManager`, `FusedLocationProviderClient`, `BatteryManager`, `ConnectivityManager`, `AudioManager` |
| Llamar / WhatsApp / SMS | Real con confirmación | `ACTION_DIAL` (el usuario pulsa llamar), `wa.me`, `ACTION_SENDTO` |
| Visión (describir fotos) | Real | CameraX + proveedor con visión (base64) |
| Servicio en primer plano | Real, opcional | `startForeground` tipo `microphone`, notificación persistente |
| Arranque animado + núcleo reactivo | Real | Compose Canvas, animación ligada al estado del asistente |

**Modo local por defecto.** Las órdenes se interpretan con reglas en el teléfono y se ejecutan con
APIs nativas: no requieren clave, cuenta ni conexión. La IA es opcional y solo se usa para la
conversación libre cuando el usuario la activa y configura.

---

## 2. Requisitos

- Android Studio Ladybug o superior (o JDK 17 + Android SDK 35).
- Dispositivo u emulador con Android 8.0 (API 26) o superior.
- Ningún proveedor de IA para el modo local: los comandos del teléfono funcionan sin red.
- Conexión a Internet solo para la conversación con IA opcional, el análisis de imágenes y la búsqueda web.
- Clave API de OpenAI (o compatible) **o** de Google Gemini, solo si quieres activar la conversación con IA.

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

## 5. Configurar la IA (opcional)

La app funciona completa sin proveedor de IA. Si quieres conversación libre, abre
**Ajustes › Inteligencia artificial (opcional)** y desactiva antes «Solo comandos locales (sin IA)»:
las frases que no sean comandos del teléfono se enviarán al proveedor configurado.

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
- «llama a <contacto>» / «prepara una llamada a <contacto>» (abre el marcador con el número)
- «envía un mensaje a <contacto> diciendo <texto>» / «prepara un mensaje a <contacto>»
- «reproduce música» / «pausa la música» / «reanuda la música» / «dale play»
- «sube / baja el volumen»
- «qué hora es» / «qué día es hoy»
- «cuánta batería tengo»
- «¿tengo internet?» / «estado de la conexión»
- «activa / desactiva la linterna»
- «abre la cámara»
- «dónde estoy» / «consulta mi ubicación»
- «busca en Internet <tema>» (esta sí necesita red)
- «inicia / detén el modo escucha»
- «nueva conversación», «silencio»

Con el modo local activo, cualquier otra frase responde «No he entendido el comando» y explica qué
sí puede hacer, sin abrir conexiones a ningún proveedor. Si activas la IA opcional, esas frases
continúan hacia el modelo configurado, que responde en español y mantiene el contexto.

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
│   ├── ai/                              proveedores OpenAI-compatible y Gemini (opcional)
│   ├── local/                           LocalCommandProcessor, LocalCommand, VoiceResponseEngine
│   └── assistant/                       máquina de estados del asistente
├── system/
│   ├── speech/                          SpeechRecognitionEngine, SpeechRecognizer y TextToSpeech
│   ├── device/                          AndroidActionManager, SystemStatus, linterna, apps, contactos, ubicación, medios
│   ├── audio/                           AudioSessionManager (foco con atenuación)
│   ├── wake/                            WakeWordEngine + PorcupineWakeWordEngine
│   └── service/                         JarvisForegroundService (servicio del asistente) + notificación
└── ui/                                  Compose: tema, componentes, pantallas, navegación
```

Arquitectura MVVM con `StateFlow`: `JarvisViewModel` expone el estado y `AssistantEngine`
coordina voz, comandos y IA. La app no depende de servicios de Google Play para funcionar
(la ubicación usa Play Services si está disponible y el proveedor del sistema como respaldo).

---

## 9. Límites conocidos

- El reconocimiento de voz depende del motor del teléfono; sin Google/Speech Services no funciona.
- El reconocimiento sin conexión solo existe desde Android 12 y si el teléfono trae el modelo de
  español: la app lo detecta, lo usa cuando está disponible y lo indica en Ajustes › Modo local.
  Si no existe, el dictado puede usar la red del sistema; los comandos y respuestas locales siguen
  sin enviar audio ni texto a proveedores de IA.
- Las voces TTS disponibles dependen de las instaladas en el sistema.
- El servicio «Siempre activo» abre el micrófono brevemente por turnos; Android no permite
  escucha continua sin mostrar el aviso de micrófono.
- La reproducción de música delega en la app de música del sistema; «reanuda» envía la tecla
  multimedia y depende de que el reproductor la acepte.
- No hay modelo local incluido; la arquitectura (`AiRepository` + `AiProviderId`) permite añadir
  uno implementando el mismo contrato, y el modo local no lo necesita.
- El APK de depuración usa el sufijo `.debug` y no sustituye a la versión release firmada.

---

© DCM SOFTWARE — DCM JARVIS
