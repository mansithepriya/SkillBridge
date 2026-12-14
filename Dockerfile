# Multi-stage production build for skillbridge-web (Java 21 + Spring Boot)
# Build context must be repository root so Maven resolves skillbridge-core and skillbridge-web.

FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

# Copy Maven descriptors first to maximize layer caching of dependencies
COPY pom.xml ./
COPY skillbridge-core/pom.xml skillbridge-core/pom.xml
COPY skillbridge-desktop/pom.xml skillbridge-desktop/pom.xml
COPY skillbridge-web/pom.xml skillbridge-web/pom.xml

RUN mvn -B -pl skillbridge-web -am dependency:go-offline

# Copy only backend-required module sources (desktop module is excluded from image build)
COPY skillbridge-core/src skillbridge-core/src
COPY skillbridge-web/src skillbridge-web/src

RUN mvn -B -pl skillbridge-web -am clean package -DskipTests \
    && cp skillbridge-web/target/skillbridge-web-[0-9]*.jar /build/app.jar


FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

# Run application as dedicated non-root user
RUN addgroup -S spring && adduser -S spring -G spring

COPY --from=builder --chown=spring:spring /build/app.jar /app/app.jar

USER spring:spring

ENV SPRING_PROFILES_ACTIVE=prod
ENV PORT=8080
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=25.0 -Djava.security.egd=file:/dev/./urandom"

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Dserver.port=${PORT:-8080} -jar /app/app.jar"]
