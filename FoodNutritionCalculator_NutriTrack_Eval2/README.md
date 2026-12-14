# NutriTrack — Food Nutrition Calculator and Management System (Evaluation 2)

Core Java 17 + HTML, CSS and vanilla JavaScript. The Java program serves both the API and the web page.
Evaluation 1 features are all kept. Evaluation 2 adds **multithreading, JDBC, lambdas and streams, generics and file handling**,
and a redesigned **light-mode** frontend (white background, soft green accents; there is no dark mode). Only syllabus topics are used (the one library is the JDBC driver jar).

## Run
1. Install JDK 17+.
2. Windows: double-click `RUN.bat`. It downloads the H2 JDBC driver into `lib/` on first run (internet needed once), compiles and starts the server.
   Linux/macOS: `./run.sh`.
3. Open **http://localhost:8080**. Port busy? `java -Dnutri.port=8081 ...` (see below).

Manual start (from this folder):
```
javac --release 17 --add-modules jdk.httpserver -d out (all .java files under src)
java --add-modules jdk.httpserver -cp "out;lib\*" main.Main        (Linux/macOS: -cp "out:lib/*")
```
Data now **persists** in `data/nutritrack.mv.db` (meals, goal, custom foods, favourites, saved days, activity).
To use MySQL see `lib/README.txt`.

Options: `-Dnutri.port=8081`, `-Dnutri.autosave.seconds=60`, `-Dnutri.db.url / user / password / driver`.

## What is new, and where it lives (viva map)

| Lectures | Topic | Feature | Where |
|---|---|---|---|
| 28-29 | Thread states, daemon, priority, tracing | **Lab → Thread states**: four threads walked through NEW, RUNNABLE, TIMED_WAITING, BLOCKED, WAITING, TERMINATED, with daemon flag, priority and an execution trace. **Lab → Running threads**: live table of the app's own threads (`nutri-activity-logger`, `nutri-auto-saver`, `nutri-req-N`). Every activity line records the thread that produced it. | `concurrent/ConcurrencyLab.states()`, `ThreadMonitor`, `ActivityEvent.now()` |
| 30-31 | Race condition, synchronized, atomicity, visibility | **Lab → Race condition**: plain `int` vs `volatile int` vs `synchronized` counter. `MealService` and `FoodService` methods are `synchronized` (one intrinsic lock per service); multi-part JSON responses use `synchronized (mealService)` blocks. `RequestExecutor` gives each HTTP request its own thread, so the locks are really needed. | `ConcurrencyLab.race()`, `service/*Service`, `web/ApiHandler.mealResponse()`, `concurrent/RequestExecutor` |
| 32-33 | wait / notify / notifyAll, producer-consumer | **Activity feed**: request threads (producers) `put()` events into a bounded buffer; one daemon thread (consumer) `take()`s them and writes to the database and `data/logs/activity.log`. Guarded blocks (`while (...) wait();`) and `notifyAll()`. The **auto-saver** daemon uses `wait(timeout)` and is woken with `notifyAll()` on shutdown. | `concurrent/BoundedBuffer`, `ActivityLogger`, `AutoSaver` |
| 34-36 | JDBC architecture, driver, URL, DriverManager, Connection | `Class.forName` → `DriverManager.getConnection(url, user, password)`; URL/driver configurable; tables created with `Statement`. | `db/Database` |
| 37-39 | Statement, PreparedStatement, executeQuery/Update, binding, resources | Every user-supplied value is bound with `?` (no string-built SQL). Batch insert with commit/rollback. All resources in try-with-resources. `Statement` only for fixed DDL and `COUNT(*)`. | `db/*Dao` |
| 40-42 | CRUD, ResultSet, typed getters, object mapping | Generic `Dao<T,K>` implemented by `FoodDao` (foods) and `HistoryDao` (saved days). **Create** custom food, **Read** (`rs.next()` loop → `Food` objects), **Update** (new *Edit custom food*), **Delete**. Save-day = UPDATE, else INSERT. | `db/Dao`, `FoodDao.map()`, `HistoryDao` |
| 43-46 | Lambdas, functional interfaces, method references, stream pipelines | Library search (`filter` → `sorted` → `collect`), **Fits what you have left** (`filter`, `sorted`, `limit`), **food-group totals** (`filter`, `mapToDouble`, `sum`), **biggest contributors** (`sorted`, `limit`, `map`), **different foods** (`map`, `distinct`, `count`), **runners-up** (`skip`, `limit`), **weekly insights**. Lambda comparators (`BY_FIBRE`), method references (`MealItem::getCalories`), custom `@FunctionalInterface NutrientSelector`. | `service/ReportService`, `FoodService.search()`, `utility/NutrientSelector` |
| 47-48 | Generics | Generic class `Page<T>` (pagination with `skip`/`limit`), generic interface `Dao<T,K>`, generic `BoundedBuffer<T>`, generic methods with bounded type (`<T extends NutritionInfo>`, `<T extends Comparable<T>>`) and wildcards (`List<? extends NutritionInfo>`), diamond `<>` everywhere in new code. | `utility/Page`, `utility/Stats`, `db/Dao`, `concurrent/BoundedBuffer` |
| 49-51 | Byte and character streams, StreamTokenizer | Export with `FileWriter`/`BufferedWriter`/`PrintWriter`; import with `FileReader`/`BufferedReader`; **CSV line parsing with `StreamTokenizer`** (quoted fields); **backup copies with `FileInputStream`/`FileOutputStream`** (byte buffer loop). | `service/FileService` |
| 52-54 | File handling + collections, validation, exception-safe | **Data tab**: export custom foods, all foods, today's meals, saved days to CSV; **Back up now** and **Restore** (custom foods and saved days, from `data/backups`; file names are validated); import foods from CSV with per-line validation (columns, category, numbers, duplicates, limits). Bad rows are skipped and reported with line numbers; good rows go into the collections and the database. | `FileService.importFoods()`, `createBackup()`, `restore()`, `web/DownloadHandler` |
| 55-58 | Project planning, integration | Layered structure (`model`, `db`, `service`, `concurrent`, `utility`, `web`, `frontend`), collections as working copy + JDBC as persistence, stream-based reporting, concurrency where it helps (logging, auto-save). | whole project |

