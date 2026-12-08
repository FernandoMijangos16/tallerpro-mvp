# TallerPro · MVP Unidad 4

App Android (Kotlin + Jetpack Compose) con API REST propia (Node.js + Express + PostgreSQL) para controlar
**herramientas y material de un taller de carpintería**.

- **Integrantes:** Fernando Manuel Mijangos Rodriguez (233373) · _[nombre de la pareja y matrícula]_
- **URL de la API:** `https://tallerpro-api.onrender.com` _(cámbiala por la tuya después de desplegar)_
- **Documentación de la API (Swagger):** `<URL de la API>/docs`
- **Documento de requerimientos:** ver el enlace en Claude Docs (procesos, 21 historias, MoSCoW, wireframes)

## Procesos de negocio del MVP

| # | Proceso | Roles | Hardware | Push |
|---|---|---|---|---|
| 1 | Préstamo y devolución de herramientas | Trabajador → Dueño | Cámara (QR + foto), GPS | Préstamo nuevo, préstamo vencido |
| 2 | Movimientos de material por obra | Trabajador, Dueño | Micrófono (voz a texto) | Stock bajo |
| 3 | Solicitudes de compra | Trabajador → Dueño → Trabajador | — | Solicitud nueva, solicitud resuelta |

## Estructura

```
api/        API REST (Express 5, pg, JWT, zod, Firebase Admin, Swagger)
android/    App Android (Compose, MVVM, Clean Architecture, Hilt, Retrofit 3, Room, FCM)
```

App Android, por capas:

```
com.tallerpro.app
├── domain/        Kotlin puro: model/, repository/ (interfaces), usecase/
├── data/          remote/ (Retrofit, DTOs, interceptores), local/ (Room, DataStore),
│                  mapper/, repository/ (implementaciones), hardware/ (CameraX, GPS, voz), push/ (FCM)
├── presentation/  pantallas Compose + ViewModels (StateFlow + UiState inmutable), navegación por rol
└── di/            módulos de Hilt (@Provides / @Binds)
```

## 1. Correr la API en local

Requisitos: Node 20+ y PostgreSQL.

```bash
cd api
cp .env.example .env          # edita DATABASE_URL y JWT_SECRET
npm install
npm run seed                  # crea tablas, la cuenta del dueño y datos de ejemplo
npm run dev                   # http://localhost:3000  ·  docs en http://localhost:3000/docs
```

Cuenta del dueño de ejemplo: `dueno@tallerpro.mx` / `Cambiar123`. Los trabajadores se registran desde la app.

Pruebas de la API (necesitan una base de datos vacía de prueba):

```bash
createdb tallerpro_test
TEST_DATABASE_URL=postgres://USUARIO:CLAVE@localhost:5432/tallerpro_test npm test
```

## 2. Desplegar la API con HTTPS (Render)

1. Sube el repositorio a GitHub.
2. En Render: **New + → Blueprint** y elige el repositorio (usa `api/render.yaml`): crea la API y la base de datos PostgreSQL.
3. En el panel captura `OWNER_PASSWORD` y `FIREBASE_SERVICE_ACCOUNT` (ver paso 3).
4. Copia la URL `https://...onrender.com` en este README y en `android/app/build.gradle.kts` (`API_URL` de release, o también en debug para probar en un celular).

## 3. Firebase (notificaciones push)

1. Crea un proyecto en la consola de Firebase y agrega una app Android con el paquete `com.tallerpro.app`.
2. Descarga **`google-services.json`** y ponlo en `android/app/` (sin él la app no compila).
3. En *Configuración del proyecto → Cuentas de servicio* genera una **clave privada** (JSON). Ese archivo **no va en la app ni en GitHub**: conviértelo a una sola línea y pégalo en la variable `FIREBASE_SERVICE_ACCOUNT` del servidor.

Sin `FIREBASE_SERVICE_ACCOUNT`, la API funciona igual y solo escribe los avisos en el log.

## 4. Correr la app

1. Abre la carpeta `android/` en Android Studio (Ladybug o más nuevo) y espera la sincronización de Gradle.
2. Con la API en local y el **emulador**, la app usa `http://10.0.2.2:3000/`. En un **celular físico** usa la URL HTTPS desplegada.
3. Ejecuta `app`. Inicia sesión como dueño o registra un trabajador.

Pruebas unitarias (casos de uso y `LoginViewModel` con fakes):

```bash
cd android
./gradlew testDebugUnitTest
```

> Si falta `gradlew`, ejecútalo una vez desde Android Studio o con `gradle wrapper`.

## Trabajo en pareja (sugerencia)

Ambos deben tener commits frecuentes y saber explicar cualquier endpoint. Una forma de repartirlo:

| Integrante A | Integrante B |
|---|---|
| API: auth, users, devices, contact, notificaciones | API: tools, loans, materials, movements, requests |
| App: auth, sesión, navegación por rol, FCM | App: préstamos con cámara/GPS, material con voz, solicitudes |
| Pruebas de casos de uso | Pruebas de la API y del ViewModel |

Commits pequeños y descriptivos, por ejemplo: `feat(api): endpoint POST /loans con bloqueo FOR UPDATE`, `feat(app): escaneo de QR con CameraX`, `test: RejectRequestUseCase exige motivo`.
