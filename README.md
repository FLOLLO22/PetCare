# PetCare

PWA para el carnet digital y el expediente de salud de mascotas. Incluye:
- mascotas, vacunas, desparasitaciones, consultas, tratamientos, documentos, citas y recordatorios;
- permisos por sección que el propietario otorga a una clínica, con vigencia y opción de revocarlos;
- QR público con datos mínimos;
- notificaciones push con consentimiento;
- consulta offline de solo lectura, autorizada por el propietario.

- **Backend:** Spring Boot 4.1.1 · Java 21 · Spring Security (JWT + refresh HttpOnly) · JPA · Flyway · MySQL 8.4 · AWS SDK (S3)
- **Frontend:** HTML, CSS y JavaScript sin framework (módulos ES) · Bootstrap 5 · Service Worker + IndexedDB
- **Despliegue:** Docker Compose en EC2 + Jenkins (pipelines de test y prod), detrás del proxy HTTPS común (`../Proxy/`: nginx + certbot + DuckDNS).

Diseño, permisos, política offline, seguridad y verificación: [`IMPLEMENTACION.md`](IMPLEMENTACION.md).

> **En la EC2 todo va por HTTPS** a través del proxy común: `https://petcare.<DOMINIO>` (prod) y `https://petcare-test.<DOMINIO>` (test). La PWA solo se instala y solo funciona offline o con push en HTTPS (o en `localhost`).

## Variables de entorno
| Variable | Descripción |
|---|---|
| `WEB_PORT` | Puerto de la PWA **en el host** (prod 8054, test 8055; en Jenkins lo fija el `Jenkinsfile`). No se abre en el Security Group |
| `ENV_DB_NAME`, `ENV_DB_USER`, `ENV_DB_PASS`, `ENV_DB_ROOT_PASS` | MySQL |
| `ENV_JWT_SECRET` | Mínimo 32 caracteres (`openssl rand -base64 48`) |
| `ENV_COOKIE_SECURE` | `true` en la EC2 (HTTPS por el proxy); `false` solo en local por `http://localhost` |
| `ENV_PUBLIC_URL` | URL pública que se codifica en los QR: `https://petcare.<DOMINIO>` (prod) o `https://petcare-test.<DOMINIO>` (test) |
| `ENV_APP_TIMEZONE` | Zona para fechas y para el aviso diario de las 9:00 (por defecto `America/Mexico_City`) |
| `ENV_STORAGE` | `s3` (prod) o `local` (volumen Docker; suficiente para test) |
| `ENV_S3_BUCKET`, `ENV_AWS_REGION` | Bucket privado y región |
| `ENV_VAPID_PUBLIC_KEY`, `ENV_VAPID_PRIVATE_KEY`, `ENV_VAPID_SUBJECT` | Push (opcional; vacías = push deshabilitado) |
| `ENV_ADMIN_EMAIL`, `ENV_ADMIN_PASSWORD`, `ENV_ADMIN_NAME` | Primer administrador de plataforma (se crea solo si no hay ninguno) |
| `ENV_REMINDER_DAYS_AHEAD`, `ENV_LOGIN_LIMIT`, `ENV_REGISTER_LIMIT` | Opcionales: días de anticipación del push (3) y límites por IP |

Las credenciales de AWS **no** van en `.env`: la instancia usa un rol IAM.

### Claves VAPID (push)
```bash
docker compose build petcare-api && docker compose run --rm --no-deps petcare-api --generate-vapid-keys
# o, en local:  java -jar service/target/petcare-*.jar --generate-vapid-keys
```
Copia las dos claves al `.env`. Si cambias las claves, las suscripciones existentes dejan de funcionar.

## Ejecución con Docker
```bash
cp .env.example .env    # edita los valores (ENV_PUBLIC_URL, secretos…)
docker compose up -d --build
```
Para una prueba local sin HTTPS: `ENV_COOKIE_SECURE=false`, `ENV_PUBLIC_URL=http://localhost:8054` y abre `http://localhost:8054`. En la EC2 la app se publica por el proxy HTTPS (ver abajo).
1. Entra con `ENV_ADMIN_EMAIL` / `ENV_ADMIN_PASSWORD` y cambia la contraseña en **Perfil**.
2. En **Plataforma**, da de alta las clínicas.
3. Cada veterinario se registra y captura su cédula en **Perfil**. El administrador la valida en **Plataforma**.
4. El administrador de la clínica (o el de plataforma) agrega a los veterinarios como integrantes.
5. Los propietarios registran sus mascotas y comparten secciones con una clínica desde la ficha de la mascota.

