FROM node:18-alpine AS build
WORKDIR /app
COPY frontend/medirdv-angular/package*.json ./
RUN npm ci
COPY frontend/medirdv-angular/ ./
RUN npm run build -- --configuration=appointment-integration

FROM nginx:1.27-alpine
COPY frontend/nginx.local.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/medirdv-angular /usr/share/nginx/html
