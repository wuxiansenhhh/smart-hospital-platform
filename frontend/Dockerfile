# ---------- 构建阶段 ----------
FROM node:20-alpine AS build
WORKDIR /app

# 利用缓存：先装依赖
COPY package*.json ./
RUN npm ci --no-audit --no-fund

COPY . .
# 构建产物输出到 dist/
RUN npm run build

# ---------- 运行阶段 ----------
FROM nginx:1.25-alpine
COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
