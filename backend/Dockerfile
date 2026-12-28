# Se construye desde la raíz del repositorio: docker build -f backend/Dockerfile .
FROM node:24-slim
ENV NODE_ENV=production
WORKDIR /app/backend
COPY backend/package*.json ./
RUN npm ci --omit=dev
COPY backend/ ./
COPY demo-content/ /app/demo-content/
RUN mkdir -p data && chown node:node data
USER node
EXPOSE 3000
CMD ["node", "src/server.js"]
