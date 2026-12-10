# PetCare: registro de implementación

Fecha de esta versión: 2026-11-24.

## Fase A: descubrimiento y diseño

### Base técnica
- **Backend:** Spring Boot 4.1.1 · Java 21 · MySQL 8.4 · Flyway. Es el mismo stack que la referencia `../pmng` y que los otros dos proyectos. Las clases de infraestructura (`ApiResponse`, manejo global de errores, paginación, JWT + refresh en cookie, limitador) se copiaron de forma deliberada con paquete propio. No hay código compartido entre proyectos.
- **Frontend:** PWA en **HTML, CSS y JavaScript sin framework + Bootstrap 5**, por decisión del usuario. Usa módulos ES nativos, un enrutador por hash y un script de build propio (`client/scripts/build.mjs`) que copia los archivos a `dist/` y genera la lista de precarga del Service Worker. No hay bundler.

### Decisiones aprobadas por el usuario
- Frontend vanilla + Bootstrap, sin React.
- **MySQL en contenedor** con volumen Docker, no RDS (costo).
- **Rol de administrador de plataforma**: da de alta clínicas y valida la cédula de los veterinarios.
- Despliegue en EC2 sin comprar dominio (hoy: DuckDNS gratuito + proxy HTTPS común).

### HTTPS (actualizado 2026-12-10)
El esquema original (Caddy + sslip.io, decidido el 2026-11-24) se **reemplazó** por el proxy común `../Proxy/` (nginx + certbot + DuckDNS), porque la rúbrica pide una sola configuración HTTPS para todas las apps. Ver la sección *Despliegue: proxy único y entornos test/prod*. Sin HTTPS la PWA no se instala ni tiene offline o push fuera de `localhost`. La IP de la EC2 debe ser elástica, para que DuckDNS y los QR impresos sigan funcionando.

### Supuestos documentados
- **Primer administrador de plataforma**: se crea al arrancar con `ENV_ADMIN_EMAIL`/`ENV_ADMIN_PASSWORD`, solo si no existe ninguno. No hay credenciales en el código ni en las migraciones.
- **Veterinario**: cualquier cuenta puede registrar su cédula en *Perfil*. Solo actúa como veterinario si el administrador de plataforma la marca como VERIFIED **y** es miembro activo con rol VET de una clínica.
- **Carnet**: el propietario puede reportar vacunas y desparasitaciones. Quedan como "reportadas por el propietario" (`confirmed=false`), distintas de las registradas por un veterinario. La interfaz no presenta el carnet como documento oficial.
- **Recordatorios**: se generan y actualizan al registrar vacunas, desparasitaciones, tratamientos con seguimiento y citas (`ReminderSync`). Son informativos.

### Roles y permisos (validados en backend, `PetAccessService`)
| Acción | Propietario | Veterinario con permiso vigente | Admin. de clínica | Admin. de plataforma |
|---|---|---|---|---|
| Registrar y editar sus mascotas | ✔ | ✘ | ✘ | ✘ |
| Ver ficha, carnet, consultas, tratamientos y documentos | ✔ (propias) | solo secciones compartidas | ✘ | ✘ |
| Reportar vacuna o desparasitación | ✔ (no confirmada) | ✔ (confirmada) si el permiso incluye registro | ✘ | ✘ |
| Registrar consulta o tratamiento | ✘ | ✔ si el permiso incluye registro | ✘ | ✘ |
| Corregir un registro clínico | ✘ | solo el autor, con motivo | ✘ | ✘ |
| Compartir, revocar permisos y administrar QR | ✔ | ✘ | ✘ | ✘ |
| Ver bitácora de su mascota | ✔ | ✘ | ✘ | ✘ |
| Datos de la clínica, integrantes y estadísticas | ✘ | ✘ | ✔ (su clínica) | ✘ |
| Alta de clínicas y validación de cédulas | ✘ | ✘ | ✘ | ✔ |

