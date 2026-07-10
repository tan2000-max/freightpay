FROM node:24-alpine AS frontend-build

WORKDIR /workspace
COPY frontend/package.json frontend/package-lock.json frontend/
WORKDIR /workspace/frontend
RUN npm ci

WORKDIR /workspace
COPY backend/src/main/resources/graphql backend/src/main/resources/graphql
COPY frontend frontend
WORKDIR /workspace/frontend
ARG VITE_API_URL
ENV VITE_API_URL=${VITE_API_URL}
ENV VITE_DEMO_MODE=false
ENV VITE_PREFILL_DEMO_LOGIN=false
RUN npm run graphql:codegen && npm run build

FROM eclipse-temurin:21-jdk-alpine AS backend-build

WORKDIR /workspace
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml ./
RUN ./mvnw --batch-mode -Dmaven.test.skip=true dependency:go-offline
COPY backend/src src
COPY --from=frontend-build /workspace/frontend/dist src/main/resources/static
RUN ./mvnw --batch-mode -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-alpine

RUN addgroup -S freightpay && adduser -S freightpay -G freightpay
WORKDIR /app
COPY --from=backend-build /workspace/target/freightpay-backend-0.0.1-SNAPSHOT.jar app.jar
USER freightpay
EXPOSE 10000
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-Djava.security.egd=file:/dev/urandom", "-jar", "/app/app.jar"]