Los datos persisten en el volumen `petcare-db-data`. Los archivos van a S3, o al volumen `petcare-files` con `ENV_STORAGE=local`. **No uses `docker compose down -v`**: borra los volúmenes.

## Despliegue en AWS (EC2)
1. **Bucket S3 privado** en la misma región:
   - con *Bloquear todo el acceso público* activado;
   - con cifrado predeterminado SSE-S3 (la API también lo pide en cada objeto).
2. **Rol IAM** para la instancia con la política `deploy/iam-policy-s3.json`. Cambia `NOMBRE-DEL-BUCKET`. Solo permite `PutObject`, `GetObject` y `DeleteObject` sobre ese bucket.
3. **EC2** con Docker y una **IP elástica** (si no, la IP cambia y los QR impresos dejan de funcionar). Asigna el rol IAM a la instancia.
   - Se recomiendan ≥ 2 GB de RAM para PetCare solo, o ≥ 4 GB si corren los tres proyectos en la misma instancia.
4. **Security Group y HTTPS:** solo 22 (tu IP), 80, 443, 8080 (Jenkins) y, si se necesita, un 3306. Los puertos 8054/8055 **no** se abren: el proxy común (`../Proxy/`) recibe el HTTPS y reenvía a la PWA. Guía completa en [`../DESPLIEGUE_EC2.md`](../DESPLIEGUE_EC2.md).
5. **Jenkins (test y prod):**

   | Entorno | Rama | Job | Credencial *Secret file* | Puerto en el host | URL pública |
   |---|---|---|---|---|---|
   | test | `test` | `petcare-test` | `petcare-env-test` | 8055 | `https://petcare-test.<DOMINIO>` |
   | prod | `prod` | `petcare-prod` | `petcare-env-prod` | 8054 | `https://petcare.<DOMINIO>` |

   El mismo `Jenkinsfile` sirve a los dos jobs y deduce el entorno de la rama. En test corre las pruebas del backend y de la PWA antes de desplegar. Los volúmenes nunca se borran. En test basta `ENV_STORAGE=local`; si usa S3, que sea otro bucket.
6. **Respaldos (prod):**
   ```bash
   docker exec petcare-prod-petcare-db-1 sh -c 'mysqldump -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' > respaldo-$(date +%F).sql
   ```
   Prográmalo con `cron` y copia el archivo fuera de la instancia (por ejemplo, `aws s3 cp` a otro bucket). Los documentos ya están en S3.

## Desarrollo local
```bash
# API (MySQL local; ENV_STORAGE=local guarda los archivos en ./data/uploads)
cd service
ENV_DB_HOST=127.0.0.1 ENV_DB_PORT=3306 ENV_DB_USER=... ENV_DB_PASS=... \
ENV_JWT_SECRET=secreto-de-desarrollo-de-mas-de-32-caracteres ENV_COOKIE_SECURE=false ENV_STORAGE=local \
ENV_ADMIN_EMAIL=admin@local.mx ENV_ADMIN_PASSWORD=Admin12345 ./mvnw spring-boot:run

# PWA: compila a dist/ y la sirve en http://localhost:5173 con /api redirigido a la API
cd client && npm install && npm run dev
# Otra API o puerto:  API_URL=http://localhost:8093 PORT=5183 npm run dev
```
`localhost` es un contexto seguro: el Service Worker, la instalación y el modo offline se pueden probar sin HTTPS. Cada `npm run build` genera una versión nueva del shell. La app mostrará **"Actualizar"** cuando detecte el cambio.

## Pruebas
```bash
# Backend: pruebas de integración contra MySQL real.
# Usa por defecto 127.0.0.1:3307, usuario dev/devpass y BD petcare_test (se limpia en cada ejecución).
cd service && ./mvnw test
# MySQL temporal con Docker:
#   docker run -d --rm -p 3307:3306 -e MYSQL_DATABASE=petcare_test -e MYSQL_USER=dev -e MYSQL_PASSWORD=devpass -e MYSQL_ROOT_PASSWORD=root mysql:8.4

# PWA
cd client && npm run lint && npm test && npm run build
```
Resultados de la última ejecución en `IMPLEMENTACION.md` (Fase D).

No hay datos ni credenciales de demostración precargados: todo se crea desde la aplicación.
