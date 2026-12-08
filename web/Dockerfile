# ---- build stage: compile the React app to static files ----
FROM node:26-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci                      # cached layer: re-runs only when dependencies change
COPY . .
RUN npm run build               # type-checks, then writes dist/

# ---- runtime stage: nginx serves the files and proxies /api to the Spring service ----
FROM nginx:alpine
COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 80
