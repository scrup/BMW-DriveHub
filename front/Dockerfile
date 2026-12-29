FROM node:22-alpine AS builder
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
ENV VITE_API_GATEWAY_URL=http://localhost:28080 VITE_KEYCLOAK_URL=http://localhost:28081 VITE_USE_PREVIEW_DATA=false
RUN npm run build
FROM nginx:alpine
COPY default.conf /etc/nginx/conf.d/default.conf
COPY --from=builder /app/dist /usr/share/nginx/html
