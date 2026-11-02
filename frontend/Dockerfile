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

# Copy our custom nginx configuration
COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]