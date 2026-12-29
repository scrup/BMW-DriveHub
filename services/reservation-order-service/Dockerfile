
# Étape 1 : Image de base
FROM node:24-alpine AS builder

# Dossier de travail
WORKDIR /app

# Copier les fichiers de dépendances
COPY package*.json ./

# Installer les dépendances
RUN npm ci

# Copier le code source
COPY . .

# Compiler NestJS
RUN npm run build


# Étape 2 : Image finale
FROM node:24-alpine AS production

WORKDIR /app

ENV NODE_ENV=production

# Copier les fichiers nécessaires
COPY package*.json ./

# Installer uniquement les dépendances de production
RUN npm ci --omit=dev && npm cache clean --force

# Copier le résultat de compilation
COPY --from=builder /app/dist ./dist

# Port du microservice
EXPOSE 3001

# Démarrer NestJS
CMD ["node", "dist/main.js"]
