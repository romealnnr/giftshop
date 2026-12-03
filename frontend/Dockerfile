# syntax=docker/dockerfile:1

# ---------- Stage 1: build the static files (Node.js) ----------
FROM node:24-alpine AS build
WORKDIR /app

# Dependencies first: this layer stays cached until package*.json change
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci

# Then the source code; type-checks (tsc -b) and builds into dist/
COPY . .
RUN npm run build

# ---------- Stage 2: serve them (nginx, non-root) ----------
FROM nginxinc/nginx-unprivileged:1.28-alpine

COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY nginx/security-headers.conf /etc/nginx/snippets/security-headers.conf
COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 8080
