# SkillBridge

Academic skill-based student project discovery, weighted matching, greedy team formation, and skill gap analysis desktop application built with **Java 21 LTS**, **JavaFX 21**, **Apache Maven**, **JDBC**, and **MySQL 8.x**.

## Project Structure

```text
SkillBridge/
├── config/
│   └── db.properties.example        # JDBC template (copy to config/db.properties)
├── database/
│   ├── schema.sql                   # MySQL 8.x schema (7 normalized tables)
│   └── seed.sql                     # Initial skill catalog
├── docs/
│   └── PROJECT_REPORT.md            # Academic project report & architecture notes
├── pom.xml                          # Maven build, JavaFX 21, MySQL Connector/J, JUnit 5
└── src/
    ├── main/
    │   ├── java/com/skillbridge/
    │   │   ├── algorithm/           # WeightedSkillMatcher, GreedyTeamRecommender, SkillGapAnalyzer, ScoringStrategy
    │   │   ├── controller/          # JavaFX Controllers (Auth, MainShell, Dashboard, Profile, Projects, Matching, Invitations, SkillGap)
    │   │   ├── dao/                 # DAO interfaces & JDBC implementations
    │   │   ├── database/            # DatabaseConfig, DatabaseConnectionManager, SchemaInitializer
    │   │   ├── model/               # Domain entities & immutable result records
    │   │   ├── service/             # Business services, AppContext, AppEventBus, PasswordHasher
    │   │   ├── Launcher.java
    │   │   └── SkillBridgeApp.java
    │   └── resources/styles/
    │       └── skillbridge.css
    └── test/java/com/skillbridge/    # JUnit 5 unit tests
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
# Compile & run JUnit 5 unit tests
mvn test

# Launch JavaFX desktop application
mvn javafx:run
```