- **Permisos por sección:** el propietario comparte con una **clínica** (no con una persona) las secciones `VACCINES`, `CONSULTATIONS`, `TREATMENTS` y `DOCUMENTS`, en modo solo lectura o con registro, por 1 a 365 días. Puede revocar en cualquier momento. Un permiso vencido o revocado corta el acceso de inmediato.
- Quien no tiene acceso recibe **404**, para no revelar que la mascota existe. Si el veterinario tiene permiso, pero no para esa sección, recibe 403 con un mensaje claro.
- Cada lectura de un expediente por un profesional queda en la bitácora (`RECORD_VIEWED`).
- Los administradores no tienen acceso a expedientes por su rol.

### Trazabilidad y correcciones
- Cada registro clínico guarda el veterinario y la clínica que lo crearon.
- El propietario no puede editar registros creados por veterinarios.
- Solo el **autor** puede corregir su registro, y debe indicar un motivo. La bitácora (`audit_log`) guarda el antes y el después. No hay borrado físico de registros clínicos.
- La ficha de la mascota y las citas usan **bloqueo optimista** (`@Version`): si otro dispositivo la modificó, el servidor responde **409** en lugar de sobrescribir.

### Arquitectura PWA
- **Manifest** (`manifest.webmanifest`): nombre, nombre corto, `display: standalone`, colores, íconos 192/512 y `maskable`.
- **Service Worker** (`sw.js`):
  - Precarga el *app shell* (HTML, CSS, JS, íconos y Bootstrap) con una versión generada en cada build. La app abre sin conexión.
  - `/api/**` **nunca** pasa por Cache Storage: los expedientes no quedan en una caché accesible por URL.
  - Navegaciones con estrategia *network-first*: si no hay red, se sirve el shell desde caché.
  - Actualización controlada: la nueva versión espera hasta que la persona pulsa **"Actualizar"** (`SKIP_WAITING`). La primera instalación no recarga la página.
- **Pantalla de carga** (splash) mientras se recupera la sesión, y un indicador permanente de conexión en la barra superior.
- **Instalación**: botón "Instalar app" cuando el navegador emite `beforeinstallprompt`.
- **Notificaciones push** (VAPID, implementación propia sin librerías externas):
  - Solo se activan con consentimiento explícito en *Perfil*.
  - El mensaje es **genérico y sin contenido** ("Tienes recordatorios próximos…"), para no enviar datos médicos a los servicios push de terceros.
  - Un proceso diario a las 9:00 (zona `ENV_APP_TIMEZONE`) avisa de los recordatorios de los próximos `ENV_REMINDER_DAYS_AHEAD` días (3 por defecto).
  - Las suscripciones caducadas (404/410) se eliminan.

### Política offline
- **Solo con consentimiento** del propietario, que lo activa en *Perfil → Consulta sin conexión en este dispositivo*. Está pensado para dispositivos personales.
- Se guarda en **IndexedDB** únicamente la ficha básica de sus mascotas (hasta 30), el carnet (vacunas y desparasitaciones, sin notas libres) y los recordatorios pendientes de 60 días.
- **No se guardan** consultas, diagnósticos, tratamientos, documentos ni tokens.
- Sin conexión, la app entra en **modo solo lectura** con un aviso visible. Las secciones que requieren red muestran un mensaje, y no se ofrecen formularios ni el botón "Salir".
- **Al reconectar**: se renueva la sesión y los datos se vuelven a pedir al servidor. Como la copia offline es de solo lectura, no hay escrituras pendientes ni conflictos que resolver. Los conflictos entre dispositivos en línea se resuelven con el 409 del bloqueo optimista.
- **Al cerrar sesión** se borran IndexedDB y la preferencia de `localStorage`.
- **Borradores offline:** no se implementaron. El documento los permite como opción ("si se permite"), y dejarlos fuera evita registros clínicos sin validar.

