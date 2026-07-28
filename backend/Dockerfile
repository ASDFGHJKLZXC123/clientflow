# Development-friendly image for the ClientFlow backend.
# Uses Eclipse Temurin JDK 21 and runs the app via the Maven Wrapper
# (./mvnw), so the Maven version is pinned by .mvn/wrapper/maven-wrapper.properties
# and matches what CI and local developers use. The base image still bundles a
# Maven 3.9.x (matching the pinned wrapper version) so the wrapper's own
# distribution download is fast/cached; no local target/ build is required.
FROM maven:3.9-eclipse-temurin-21

# The pinned Maven Wrapper distribution is a ZIP archive.
RUN apt-get update \
    && apt-get install -y --no-install-recommends unzip \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

# Copy the Maven wrapper first so it (and any distribution download it triggers)
# can be cached independently of source changes.
COPY .mvn ./.mvn
COPY mvnw ./
RUN chmod +x ./mvnw

# Copy the build descriptor next so dependency resolution can be cached
# independently of source changes.
COPY pom.xml ./

# Copy application sources.
COPY src ./src

EXPOSE 8080

# Run via the wrapper so the container uses the same Maven entrypoint as CI/local.
CMD ["./mvnw", "spring-boot:run"]
