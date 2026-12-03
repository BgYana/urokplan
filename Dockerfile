FROM nginx:1.28-alpine
COPY server/gateway/default.conf /etc/nginx/conf.d/default.conf
EXPOSE 8080
