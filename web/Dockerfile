# Gateway: compila o front (React/Vite) e serve os arquivos estáticos pelo NGINX,
# que também encaminha /api e /ws para os serviços (nginx/nginx.conf, montado pelo compose).
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

FROM nginx:1.27-alpine
COPY --from=build /app/dist /usr/share/nginx/html
