FROM nginx:1.28-alpine
COPY server/gateway/default.conf /etc/nginx/conf.d/default.conf
COPY server/gateway/mock-bank/ /usr/share/nginx/mock-bank/
EXPOSE 8080 8081