### Sesión
- El token de acceso vive **solo en memoria**. El refresh token va en una cookie `HttpOnly`, `SameSite=Strict`, y la base de datos solo guarda su hash SHA-256.
- El refresh token **rota** en cada renovación. Hay un **margen de reutilización de 20 s**: si una renovación se cancela (recarga o cambio de red) y el navegador reenvía el token recién rotado, se emite una sesión nueva. Fuera de ese margen, reutilizar un token rotado se trata como robo y se cierran todas las sesiones del usuario.
- El margen **solo aplica a tokens rotados**. Al cerrar sesión, al cerrar todas las sesiones o al detectar un robo, los tokens se **borran** en lugar de marcarse como revocados, así que no se pueden renovar ni dentro de los 20 s. Antes no era así: el cierre por robo se podía saltar durante 20 s. Se corrigió el 2026-11-24 en los tres proyectos.

### QR de identificación
- El token es **aleatorio de 128 bits** (22 caracteres base64url), se puede regenerar y revocar, y su vencimiento es opcional (1 a 3650 días).
- Se guarda **en claro** a propósito. Es un identificador público impreso en el collar, no una credencial: quien escanea el QR ya lo conoce. Guardarlo con hash no protegería nada y obligaría a generar una imagen nueva cada vez que el propietario quisiera volver a imprimirlo. La protección viene de su entropía, de que se puede revocar y de los datos mínimos que expone.
- La página pública (`/#/p/{token}`) muestra **solo** el nombre y lo que el propietario eligió: especie, foto, mensaje de emergencia y teléfono de contacto. **Sin datos médicos.** Responde con `Cache-Control: no-store`.

### Documentos
- Formatos PDF, JPG y PNG, hasta 10 MB. Se validan por **firma binaria**, no por extensión ni por el `Content-Type` del navegador.
- Se rechazan los PDF con contenido activo (`/JavaScript`, `/JS`, `/Launch`).
- La descarga pasa siempre por la API, con permiso de la sección `DOCUMENTS`, `Content-Disposition: attachment`, `Cache-Control: no-store`, `X-Content-Type-Options: nosniff` y `Content-Security-Policy: sandbox`.
- Almacenamiento:
  - **S3 privado** en producción, con cifrado SSE-S3 (AES-256) y credenciales del rol IAM de la instancia.
  - Volumen Docker (`ENV_STORAGE=local`) solo para pruebas.

### Modelo de datos (`V1__esquema_inicial.sql`)
| Tabla | Contenido |
|---|---|
| `users`, `refresh_tokens` | cuentas (rol global OWNER/PLATFORM_ADMIN) y sesiones |
| `vet_profiles` | cédula y estado de verificación |
| `clinics`, `clinic_memberships` | clínicas e integrantes (CLINIC_ADMIN / VET, activo o no) |
| `pets`, `weight_records` | ficha de la mascota (`version`) e historial de peso |
| `consultations`, `vaccinations`, `dewormings`, `treatments` | registros clínicos con autor, clínica y marca de confirmación |
| `appointments`, `reminders` | citas (`version`) y recordatorios |
| `documents` | metadatos; el contenido vive en S3 o en el volumen |
| `access_grants` | permisos por clínica, secciones, registro, vencimiento y revocación |
| `pet_tags` | QR públicos |
| `push_subscriptions` | suscripciones push |
| `audit_log` | bitácora inmutable con el antes y el después de las correcciones |

## Fase B: base ✔
- Proyecto independiente con `service/` (API) y `client/` (PWA servida por nginx).
- Flyway y ESLint.
- Dockerfiles multi-etapa. La API corre como usuario sin privilegios.
- `docker-compose.yml` con volúmenes para la BD y los archivos (HTTPS desde 2026-12-10: proxy común `../Proxy/`).
- `.env.example`, `Jenkinsfile` y `deploy/iam-policy-s3.json`.
- nginx con cabeceras de seguridad en `client/security-headers.conf`, incluidas en **cada** `location`. Con `add_header` dentro de un `location`, nginx descarta las cabeceras heredadas, por eso no basta con declararlas una vez.
- `sw.js` y el manifest se sirven con `no-cache`, y `/api` con `no-store`.

