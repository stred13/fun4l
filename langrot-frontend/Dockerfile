FROM node:24-alpine AS base
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .

FROM base AS test
CMD ["sh", "-c", "npm run lint && npm test && npm run build"]

FROM base AS build
RUN npm run build

FROM nginx:1-alpine AS runtime
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/dist /usr/share/nginx/html
EXPOSE 80
