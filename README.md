# Eco Footprint – Personal Carbon Footprint Calculator

Log your daily activities (travel, food, home energy, shopping) and Eco Footprint calculates your
carbon footprint in **kg CO₂e**, tells you whether the day was **good or bad** compared with the
1.5 °C sustainable target, and suggests personalised "greener swaps" with the exact saving.

**Live site:** https://eco-footprint-1w81.onrender.com (free hosting: the first visit after a quiet spell can take up to a minute to wake up)

Built for the course **Object Oriented Programming with Java (25AIAEC37)**, RIT Bangalore.

![Dashboard](screenshots/dashboard.png)

## Tech stack
| Layer | Technology |
|-------|------------|
| Backend | Java 17, JDK built-in `com.sun.net.httpserver` (no Spring) |
| Database | H2 (embedded SQL database) via **JDBC** |
| Frontend | HTML, CSS, vanilla JavaScript (charts drawn as SVG) |
| Desktop | Java **Swing** offline calculator |
| Build / deploy | Maven, Docker, Render (free tier) |

## Java concepts used (syllabus map)
| Concept | Where |
|---------|-------|
| Inheritance (single, multilevel, hierarchical), `super` | `model/Activity` → `TravelActivity` → `FlightActivity`; Food/Energy/Shopping |
| `final` class / method | `EmissionFactors`, `FlightActivity`, `Activity.getId()`, `ApiHandler.handle()` |
| Overloading / overriding | `FootprintCalculator.calculate(...)`, `calculateEmission()` in every subclass |
| Abstract class vs interface | `Activity`, `ApiHandler` vs `Calculable`, `Describable`, `ActivityRepository` |
| Packages | `model`, `service`, `exception`, `db`, `threads`, `web`, `desktop` |
| Exceptions (checked, unchecked, custom, try/catch/finally, throw/throws) | `InvalidActivityException`, `DataAccessException`, `ApiHandler.handle()` |
| Multithreading (Thread subclass, priority, daemon, interrupt, thread pool) | `threads/CommunityStatsWorker`, `WebServer`, `Main` shutdown hook |
| Collections | `EnumMap`, `TreeMap`, `HashMap`, `HashSet`, `ArrayList`, `Collections.sort` |
| JDBC (connect, query, update, transactions) | `db/DatabaseManager`, `db/JdbcActivityRepository` |
| Swing, layouts, events, adapters | `desktop/EcoFootprintDesktop` |

## Run locally
Needs Java 17+ and Maven.

```bash
mvn package
java -jar target/eco-footprint.jar          # website at http://localhost:8080
java -cp target/eco-footprint.jar com.ecofootprint.desktop.EcoFootprintDesktop   # Swing app
```

## REST API
| Method | Path | Purpose |
|--------|------|---------|
| GET | `/api/factors` | Emission factor table |
| GET/POST/PUT/DELETE | `/api/activities` | List, add, edit, delete activities |
| GET | `/api/summary?user=&date=&days=` | Total, verdict, breakdown, tips |
| GET | `/api/history?user=&days=7` | Daily totals for the chart |
| GET/PUT | `/api/goal?user=` | Read / update daily goal |
| POST | `/api/estimate` | Calculate without saving |
| GET | `/api/community` | Leaderboard (computed by background thread) |

## Swing desktop version
![Swing app](screenshots/swing.png)
