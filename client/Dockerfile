# Etapa 1: genera dist/ (copia la app y las dependencias locales, y versiona el Service Worker)
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --omit=dev
COPY public ./public
COPY scripts ./scripts
RUN node scripts/build.mjs

# Etapa 2: nginx sirve la PWA y actúa como proxy de la API (mismo origen)
FROM nginx:alpine
RUN rm -rf /usr/share/nginx/html/*
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY security-headers.conf /etc/nginx/snippets/security-headers.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
