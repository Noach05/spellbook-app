# The web version: the PWA and the Spring Boot backend in one image, with only the SRD rules.
# Build and run: docker compose up --build, then open http://localhost:8080
# The rules logic of the Android app as JavaScript. Needs Java and Node.
FROM node:24 AS core
COPY --from=eclipse-temurin:21-jdk /opt/java/openjdk /opt/java/openjdk
ENV JAVA_HOME=/opt/java/openjdk
WORKDIR /src
COPY android/ ./android/
COPY pwa/build-core.mjs ./pwa/
RUN node pwa/build-core.mjs

FROM node:24-alpine AS web
WORKDIR /pwa
COPY pwa/package.json pwa/package-lock.json ./
RUN npm ci
COPY pwa/ ./
COPY --from=core /src/pwa/core ./core
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS server
WORKDIR /backend
COPY backend/pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY backend/src ./src
# Spring Boot serves everything in static/
COPY --from=web /pwa/dist ./src/main/resources/static
# The tests run in the pipeline, before this image is built
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN adduser -D spellbook && mkdir data && chown spellbook data
COPY --from=server /backend/target/dnd-backend-*.jar app.jar
COPY rules/srd ./rules/srd
ENV RULES_DIR=/app/rules RULES_PACKS=srd DATA_DIR=/app/data
USER spellbook
VOLUME /app/data
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=30s CMD wget -qO /dev/null http://localhost:8080/api/characters || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
