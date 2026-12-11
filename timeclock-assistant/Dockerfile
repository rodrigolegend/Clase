# Compilacion en una etapa aparte para que la imagen final no lleve Maven.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app

# Usuario sin privilegios: el contenedor no necesita root para nada.
RUN useradd --system --create-home --uid 10001 timeclock \
    && mkdir -p /app/data \
    && chown -R timeclock:timeclock /app

COPY --from=build /build/target/timeclock-assistant-*.jar /app/timeclock-assistant.jar

USER timeclock
VOLUME ["/app/data"]

ENV TIMECLOCK_DB=/app/data/timeclock.db \
    JAVA_OPTS="-Xmx128m"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/timeclock-assistant.jar"]
