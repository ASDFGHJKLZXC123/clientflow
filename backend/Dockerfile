# Development-friendly image for the ClientFlow backend.
# Uses Maven + Eclipse Temurin JDK 21 and runs the app via the
# Spring Boot Maven plugin, so no local target/ build is required.
FROM maven:3.9-eclipse-temurin-21

WORKDIR /app

# Copy the build descriptor first so dependency resolution can be cached
# independently of source changes.
COPY pom.xml ./

# Copy application sources.
COPY src ./src

EXPOSE 8080

CMD ["mvn", "spring-boot:run"]
