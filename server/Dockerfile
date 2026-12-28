# Built by .github/workflows/ci.yml, from the folder with coffee-server.jar in it. Nothing runs here, so it's the same for every kind of processor.
FROM eclipse-temurin:21-jre-alpine
COPY coffee-server.jar /coffee-server.jar
ENV DATA=/data APP=/app SECRET_FILE=/run/secrets/secret KEY_FILE=/run/secrets/gemini
EXPOSE 8420
VOLUME /data
USER 1000:1000
HEALTHCHECK --interval=60s --timeout=5s --start-period=20s CMD wget -qO- http://127.0.0.1:8420/health || exit 1
ENTRYPOINT ["java", "-Xmx256m", "-jar", "/coffee-server.jar"]