## Fase C: funcionalidades ✔
- **Cuentas:** registro, sesión y perfil de propietario.
- **Veterinarios y clínicas:** perfil profesional con validación de cédula, clínicas e integrantes.
- **Mascotas:** varias por propietario, con foto, edad aproximada e historial de peso.
- **Carnet:** vacunas y desparasitaciones, confirmadas o reportadas.
- **Historial médico:** consultas y tratamientos, con correcciones auditadas.
- **Documentos y citas.**
- **Recordatorios** dentro de la app y por push.
- **Compartir:** permisos por sección y vigencia, y QR público mínimo.
- **Dashboard:** del propietario (mascotas activas, recordatorios vencidos y próximos, próximas citas), actividad reciente por mascota (bitácora) y estadísticas de la clínica por periodo.
- **PWA:** instalación, modo offline de solo lectura y actualización controlada.

## Fase D: verificación (2026-11-24)
| Prueba | Resultado |
|---|---|
| `./mvnw test`: 14 pruebas de integración contra MySQL 8.4 | ✔ 14/14 (2026-12-04) |
| `npm test` (9 pruebas: manifest, precarga, SW sin `/api` en caché, fallback offline, push genérico y utilidades de fecha) | ✔ 9/9 |
| `npm run lint` / `npm run build` | ✔ |
| E2E en Chrome headless (playwright-core) contra el jar y la PWA compilada | ✔ 15/15, ejecutado dos veces |
| `nginx.conf` con nginx 1.28 local: sintaxis, y que `X-Forwarded-For` falsificado se ignore en acceso directo y se respete desde el proxy de confianza | ✔ |

Las pruebas del backend cubren:
- varias mascotas por propietario, invisibles para otros usuarios y para el admin de plataforma (404);
- el propietario reporta vacunas no confirmadas, pero no puede registrar consultas;
- el veterinario solo accede con permiso y dentro de las secciones compartidas;
- un permiso revocado o vencido corta el acceso;
- un veterinario desactivado o sin cédula verificada no accede;
- correcciones solo por el autor, con motivo y auditadas;
- edición concurrente → 409;
- documentos solo para autorizados y con validación de contenido;
- subidas incompletas (sin archivo, sin tipo o con título vacío) → 400 con mensaje claro, no 500;
- el QR muestra datos mínimos y se puede revocar;
- firma VAPID válida;
- suscripción push rechazada sin claves configuradas;
- rotación del refresh token con su margen;
- un token cerrado con logout no se puede renovar.

El E2E recorrió estos pasos:
1. Registro desde la UI.
2. Service Worker activo y controlando la página.
3. Recarga que conserva la sesión, con una cookie de refresh `HttpOnly` que JavaScript no puede leer.
4. Alta de una mascota.
5. Sin consentimiento no hay copia offline.
6. Activación de la copia en *Perfil*.
7. La copia en IndexedDB no contiene consultas ni tokens.
8. Sin conexión + recarga: modo solo lectura con los datos guardados.
9. Las secciones que requieren red muestran el aviso, y no aparece "Salir".
10. Al volver en línea, la sesión se recupera sin recargar.
11. Desconectar, reconectar y recargar de inmediato: la sesión sigue activa.
12. Tres recargas seguidas.
13. Cerrar sesión borra IndexedDB y `localStorage`.
14. Después de salir no se recupera la sesión ni hay datos offline.

**Corrección 2026-12-04:** una prueba manual contra el backend en ejecución mostró que subir un documento sin archivo, sin tipo o con título vacío (y la foto de la mascota sin archivo) respondía 500. `GlobalExceptionHandler` ahora responde 400 ante parámetros o partes faltantes (`ServletRequestBindingException`, `MissingServletRequestPartException`) y validaciones de parámetros sueltos (`HandlerMethodValidationException`). El título del documento usa un mensaje en español.

