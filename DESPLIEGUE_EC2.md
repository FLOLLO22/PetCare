# Despliegue de StockFácil, EncuentraMe y PetCare en una EC2

Guía para montar las tres apps en **una sola EC2**. Cada app tiene dos entornos, **test** y **prod**, desplegados con Docker y Jenkins. Todo se publica por **HTTPS** con un proxy inverso único (nginx + certbot) y un dominio de **DuckDNS**. El esquema sigue la práctica del profesor (`environmenet.zip`) y la rúbrica del Proyecto Integrador.

> **Estado:** la configuración se validó en local el 2026-12-10 (ver `Proxy/README.md`), pero esta guía todavía no se ha ejecutado en una EC2 real. Si un paso falla, revisa [Si algo falla](#si-algo-falla).

## Esquema

```
GitHub (push / PR a test o prod) ──webhook──▶ Jenkins :8080 ──▶ docker compose -p <app>-<entorno> up -d
Internet ──443/80──▶ Proxy/ (nginx + certbot) ──▶ host.docker.internal:<puerto> ──▶ frontend ──/api──▶ API ──▶ MySQL
```

| App | Entorno | Rama | Job de Jenkins | Credencial *Secret file* | Puerto en el host | URL |
|---|---|---|---|---|---|---|
| StockFácil | prod | `prod` | `stockfacil-prod` | `stockfacil-env-prod` | 8050 | `https://stockfacil.<DOMINIO>` |
| StockFácil | test | `test` | `stockfacil-test` | `stockfacil-env-test` | 8051 | `https://stockfacil-test.<DOMINIO>` |
| EncuentraMe | prod | `prod` | `encuentrame-prod` | `encuentrame-env-prod` | 8052 | `https://encuentrame.<DOMINIO>` |
| EncuentraMe | test | `test` | `encuentrame-test` | `encuentrame-env-test` | 8053 | `https://encuentrame-test.<DOMINIO>` |
| PetCare | prod | `prod` | `petcare-prod` | `petcare-env-prod` | 8054 | `https://petcare.<DOMINIO>` |
| PetCare | test | `test` | `petcare-test` | `petcare-env-test` | 8055 | `https://petcare-test.<DOMINIO>` |

Los puertos 8050-8055 solo se publican **en el host**. El Security Group no los abre, y desde fuera solo se entra por el proxy. Las bases de datos no publican ningún puerto.

## 1. Security Group (reglas de entrada)

| Puerto | Origen | Para qué |
|---|---|---|
| 22 (SSH) | **Solo tu IP** | Administrar la instancia |
| 80 | `0.0.0.0/0` | Redirección a HTTPS y retos de Let's Encrypt |
| 443 | `0.0.0.0/0` | Las tres apps por HTTPS |
| 8080 | `0.0.0.0/0` (GitHub debe alcanzar el webhook) | Jenkins |
| 3306 | Solo tu IP, **si lo necesitas** | La rúbrica permite un único 3306; hoy ningún MySQL lo publica |

**No abras** 8050-8055. La salida (outbound) déjala abierta: EncuentraMe usa el 587 para Gmail.

## 2. Crear la instancia

1. **EC2 → Launch instance:** Ubuntu Server 24.04 LTS, **t3.large (8 GB)**, disco de 30 GB gp3, con tu key pair y el Security Group anterior.
   - Memoria: son 6 entornos (API limitada a 768 MB + MySQL) más Jenkins. Con 8 GB y el swap del paso 4 alcanza. Si necesitas memoria, detén un entorno de test cuando no lo uses: `docker compose -p stockfacil-test stop`.
2. **Elastic IP:** *Allocate → Associate* con la instancia. Así la IP no cambia, y DuckDNS y los QR de PetCare siguen funcionando.

## 3. S3 y rol IAM (solo PetCare prod)

1. **S3 → Create bucket** en la misma región, con *Block all public access* activado y cifrado SSE-S3.
2. **IAM → Policies → Create:** pega `PetCare/deploy/iam-policy-s3.json` y cambia `NOMBRE-DEL-BUCKET`.
3. **IAM → Roles → Create** (*AWS service → EC2*) con esa política.
4. **EC2 → Actions → Security → Modify IAM role** y elige el rol.

PetCare test puede usar `ENV_STORAGE=local`. Si usa S3, que sea otro bucket.

## 4. Preparar la instancia (Docker, git y Jenkins)

```bash
ssh -i tu-llave.pem ubuntu@<IP-ELASTICA>

sudo apt update && sudo apt install -y docker.io docker-compose-v2 git curl
sudo usermod -aG docker ubuntu

# Swap de 2 GB para que la compilación (Maven/npm) no se quede sin memoria
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

**Jenkins:** instálalo con el repositorio oficial siguiendo <https://www.jenkins.io/doc/book/installing/linux/#debianubuntu>, que requiere Java 21 (`sudo apt install -y fontconfig openjdk-21-jre`). Después:

```bash
sudo usermod -aG docker jenkins && sudo systemctl restart jenkins
sudo cat /var/lib/jenkins/secrets/initialAdminPassword     # para el asistente en http://<IP>:8080
```

En el asistente instala los *plugins sugeridos*, que ya incluyen Git, GitHub, Pipeline y Credentials.

## 5. Dominio DuckDNS

1. En <https://www.duckdns.org> inicia sesión, crea un dominio (por ejemplo `utez-equipo`) y escribe en *current ip* la IP elástica.
2. Comprueba que resuelven el dominio y un subdominio:
   ```bash
   nslookup utez-equipo.duckdns.org
   nslookup stockfacil.utez-equipo.duckdns.org
   ```

Un solo dominio basta, porque DuckDNS resuelve cualquier subdominio a la misma IP. En esta guía `<DOMINIO>` significa `utez-equipo.duckdns.org`.

## 6. Proxy inverso y certificado

Copia la carpeta `Proxy/` a la instancia, ya sea con su propio repositorio o con `scp -r Proxy ubuntu@<IP>:~/proxy`, y sigue [`Proxy/README.md`](../Proxy/README.md):

```bash
cd ~/proxy
cp .env.example .env && nano .env      # DOMINIO=utez-equipo.duckdns.org  CERTBOT_EMAIL=tu-correo
./obtener-certificado.sh
```

Al terminar, `https://<DOMINIO>` muestra la página de inicio. Las apps darán `502` hasta que Jenkins las despliegue.

## 7. Repositorios y ramas

Hay un repositorio por app en GitHub. El flujo de la rúbrica es **main** (subida inicial, ya no se toca) → **develop** —PR→ **test** —PR→ **prod**. Protege `main`, `test` y `prod` (*Settings → Branches*) para que solo acepten cambios por PR. Antes del primer commit, revisa que `.gitignore` excluya `.env`, `node_modules/`, `target/` y `dist/`.

## 8. Jenkins: credenciales, jobs y webhooks

**Credenciales** (*Manage Jenkins → Credentials → System → Global*):

- **GitHub:** tipo *Username with password*, con tu usuario y un *Personal access token* (fine-grained, con permiso de lectura de *Contents* en los tres repositorios). Usa el id `github-token`.
- **Seis *Secret file*:** cada uno es un `.env` hecho a partir del `.env.example` de su app. Los ids son `stockfacil-env-test`, `stockfacil-env-prod`, `encuentrame-env-test`, `encuentrame-env-prod`, `petcare-env-test` y `petcare-env-prod`.

Valores clave de cada `.env`. Usa **secretos y contraseñas distintos** en cada uno, y genéralos con `openssl rand -base64 48`.

| App | test | prod |
|---|---|---|
| Todas | `ENV_COOKIE_SECURE=true` | `ENV_COOKIE_SECURE=true` |
| EncuentraMe | `ENV_PUBLIC_URL=https://encuentrame-test.<DOMINIO>`; `ENV_MAIL_MODE=log` si no quieres correos reales | `ENV_PUBLIC_URL=https://encuentrame.<DOMINIO>`, Gmail con contraseña de aplicación |
| PetCare | `ENV_PUBLIC_URL=https://petcare-test.<DOMINIO>`, `ENV_STORAGE=local` | `ENV_PUBLIC_URL=https://petcare.<DOMINIO>`, `ENV_STORAGE=s3`, bucket y región |

`WEB_PORT` no hace falta: lo fija el `Jenkinsfile` según el entorno.

**Jobs:** son seis, todos de tipo *Pipeline*:

1. *New Item →* `stockfacil-test` *→ Pipeline*.
2. *Triggers:* marca **GitHub hook trigger for GITScm polling**.
3. *Pipeline → Definition:* **Pipeline script from SCM**, *SCM:* Git, con la URL del repositorio, la credencial `github-token`, *Branch Specifier* `*/test` y *Script Path* `Jenkinsfile`.
4. Repite con `stockfacil-prod` (rama `*/prod`) y con las otras dos apps.

El `Jenkinsfile` deduce el entorno de la rama:

- **test:** pruebas del backend (con un MySQL temporal) y del frontend → construcción → despliegue → comprobación de `/api/health`.
- **prod:** construcción → despliegue → comprobación, sin repetir las pruebas.

Nunca usa `down -v`, así que los datos se conservan.

**Webhooks:** en cada repositorio, *Settings → Webhooks → Add webhook* con *Payload URL* `http://<IP-ELASTICA>:8080/github-webhook/`, *Content type* `application/json` y el evento *Just the push event*. Al aprobar un PR hacia `test` o `prod`, GitHub hace push a esa rama y Jenkins despliega el entorno correspondiente.

**Primer despliegue:** ejecuta cada job una vez con *Build Now*.

**Claves VAPID de PetCare** (push, opcional). Genéralas una vez en la instancia y cópialas a los `.env` de PetCare:
```bash
cd /var/lib/jenkins/workspace/petcare-prod
docker compose -p petcare-prod build petcare-api && docker compose -p petcare-prod run --rm --no-deps petcare-api --generate-vapid-keys
```

## 9. Verificar

- Abre las seis URLs con `https://`: el candado debe ser válido.
- `http://<IP>:8050` desde fuera **no** debe responder (puerto cerrado), y `http://<DOMINIO>` debe redirigir a HTTPS.
- **Primeros pasos:**
  - StockFácil: regístrate y quedas como administrador de tu negocio.
  - EncuentraMe y PetCare: entra con `ENV_ADMIN_EMAIL` / `ENV_ADMIN_PASSWORD` y cambia la contraseña.
- **Persistencia:** crea datos, vuelve a ejecutar el job y comprueba que los datos siguen.
- **Renovación del certificado:** `cd ~/proxy && docker compose run --rm --entrypoint certbot certbot renew --webroot -w /var/www/certbot --dry-run`.
- **PetCare:** sube un documento (S3), instala la PWA en un móvil y prueba el modo sin conexión.
- **EncuentraMe:** regístrate con un correo real y recibe la verificación.

## 10. Respaldos

Los contenedores se llaman `<proyecto>-<servicio>-1`. Por ejemplo, para prod:

```bash
docker exec stockfacil-prod-stockfacil-db-1   sh -c 'mysqldump -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' > stockfacil-$(date +%F).sql
docker exec encuentrame-prod-encuentrame-db-1 sh -c 'mysqldump -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' > encuentrame-$(date +%F).sql
docker exec petcare-prod-petcare-db-1         sh -c 'mysqldump -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' > petcare-$(date +%F).sql
```

Prográmalo con `crontab -e` y guarda una copia fuera de la instancia. Las fotos de EncuentraMe están en el volumen `encuentrame-prod_encuentrame-uploads` (ver su README).

## Si algo falla

- **El job dice "La rama '…' no se despliega":** el *Branch Specifier* del job no es `*/test` ni `*/prod`.
- **`Could not find credentials entry with ID …`:** falta el *Secret file* con ese id exacto.
- **`permission denied … docker.sock`:** falta `sudo usermod -aG docker jenkins` y reiniciar Jenkins.
- **La etapa *Verificar* falla:** revisa `docker logs <app>-<entorno>-<app>-api-1`. Suele ser un `.env` incompleto o un `ENV_JWT_SECRET` de menos de 32 caracteres.
- **`502 Bad Gateway`:** ese entorno no está arriba (`docker ps`).
- **El certificado no se emite:** el puerto 80 está cerrado o DuckDNS no apunta a la IP elástica.
- **No entra la sesión (vuelve al login):** `ENV_COOKIE_SECURE=true` requiere entrar por `https://`. No pruebes por `http://IP:puerto`.
- **Falta memoria al compilar:** revisa el swap (`free -h`) o detén los entornos de test.
- **EncuentraMe no envía correos:** revisa la contraseña de aplicación de Gmail y los logs de la API.
- **PetCare no sube documentos:** revisa el rol IAM, `ENV_S3_BUCKET` y `ENV_AWS_REGION`.
