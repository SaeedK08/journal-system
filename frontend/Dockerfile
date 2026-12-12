# ==========================================
# STAGE 1: Build the React Application
# ==========================================
FROM node:22-alpine AS builder

WORKDIR /app

# 1. Copy package files first for layer caching
COPY package.json package-lock.json ./

# 2. Install dependencies (cached unless package.json/lock change)
RUN npm ci

# 3. Copy source files
COPY . .

# 4. Build production static bundle
RUN npm run build

# ==========================================
# STAGE 2: Serve with Nginx
# ==========================================
FROM nginx:alpine

# Remove default nginx welcome page
RUN rm -rf /usr/share/nginx/html/*

# Copy built assets from builder stage
COPY --from=builder /app/dist /usr/share/nginx/html

# Default upstream URLs (used by Docker Compose & local kind; overridden via env vars on cbhcloud)
ENV USER_SERVICE_URL=http://user-service:8081 \
    CLINICAL_SERVICE_URL=http://clinical-service:8082 \
    MESSAGE_SERVICE_URL=http://message-service:8083 \
    IMAGE_SERVICE_URL=http://image-service:8084 \
    SEARCH_SERVICE_URL=http://search-service:8085 \
    NGINX_ENVSUBST_FILTER=_SERVICE_URL$

# Nginx's built-in entrypoint renders /etc/nginx/templates/*.template -> /etc/nginx/conf.d/*.conf at startup
COPY nginx.conf /etc/nginx/templates/default.conf.template

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
