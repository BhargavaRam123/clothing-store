# One image with the site and the API, so browsers see a single address. Used locally, in tests and online.
FROM node:26-alpine AS site
WORKDIR /site
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /build
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY backend/src src
COPY --from=site /site/dist/frontend/browser/ src/main/resources/static/
# Tests run in CI before the image is built.
RUN ./mvnw -B -q package -Dmaven.test.skip=true -Dspotless.check.skip=true \
    && java -Djarmode=tools -jar target/app.jar extract --layers --destination extracted

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app
COPY --from=build /build/extracted/dependencies/ ./
COPY --from=build /build/extracted/spring-boot-loader/ ./
COPY --from=build /build/extracted/snapshot-dependencies/ ./
COPY --from=build /build/extracted/application/ ./
# Practice start that records the loaded classes, so real starts are faster. It has no database and is
# meant to fail; the file it leaves behind is what we want.
RUN DB_URL=jdbc:postgresql://127.0.0.1:1/none DB_USERNAME=none DB_PASSWORD=none \
    STORE_IMAGES_BUCKET=none STORE_IMAGES_REGION=none SPRING_DATASOURCE_HIKARI_INITIALIZATIONFAILTIMEOUT=1 \
    java -XX:ArchiveClassesAtExit=app.jsa -jar app.jar > /dev/null 2>&1 || test -s app.jsa
USER app
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=5 \
    CMD wget -q -O /dev/null "http://127.0.0.1:${PORT:-8080}/api/health/readiness" || exit 1
ENTRYPOINT ["java", "-XX:SharedArchiveFile=app.jsa", "-XX:MaxRAMPercentage=50", "-jar", "app.jar"]