**Pendiente de verificar** (requiere Docker, EC2 o un dispositivo real):
- `docker compose` y la persistencia tras `down`/`up`;
- el pipeline de Jenkins;
- S3 real con el rol IAM;
- el HTTPS a través del proxy común (emisión real del certificado con DuckDNS y su renovación);
- la instalación de la PWA y el push en un móvil real (requieren HTTPS);
- la actualización del Service Worker en un dispositivo real.

## Despliegue: proxy único y entornos test/prod (2026-12-10)
Cambio pedido por el usuario para cumplir la rúbrica (cláusulas [4] y [5], pipelines de test y prod). Se basa en la configuración de la práctica con el profesor (`environmenet.zip`): nginx + certbot con `proxy_pass` a `host.docker.internal`.
- **Proxy común** en `../Proxy/`: es el único que abre 80/443. Hay un dominio DuckDNS, y cada app y entorno es un subdominio: `petcare.<DOMINIO>` (prod) y `petcare-test.<DOMINIO>` (test). Se eligieron subdominios en lugar de rutas (`/petcare/`) para no cambiar la base de la SPA, el alcance del Service Worker ni la ruta de la cookie.
- **Puertos en el host desde 8050** (pedido del usuario): PetCare prod **8054**, test **8055**. No se abren en el Security Group.
- `docker-compose.yml`: se quitaron `container_name` e `image` fijos, para que test y prod convivan como proyectos de Compose distintos (`-p petcare-test` / `-p petcare-prod`) con contenedores, volúmenes y red propios.
- `Jenkinsfile`: uno solo para los dos jobs. Deduce el entorno de la rama (`test`/`prod`; las demás ramas fallan con un mensaje claro) y usa la credencial `petcare-env-<entorno>`. Fija `WEB_PORT`. En test corre las pruebas del backend y del frontend; en los dos entornos verifica `/api/health` al final. Las pruebas trabajan sobre una copia del código para no dejar archivos de root en el workspace.
- `client/nginx.conf`: confía en `X-Forwarded-For` y `X-Forwarded-Proto` solo cuando la petición viene de una red de Docker (172.16.0.0/12, 192.168.0.0/16), que es por donde llega el proxy. El puerto está cerrado hacia internet, así que nadie de fuera puede falsificar esas cabeceras, y el límite de intentos de login sigue siendo por IP real.
- `.env.example`: `ENV_COOKIE_SECURE=true` por defecto (todo va por HTTPS). `ENV_PUBLIC_URL` apunta al subdominio (es la URL de los QR). Se eliminaron Caddy, el perfil `https`, la subred fija y `deploy/Caddyfile`.
- **Verificado en local** con nginx 1.28 (sin Docker): sintaxis de `client/nginx.conf` y del proxy, enrutamiento de los seis subdominios, sustitución de `X-Forwarded-For`, redirección a HTTPS, reto ACME y HSTS sin duplicar. También se hizo una prueba de punta a punta con StockFácil real a través del proxy: registro, cookie `Secure`, login y refresh. **Pendiente en EC2:** Docker, Jenkins, certificado real y webhooks.

## Fase E: entrega
Ver `README.md`.

### Limitaciones
- El dominio depende de DuckDNS, un servicio gratuito de terceros. Si dejara de funcionar, habría que pasar a un dominio propio (cambia `DOMINIO` en el proxy y `ENV_PUBLIC_URL`; los QR impresos tendrían que reimprimirse).
- No hay borradores offline: sin conexión todo es de solo lectura.
- La notificación push es genérica a propósito; el detalle se ve en la app.
- El limitador de login está en memoria (se reinicia con la API y no se comparte entre instancias).
- La validación de PDF busca marcadores de contenido activo. No es un antivirus.
- MySQL en contenedor en una sola instancia: no hay alta disponibilidad. Los respaldos dependen de `mysqldump` programado por el operador.

### Siguientes pasos
- Programar respaldos automáticos (cron + `mysqldump` hacia S3).
- Borradores offline de citas, si se necesitan.
- Exportar el expediente a PDF para el propietario.
- Política de retención documentada para mascotas dadas de baja.
