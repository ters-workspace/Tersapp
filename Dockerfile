# =========================
# BUILD STAGE
# =========================
FROM maven:3.9.9-eclipse-temurin-17 AS build

WORKDIR /app
COPY . .

RUN mvn -B clean package -DskipTests


# =========================
# RUNTIME STAGE
# =========================
FROM eclipse-temurin:17-jdk

WORKDIR /app

ENV TZ=Asia/Riyadh \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -Duser.timezone=Asia/Riyadh"

# Tesseract (tess4j loads libtesseract through JNA) + Arabic/English language data
RUN apt-get update && apt-get install -y --no-install-recommends \
    tesseract-ocr \
    tesseract-ocr-ara \
    tesseract-ocr-eng \
    libtesseract-dev \
    libleptonica-dev \
    && rm -rf /var/lib/apt/lists/*

# Application
COPY --from=build /app/target/Tears-0.0.1-SNAPSHOT.jar app.jar

# tesseract.datapath=/app/tessdata
COPY src/main/resources/tessdata /app/tessdata

# ocr.script.path=python/ocr.py (relative to WORKDIR /app)
COPY python/ocr.py /app/python/ocr.py

# Persistent uploads on a Railway volume (see docker-entrypoint.sh)
COPY docker-entrypoint.sh /app/docker-entrypoint.sh
RUN sed -i 's/\r$//' /app/docker-entrypoint.sh && chmod +x /app/docker-entrypoint.sh

EXPOSE 8080

ENTRYPOINT ["/app/docker-entrypoint.sh"]
