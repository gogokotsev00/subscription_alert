# syntax=docker/dockerfile:1
FROM node:26-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM caddy:2.11.9-alpine
RUN apk add --no-cache tzdata
COPY Caddyfile /etc/caddy/Caddyfile
COPY --from=build /src/dist /srv
