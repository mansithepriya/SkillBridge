# SkillBridge

Academic skill-based student project discovery, weighted matching, greedy team formation, and skill gap analysis desktop application built with **Java 21 LTS**, **JavaFX 21**, **Apache Maven**, **JDBC**, and **MySQL 8.x**.

## Project Structure (Multi-Module Maven)

```text
SkillBridge/
├── config/
│   └── db.properties.example            # JDBC template (copy to config/db.properties)
├── database/
│   ├── schema.sql                       # MySQL 8.x schema (7 normalized tables)
│   └── seed.sql                         # Initial skill catalog
├── docs/
│   └── PROJECT_REPORT.md                # Academic project report & architecture notes
├── pom.xml                              # Parent POM (Java 21, dependency & plugin management)
├── skillbridge-core/
│   ├── pom.xml                          # JavaFX-free shared core module
│   └── src/
│       ├── main/java/com/skillbridge/   # model, algorithm, dao, database, service
│       └── test/java/com/skillbridge/   # Algorithm & service JUnit 5 tests
└── skillbridge-desktop/
    ├── pom.xml                          # JavaFX 21 desktop client (depends on skillbridge-core)
    └── src/
        ├── main/java/com/skillbridge/   # SkillBridgeApp, Launcher, controller/*
        ├── main/resources/styles/       # skillbridge.css
        └── test/java/com/skillbridge/   # JavaFX controller UI tests
```

## Database Configuration

SkillBridge reads MySQL credentials from environment variables or `config/db.properties` (never hardcoded in source):

1. Environment variables:
   - `SKILLBRIDGE_DB_URL`
   - `SKILLBRIDGE_DB_USER`
   - `SKILLBRIDGE_DB_PASSWORD`
2. Or copy `config/db.properties.example` to `config/db.properties` and set your MySQL username and password, or use the **MySQL Setup / Test** button directly inside the SkillBridge sign-in screen to test connectivity and initialize `database/schema.sql` + sample data.

## Build, Test, and Launch Commands

Ensure `JAVA_HOME` points to `D:\DevTools\Java\jdk-21` and Maven is on `PATH` (`D:\DevTools\Maven\bin`):

```powershell
# Compile & run all JUnit 5 tests across both modules
mvn test

# Install skillbridge-core to local Maven repo and launch the JavaFX desktop application
mvn install -DskipTests
mvn -pl skillbridge-desktop javafx:run
```
