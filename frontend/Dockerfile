# syntax=docker/dockerfile:1
# Build context: the project root, like all images of this project.

FROM node:26.15.1-alpine3.24 AS build
WORKDIR /build
# The packages are installed again only when these two files change.
COPY frontend/package.json frontend/package-lock.json ./
RUN --mount=type=cache,id=nextresultai-npm,target=/root/.npm npm ci --no-audit --no-fund
COPY frontend/ ./
# The address of Keycloak for the browser. Vite writes both values into the files.
ARG VITE_KEYCLOAK_URL=http://localhost:18081/realms/nextresultai
ARG VITE_KEYCLOAK_CLIENT_ID=nextresultai-frontend
RUN npm run build

# Runs as the user "nginx" (101) and not as root, so it listens on 8080 instead of 80.
FROM nginxinc/nginx-unprivileged:1.30.6-alpine3.24-slim
COPY frontend/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /build/dist /usr/share/nginx/html
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=5s --start-period=20s --start-interval=1s --retries=5 \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/ || exit 1