## Features (all)
- **Today**: "plate" ring (each meal is an arc, centre shows kcal left), goal editing, nutrient targets, food-group split, biggest contributors, suggestions that fit the remaining calories, live activity.
- **Plan**: searchable, sortable (name, calories, protein, fibre, carbs), **paged** food library, favourites filter, meal planner with serving stepper.
- **Favourites**, **Report** (printable), **Tools** (protein picks, compare, add / **edit** / delete custom foods).
- **Insights**: 7-day calorie chart against goal, averages, days within goal, saved-day list with delete. Today is auto-saved by a background thread when it changes.
- **Data**: CSV export / import, backup and restore. **Lab**: threads, producer-consumer meter, database counts, race and thread-state demos.
- Light theme only, responsive (bottom tab bar on phones), keyboard-friendly, reduced-motion aware.

## Database tables
`foods`, `favourites`, `meal_entries (log_date, meal, food_id, servings)`, `settings`, `day_history`, `activity_log`.
The 40 built-in foods are inserted on first start (one batch). Custom food IDs start at 100.

## Project structure
| Package | Contents |
|---|---|
| `model` | `NutritionInfo`, abstract `Food` + 5 subclasses, `MealItem`, `Meal`, `HistoryRecord` |
| `db` | `Database`, `Dao<T,K>`, `FoodDao`, `FavouriteDao`, `MealEntryDao`, `SettingsDao`, `HistoryDao`, `ActivityDao` |
| `service` | `FoodService`, `MealService`, `ReportService`, `FileService`, `FoodFactory`, `ImportResult`, `FoodData` |
| `concurrent` | `BoundedBuffer<T>`, `ActivityLogger`, `AutoSaver`, `RequestExecutor`, `ThreadMonitor`, `ConcurrencyLab`, `ActivityEvent` |
| `utility` | `Validator`, `Page<T>`, `Stats`, `NutrientSelector`, comparators |
| `exception` | `FoodNotFoundException`, `InvalidInputException`, `InvalidGoalException` |
| `web` | `WebServer`, `ApiHandler`, `DownloadHandler`, `StaticFileHandler`, `Json` |
| `frontend` | `index.html`, `style.css`, `script.js` |

## API (new routes; the Evaluation 1 routes still work)
| Method | Route | Notes |
|---|---|---|
| GET | `/api/foods/page` | `q, category, sort (name/calories/protein/fibre/carbs), favourites, page, size` |
| POST | `/api/custom/update` | `id` + food fields |
| GET | `/api/analytics`, `/api/weekly`, `/api/suggestions` | stream reports |
| GET | `/api/activity?limit=` | rows written by the consumer thread |
| GET | `/api/system` | threads, buffer counters, database row counts |
| GET | `/api/lab/race?threads=&increments=` , `/api/lab/states` | concurrency demos |
| POST | `/api/import` | `csv` text |
| POST | `/api/history/delete` | `date` |
| POST | `/api/backup` | creates `foods-<time>.csv` and `history-<time>.csv` in `data/backups` |
| GET | `/api/backups` | list of restorable backup files |
| POST | `/api/restore` | `name` (a file from the list) |
| GET | `/download/foods.csv?scope=custom\|all`, `/download/meals.csv`, `/download/history.csv` | CSV export |

## Database configuration
Default: embedded H2 file database at `data/nutritrack` (URL `jdbc:h2:./data/nutritrack;DB_CLOSE_DELAY=-1`, user `sa`, empty password). The driver jar must be in `lib/`
(`RUN.bat` downloads it once). Tables are created automatically on first start. To reset all data, stop the server and delete the `data` folder.
For MySQL, put the connector jar in `lib/`, create an empty database, and add these to the `java` command:
`-Dnutri.db.url=jdbc:mysql://localhost:3306/nutritrack -Dnutri.db.user=root -Dnutri.db.password=... -Dnutri.db.driver=com.mysql.cj.jdbc.Driver`

## Testing status
Verified: Java compiles, JavaScript syntax, server start, all API routes (old and new), custom food create/edit/delete, CSV export/import/backup/restore
with bad rows and path tricks, 40 concurrent requests, race demo, thread-state demo, producer-consumer log, light-mode screens on desktop and phone.
The SQL in `db/*Dao` was reviewed but **not executed** in the build environment (no database driver could be downloaded there); the DAO layer was replaced
by in-memory stand-ins for the tests. Please run the app once on your PC and check that data survives a restart.

## Limitations
Single user, no login. Nutrient targets are a simple rule of thumb, not medical advice. Google Fonts load when online (system font otherwise).


// Practicing Git commit and push