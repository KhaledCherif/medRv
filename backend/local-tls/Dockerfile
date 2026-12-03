FROM eclipse-temurin:17-jre
COPY backend/local-tls/init.sh /usr/local/bin/medirdv-init-tls
RUN chmod 755 /usr/local/bin/medirdv-init-tls
ENTRYPOINT ["/usr/local/bin/medirdv-init-tls"]
