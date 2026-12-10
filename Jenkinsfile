// PetCare: pipeline de TEST y PROD (mismo Jenkinsfile, el entorno se deduce de la rama).
//
// En Jenkins se crean dos jobs "Pipeline script from SCM" sobre el repositorio, con este Jenkinsfile:
//   petcare-test  -> rama */test  -> credencial Secret file 'petcare-env-test'  -> puerto 8055 -> https://petcare-test.<DOMINIO>
//   petcare-prod  -> rama */prod  -> credencial Secret file 'petcare-env-prod'  -> puerto 8054 -> https://petcare.<DOMINIO>
// (También funciona como Multibranch Pipeline.) En ambos jobs se activa "GitHub hook trigger for GITScm polling"
// para que el webhook de GitHub los dispare. Las ramas main y develop no se despliegan.
//
// Flujo del repositorio: main -> develop --PR--> test --PR--> prod.
// Test ejecuta las pruebas del backend y del frontend antes de desplegar; prod despliega lo que ya pasó por test.
// Los puertos solo se publican en el host; el acceso público entra por el proxy inverso (proyecto Proxy/).

def APP = 'petcare'
def PUERTOS = [test: '8055', prod: '8054']

pipeline {
    agent any
    options {
        disableConcurrentBuilds()
        timeout(time: 40, unit: 'MINUTES')
    }
    stages {
        stage('Preparar entorno') {
            steps {
                script {
                    def rama = (env.BRANCH_NAME ?: env.GIT_BRANCH ?: '').replaceFirst(/^origin\//, '')
                    if (!PUERTOS.containsKey(rama)) {
                        error("La rama '${rama}' no se despliega. Este pipeline solo despliega las ramas test y prod.")
                    }
                    env.DEPLOY_ENV = rama
                    env.COMPOSE_PROJECT_NAME = "${APP}-${rama}"
                    env.ENV_CREDENTIAL = "${APP}-env-${rama}"
                    // Docker Compose da prioridad a esta variable sobre la del .env: el puerto no depende de la credencial.
                    env.WEB_PORT = PUERTOS[rama]
                    echo "Entorno: ${env.DEPLOY_ENV} | proyecto: ${env.COMPOSE_PROJECT_NAME} | puerto en el host: ${env.WEB_PORT}"
                }
            }
        }
        stage('Pruebas backend') {
            when { environment name: 'DEPLOY_ENV', value: 'test' }
            steps {
                // Se copia el código dentro del contenedor para no dejar archivos de root (target/) en el workspace.
                sh '''
                    docker network create pc-test-net || true
                    docker run -d --rm --name pc-test-db --network pc-test-net \
                        -e MYSQL_DATABASE=petcare_test -e MYSQL_USER=dev -e MYSQL_PASSWORD=devpass -e MYSQL_ROOT_PASSWORD=rootpass mysql:8.4
                    for i in $(seq 1 30); do docker exec pc-test-db mysqladmin ping -udev -pdevpass --silent && break; sleep 2; done
                    docker run --rm --network pc-test-net -v "$PWD/service":/src:ro -v petcare-maven-cache:/root/.m2 \
                        -e TEST_DB_HOST=pc-test-db -e TEST_DB_PORT=3306 maven:3.9-eclipse-temurin-21 \
                        sh -c 'cp -r /src /app && cd /app && mvn -B test'
                '''
            }
            post {
                always { sh 'docker rm -f pc-test-db || true; docker network rm pc-test-net || true' }
            }
        }
        stage('Pruebas frontend') {
            when { environment name: 'DEPLOY_ENV', value: 'test' }
            steps {
                // Igual que el backend: se trabaja sobre una copia para no dejar node_modules de root en el workspace.
                sh '''
                    docker run --rm -v "$PWD/client":/src:ro node:22-alpine \
                        sh -c 'mkdir /app && cd /src && tar --exclude=./node_modules --exclude=./dist -cf - . | tar -xf - -C /app && cd /app && npm ci && npm run lint && npm test'
                '''
            }
        }
        stage('Construir imágenes') {
            steps {
                withCredentials([file(credentialsId: env.ENV_CREDENTIAL, variable: 'ENV_FILE')]) {
                    sh 'docker compose -p "$COMPOSE_PROJECT_NAME" -f docker-compose.yml --env-file "$ENV_FILE" build'
                }
            }
        }
        stage('Levantar servicios') {
            steps {
                // No se usa "down -v": los volúmenes conservan la base de datos entre despliegues.
                withCredentials([file(credentialsId: env.ENV_CREDENTIAL, variable: 'ENV_FILE')]) {
                    sh 'docker compose -p "$COMPOSE_PROJECT_NAME" -f docker-compose.yml --env-file "$ENV_FILE" up -d --remove-orphans'
                }
            }
        }
        stage('Verificar') {
            steps {
                // La API tarda en arrancar (migraciones): se espera hasta 3 minutos a que /api/health responda 200 a través del frontend.
                sh '''
                    for i in $(seq 1 36); do
                        code=$(curl -s -o /dev/null -w "%{http_code}" "http://localhost:${WEB_PORT}/api/health" || true)
                        if [ "$code" = "200" ]; then echo "La app responde en el puerto ${WEB_PORT}"; exit 0; fi
                        sleep 5
                    done
                    echo "La app no respondió a tiempo (último código: $code)"
                    docker compose -p "$COMPOSE_PROJECT_NAME" -f docker-compose.yml ps
                    exit 1
                '''
            }
        }
        stage('Limpiar imágenes huérfanas') {
            steps {
                sh 'docker image prune -f'
            }
        }
    }
    post {
        success { echo "Despliegue de PetCare (${env.DEPLOY_ENV}) finalizado" }
        failure { echo "Ocurrió un error en el pipeline de PetCare (${env.DEPLOY_ENV ?: 'sin entorno'})" }
    }
}
