package web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import concurrent.ActivityLogger;
import concurrent.AutoSaver;
import concurrent.ConcurrencyLab;
import concurrent.RequestExecutor;
import concurrent.ThreadMonitor;
import db.ActivityDao;
import db.Database;
import java.io.*;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.*;
import model.*;
import service.*;
import exception.*;
import utility.Page;
import utility.Validator;

public class ApiHandler implements HttpHandler {
    private final FoodService foodService;
    private final MealService mealService;
    private final ReportService reportService;
    private final FileService fileService;
    private final ActivityLogger activity;
    private final ActivityDao activityDao;
    private final AutoSaver autoSaver;
    private final RequestExecutor executor;

    public ApiHandler(FoodService fs, MealService ms, ReportService rs, FileService files,
                      ActivityLogger activity, ActivityDao activityDao, AutoSaver autoSaver, RequestExecutor executor) {
        foodService = fs;
        mealService = ms;
        reportService = rs;
        fileService = files;
        this.activity = activity;
        this.activityDao = activityDao;
        this.autoSaver = autoSaver;
        this.executor = executor;
    }

    public void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            String method = ex.getRequestMethod();
            Map<String, String> params = parseParams(ex);
            String response;
            int status = 200;

            if ("/api/foods".equals(path) && "GET".equals(method)) {
                boolean favouritesOnly = "true".equalsIgnoreCase(value(params,"favourites","false"));
                response = Json.foods(foodService.search(value(params,"q",""),
                    value(params,"category","All"), value(params,"sort","name"), favouritesOnly), foodService);
            } else if ("/api/foods/page".equals(path) && "GET".equals(method)) {
                boolean favouritesOnly = "true".equalsIgnoreCase(value(params,"favourites","false"));
                int page = Validator.integer(value(params,"page","1"), "Page");
                int size = Validator.integer(value(params,"size","12"), "Page size");
                if (size < 1 || size > 50) throw new InvalidInputException("Page size must be between 1 and 50.");
                Page<Food> result = foodService.searchPage(value(params,"q",""), value(params,"category","All"),
                    value(params,"sort","name"), favouritesOnly, page, size);
                response = Json.foodPage(result, foodService);
            } else if ("/api/meals".equals(path) && "GET".equals(method)) {
                response = mealResponse();
            } else if ("/api/add".equals(path) && "POST".equals(method)) {
                int id = Validator.integer(value(params,"id",""), "Food ID");
                double servings = Validator.servings(value(params,"servings","1"), "Servings");
                String mealName = value(params,"meal","Breakfast");
                Food food = foodService.findById(id);
                mealService.addFood(mealName, food, servings);
                activity.log("Added " + food.getName() + " x" + Json.num(servings) + " to " + mealName);
                response = "{\"message\":\"Food added successfully.\"}";
            } else if ("/api/servings".equals(path) && "POST".equals(method)) {
                int id = Validator.integer(value(params,"id",""), "Food ID");
                double servings = Validator.servings(value(params,"servings",""), "Servings");
                String mealName = value(params,"meal","Breakfast");
                mealService.updateServings(mealName, id, servings);
                activity.log("Changed servings of " + foodService.findById(id).getName() + " in " + mealName + " to " + Json.num(servings));
                response = "{\"message\":\"Servings updated.\"}";
            } else if ("/api/favourites".equals(path) && "GET".equals(method)) {
                response = Json.foods(foodService.getFavourites(), foodService);
            } else if ("/api/favourites/add".equals(path) && "POST".equals(method)) {
                int id = Validator.integer(value(params,"id",""), "Food ID");
                foodService.addFavourite(id);
                activity.log("Added " + foodService.findById(id).getName() + " to favourites");
                response = "{\"message\":\"Added to favourites.\"}";
            } else if ("/api/favourites/remove".equals(path) && "POST".equals(method)) {
                int id = Validator.integer(value(params,"id",""), "Food ID");
                if (!foodService.removeFavourite(id)) throw new InvalidInputException("That food is not in your favourites.");
                response = "{\"message\":\"Removed from favourites.\"}";
            } else if ("/api/report".equals(path) && "GET".equals(method)) {
                response = reportResponse();
            } else if ("/api/remove".equals(path) && "POST".equals(method)) {
                int id = Validator.integer(value(params,"id",""), "Food ID");
                String mealName = value(params,"meal","Breakfast");
                if (!mealService.removeFood(mealName, id)) throw new InvalidInputException("Food entry was not found in that meal.");
                activity.log("Removed a food from " + mealName);
                response = "{\"message\":\"Food removed.\"}";
            } else if ("/api/clear".equals(path) && "POST".equals(method)) {
                String mealName = value(params,"meal","Breakfast");
                mealService.clearMeal(mealName);
                activity.log("Cleared " + mealName);
                response = "{\"message\":\"Meal cleared.\"}";
            } else if ("/api/goal".equals(path) && "POST".equals(method)) {
                double goal = Validator.number(value(params,"goal",""), "Calorie goal");
                mealService.setGoal(goal);
                activity.log("Calorie goal set to " + Math.round(goal) + " kcal");
                response = "{\"message\":\"Daily goal updated.\"}";
            } else if ("/api/custom/delete".equals(path) && "POST".equals(method)) {
                int id = Validator.integer(value(params,"id",""), "Food ID");
                String name = foodService.findById(id).getName();
                if (!foodService.deleteCustom(id)) throw new InvalidInputException("Only existing custom foods can be deleted.");
                int removed = mealService.removeFoodEverywhere(id);
                activity.log("Deleted custom food " + name);
                response = "{\"message\":\"Custom food deleted." +
                    (removed > 0 ? " It was also removed from " + removed + " meal(s)." : "") + "\"}";
            } else if ("/api/custom/update".equals(path) && "POST".equals(method)) {
                int id = Validator.integer(value(params,"id",""), "Food ID");
                Food f = readFoodForm(params, id);
                Food updated = foodService.updateCustom(id, f.getName(), f.getCategory(), f.getServing(),
                    f.getCalories(), f.getProtein(), f.getCarbs(), f.getFat(), f.getFibre());
                mealService.replaceFood(updated);
                activity.log("Edited custom food " + updated.getName());
                response = "{\"message\":\"Custom food updated.\",\"food\":" + Json.food(updated, foodService) + "}";
            } else if ("/api/custom".equals(path) && "POST".equals(method)) {
                Food f = readFoodForm(params, -1);
                Food created = foodService.addCustom(f.getName(), f.getCategory(), f.getServing(),
                    f.getCalories(), f.getProtein(), f.getCarbs(), f.getFat(), f.getFibre());
                activity.log("Created custom food " + created.getName());
                response = "{\"message\":\"Custom food added.\",\"food\":" + Json.food(created, foodService) + "}";
            } else if ("/api/compare".equals(path) && "GET".equals(method)) {
                Food a = foodService.findById(Validator.integer(value(params,"a",""),"First food ID"));
                Food b = foodService.findById(Validator.integer(value(params,"b",""),"Second food ID"));
                response = "{\"first\":" + Json.food(a, foodService) + ",\"second\":" + Json.food(b, foodService) + "}";
            } else if ("/api/recommendations".equals(path) && "GET".equals(method)) {
                response = Json.foods(foodService.getTopProtein(5), foodService);
            } else if ("/api/suggestions".equals(path) && "GET".equals(method)) {
                double remaining = mealService.getGoal() - mealService.total(NutritionInfo.CALORIES);
                response = "{\"remaining\":" + Json.num(remaining) + ",\"foods\":"
                    + Json.foods(new ArrayList<Food>(foodService.fitting(remaining, 5)), foodService) + "}";
            } else if ("/api/searches".equals(path) && "GET".equals(method)) {
                response = Json.stringArray(foodService.getRecentSearches());
            } else if ("/api/history".equals(path) && "POST".equals(method)) {
                String date = value(params,"date",java.time.LocalDate.now().toString());
                try {
                    java.time.LocalDate.parse(date);
                } catch (java.time.format.DateTimeParseException dateError) {
                    throw new InvalidInputException("Date must use YYYY-MM-DD format.");
                }
                mealService.saveDay(date);
                activity.log("Saved the summary for " + date);
                response = "{\"message\":\"Today's summary saved.\"}";
            } else if ("/api/history/delete".equals(path) && "POST".equals(method)) {
                if (!mealService.deleteHistory(value(params,"date",""))) throw new InvalidInputException("That day was not found in history.");
                activity.log("Deleted saved day " + value(params,"date",""));
                response = "{\"message\":\"Saved day deleted.\"}";
            } else if ("/api/history".equals(path) && "GET".equals(method)) {
                response = Json.historyList(mealService.getHistory());
            } else if ("/api/analytics".equals(path) && "GET".equals(method)) {
                response = analyticsResponse();
            } else if ("/api/weekly".equals(path) && "GET".equals(method)) {
                response = weeklyResponse();
            } else if ("/api/activity".equals(path) && "GET".equals(method)) {
                int limit = Validator.integer(value(params,"limit","15"), "Limit");
                if (limit < 1 || limit > 100) throw new InvalidInputException("Limit must be between 1 and 100.");
                response = Json.activity(activityDao.latest(limit));
            } else if ("/api/system".equals(path) && "GET".equals(method)) {
                response = systemResponse();
            } else if ("/api/lab/race".equals(path) && "GET".equals(method)) {
                int threads = Validator.integer(value(params,"threads","4"), "Threads");
                int increments = Validator.integer(value(params,"increments","100000"), "Increments");
                if (threads < 2 || threads > 8) throw new InvalidInputException("Threads must be between 2 and 8.");
                if (increments < 1000 || increments > 5000000) throw new InvalidInputException("Increments must be between 1000 and 5000000.");
                response = raceResponse(ConcurrencyLab.race(threads, increments));
            } else if ("/api/lab/states".equals(path) && "GET".equals(method)) {
                response = statesResponse(ConcurrencyLab.states());
            } else if ("/api/import".equals(path) && "POST".equals(method)) {
                ImportResult result = fileService.importFoods(value(params,"csv",""), foodService);
                activity.log("Imported foods from CSV: " + result.imported + " added, " + result.skipped + " skipped");
                response = importResponse(result);
            } else if ("/api/backups".equals(path) && "GET".equals(method)) {
                response = Json.stringArray(new ArrayList<String>(fileService.listBackups()));
            } else if ("/api/backup".equals(path) && "POST".equals(method)) {
                ArrayList<Food> custom = new ArrayList<>();
                for (Food f : foodService.getAll()) {
                    if (FoodService.isCustomId(f.getId())) custom.add(f);
                }
                List<String> files = fileService.createBackup(custom, mealService.getHistory());
                activity.log("Backup created: " + String.join(", ", files));
                response = "{\"message\":\"Backup created.\",\"files\":" + Json.stringArray(new ArrayList<String>(files)) + "}";
            } else if ("/api/restore".equals(path) && "POST".equals(method)) {
                String name = value(params,"name","");
                ImportResult result = fileService.restore(name, foodService, mealService);
                activity.log("Restored " + name + ": " + result.imported + " restored, " + result.skipped + " skipped");
                response = importResponse(result);
            } else {
                status = 404;
                response = "{\"error\":\"Endpoint not found.\"}";
            }
            send(ex,status,response);
        } catch (FoodNotFoundException | InvalidInputException | InvalidGoalException ex2) {
            send(ex,400,"{\"error\":" + Json.quote(ex2.getMessage()) + "}");
        } catch (SQLException ex2) {
            ex2.printStackTrace();
            send(ex,500,"{\"error\":" + Json.quote("Database error. Check the server window for details.") + "}");
        } catch (Exception ex2) {
            ex2.printStackTrace();
            send(ex,500,"{\"error\":" + Json.quote("Unexpected server error. Please try again.") + "}");
        } finally {
            ex.close();
        }
    }

    /** Reads and validates the food form fields (create and edit share this). Returns a temporary Food object. */
    private Food readFoodForm(Map<String, String> params, int ignoreId) throws InvalidInputException {
        String name = value(params,"name","").trim();
        if (name.length() < 2 || name.length() > 60)
            throw new InvalidInputException("Food name must contain 2 to 60 characters.");
        if (foodService.nameExists(name, ignoreId))
            throw new InvalidInputException("A food named \"" + name + "\" already exists.");
        String serving = value(params,"serving","1 serving").trim();
        if (serving.length() == 0) serving = "1 serving";
        if (serving.length() > 40) throw new InvalidInputException("Serving description must be 40 characters or fewer.");
        String category = value(params,"category","Protein Foods");
        if (!FoodFactory.isValidCategory(category)) throw new InvalidInputException("Choose a valid food category.");
        return FoodFactory.create(0, name, category, serving, nonNegative(params,"calories"),
            nonNegative(params,"protein"), nonNegative(params,"carbs"), nonNegative(params,"fat"), nonNegative(params,"fibre"));
    }

    private double nonNegative(Map<String, String> p, String key) throws InvalidInputException {
        double v = Validator.number(value(p,key,""), key);
        if (v < 0 || v > 10000) throw new InvalidInputException("Enter a valid non-negative value for " + key + " (0 to 10000).");
        return v;
    }

    // Reads that walk several collections hold the MealService lock for the whole response,
    // so the numbers in one response always belong to the same moment.
    private String mealResponse() {
        synchronized (mealService) {
            StringBuilder b = new StringBuilder();
            b.append("{\"meals\":").append(Json.meals(mealService.getMeals(), foodService));
            b.append(",\"date\":").append(Json.quote(mealService.getCurrentDate()));
            b.append(",\"goal\":").append(Json.num(mealService.getGoal()));
            b.append(",\"calories\":").append(Json.num(mealService.total(NutritionInfo.CALORIES)));
            b.append(",\"protein\":").append(Json.num(mealService.total(NutritionInfo.PROTEIN)));
            b.append(",\"carbs\":").append(Json.num(mealService.total(NutritionInfo.CARBS)));
            b.append(",\"fat\":").append(Json.num(mealService.total(NutritionInfo.FAT)));
            b.append(",\"fibre\":").append(Json.num(mealService.total(NutritionInfo.FIBRE)));
            b.append(",\"status\":").append(Json.quote(mealService.goalStatus()));
            b.append(",\"targets\":{\"protein\":").append(Json.num(mealService.target(NutritionInfo.PROTEIN)));
            b.append(",\"carbs\":").append(Json.num(mealService.target(NutritionInfo.CARBS)));
            b.append(",\"fat\":").append(Json.num(mealService.target(NutritionInfo.FAT)));
            b.append(",\"fibre\":").append(Json.num(mealService.target(NutritionInfo.FIBRE))).append("}");
            b.append(",\"mealPercent\":{");
            Iterator<String> it = mealService.getMeals().keySet().iterator();
            boolean first = true;
            while (it.hasNext()) {
                String name = it.next();
                if (!first) b.append(",");
                first = false;
                b.append(Json.quote(name)).append(":").append(Json.num(mealService.mealPercent(name)));
            }
            return b.append("}}").toString();
        }
    }

    private String reportResponse() {
        synchronized (mealService) {
            StringBuilder b = new StringBuilder();
            double calories = mealService.total(NutritionInfo.CALORIES);
            b.append("{\"date\":").append(Json.quote(mealService.getCurrentDate()));
            b.append(",\"goal\":").append(Json.num(mealService.getGoal()));
            b.append(",\"calories\":").append(Json.num(calories));
            b.append(",\"protein\":").append(Json.num(mealService.total(NutritionInfo.PROTEIN)));
            b.append(",\"carbs\":").append(Json.num(mealService.total(NutritionInfo.CARBS)));
            b.append(",\"fat\":").append(Json.num(mealService.total(NutritionInfo.FAT)));
            b.append(",\"fibre\":").append(Json.num(mealService.total(NutritionInfo.FIBRE)));
            b.append(",\"status\":").append(Json.quote(mealService.goalStatus()));
            b.append(",\"statusDetail\":").append(Json.quote(mealService.goalStatusDetail()));
            b.append(",\"meals\":").append(Json.meals(mealService.getMeals(), foodService));
            String most = mealService.mostConsumedFood();
            if (most == null) {
                b.append(",\"mostConsumed\":null");
            } else {
                b.append(",\"mostConsumed\":{\"name\":").append(Json.quote(most))
                    .append(",\"servings\":").append(Json.num(mealService.servingsByFood().get(most).doubleValue())).append("}");
            }
            Meal best = mealService.highestProteinMeal();
            if (best == null) {
                b.append(",\"highestProteinMeal\":null");
            } else {
                b.append(",\"highestProteinMeal\":{\"name\":").append(Json.quote(best.getName()))
                    .append(",\"protein\":").append(Json.num(best.getProtein())).append("}");
            }
            return b.append("}").toString();
        }
    }

    private String analyticsResponse() {
        synchronized (mealService) {
            StringBuilder b = new StringBuilder("{\"categories\":{");
            LinkedHashMap<String, Double> cats = reportService.caloriesByCategory();
            Iterator<Map.Entry<String, Double>> it = cats.entrySet().iterator();
            boolean first = true;
            while (it.hasNext()) {
                Map.Entry<String, Double> e = it.next();
                if (!first) b.append(",");
                first = false;
                b.append(Json.quote(e.getKey())).append(":").append(Json.num(e.getValue().doubleValue()));
            }
            b.append("},\"top\":[");
            List<ReportService.Contributor> top = reportService.topContributors(5);
            for (int i = 0; i < top.size(); i++) {
                if (i > 0) b.append(",");
                ReportService.Contributor c = top.get(i);
                b.append("{\"name\":").append(Json.quote(c.name)).append(",\"calories\":").append(Json.num(c.calories))
                    .append(",\"percent\":").append(Json.num(c.percent)).append("}");
            }
            b.append("],\"distinctFoods\":").append(reportService.distinctFoodCount());
            b.append(",\"runnersUp\":").append(Json.stringArray(new ArrayList<String>(reportService.runnersUp(1, 3))));
            return b.append("}").toString();
        }
    }

    private String weeklyResponse() throws SQLException {
        ReportService.Weekly w = reportService.weekly();
        StringBuilder b = new StringBuilder("{\"days\":").append(Json.historyList(w.days));
        b.append(",\"averageCalories\":").append(Json.num(w.averageCalories));
        b.append(",\"averageProtein\":").append(Json.num(w.averageProtein));
        b.append(",\"daysWithinGoal\":").append(w.daysWithinGoal);
        b.append(",\"distinctDates\":").append(w.distinctDates);
        b.append(",\"highestProteinDay\":").append(w.highestProteinDay == null ? "null" : Json.history(w.highestProteinDay));
        b.append(",\"highestCalorieDay\":").append(w.highestCalorieDay == null ? "null" : Json.history(w.highestCalorieDay));
        return b.append("}").toString();
    }

    private String systemResponse() throws SQLException {
        StringBuilder b = new StringBuilder("{\"threads\":[");
        List<ThreadMonitor.Info> list = ThreadMonitor.snapshot();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) b.append(",");
            ThreadMonitor.Info t = list.get(i);
            b.append("{\"name\":").append(Json.quote(t.name)).append(",\"state\":").append(Json.quote(t.state))
                .append(",\"daemon\":").append(t.daemon).append(",\"priority\":").append(t.priority).append("}");
        }
        b.append("],\"totalThreads\":").append(ThreadMonitor.totalThreads());
        b.append(",\"requestsServed\":").append(executor.getCount());
        b.append(",\"currentThread\":").append(Json.quote(Thread.currentThread().getName()));
        b.append(",\"logger\":{\"produced\":").append(activity.getProduced()).append(",\"consumed\":").append(activity.getConsumed())
            .append(",\"queued\":").append(activity.getQueued()).append(",\"capacity\":").append(activity.getCapacity()).append("}");
        b.append(",\"autoSaver\":{\"intervalSeconds\":").append(autoSaver.getIntervalSeconds())
            .append(",\"runs\":").append(autoSaver.getRuns()).append(",\"lastRun\":").append(Json.quote(autoSaver.getLastRun())).append("}");
        b.append(",\"database\":{\"url\":").append(Json.quote(Database.URL))
            .append(",\"foods\":").append(Database.countRows("foods"))
            .append(",\"favourites\":").append(Database.countRows("favourites"))
            .append(",\"mealEntries\":").append(Database.countRows("meal_entries"))
            .append(",\"savedDays\":").append(Database.countRows("day_history"))
            .append(",\"activity\":").append(Database.countRows("activity_log")).append("}");
        return b.append("}").toString();
    }

    private String raceResponse(ConcurrencyLab.RaceResult r) {
        return "{\"threads\":" + r.threads + ",\"increments\":" + r.increments + ",\"expected\":" + r.expected
            + ",\"unsafe\":{\"value\":" + r.unsafeValue + ",\"ms\":" + r.unsafeMs + "}"
            + ",\"volatile\":{\"value\":" + r.volatileValue + ",\"ms\":" + r.volatileMs + "}"
            + ",\"synchronized\":{\"value\":" + r.syncValue + ",\"ms\":" + r.syncMs + "}}";
    }

    private String statesResponse(ConcurrencyLab.StateReport report) {
        StringBuilder b = new StringBuilder("{\"phases\":[");
        boolean firstPhase = true;
        for (Map.Entry<String, List<String[]>> phase : report.phases.entrySet()) {
            if (!firstPhase) b.append(",");
            firstPhase = false;
            b.append("{\"title\":").append(Json.quote(phase.getKey())).append(",\"rows\":[");
            List<String[]> rows = phase.getValue();
            for (int i = 0; i < rows.size(); i++) {
                String[] r = rows.get(i);
                if (i > 0) b.append(",");
                b.append("{\"name\":").append(Json.quote(r[0])).append(",\"state\":").append(Json.quote(r[1]))
                    .append(",\"daemon\":").append(r[2]).append(",\"priority\":").append(r[3]).append("}");
            }
            b.append("]}");
        }
        b.append("],\"trace\":").append(Json.stringArray(new ArrayList<String>(report.trace))).append("}");
        return b.toString();
    }

    private String importResponse(ImportResult r) {
        return "{\"imported\":" + r.imported + ",\"skipped\":" + r.skipped + ",\"errors\":"
            + Json.stringArray(r.errors) + "}";
    }

    private Map<String, String> parseParams(HttpExchange ex) throws IOException {
        Map<String, String> map = new HashMap<>();
        String raw = ex.getRequestURI().getRawQuery();
        if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
            InputStream in = ex.getRequestBody();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            long total = 0;
            while ((n = in.read(buffer)) != -1) {
                total += n;
                if (total > 600_000) throw new IOException("Request body too large.");
                out.write(buffer,0,n);
            }
            String body = new String(out.toByteArray(), StandardCharsets.UTF_8);
            if (body.length() > 0) raw = body;
        }
        if (raw != null) {
            String[] pairs = raw.split("&");
            for (int i = 0; i < pairs.length; i++) {
                String[] parts = pairs[i].split("=",2);
                String key = URLDecoder.decode(parts[0], "UTF-8");
                String val = parts.length > 1 ? URLDecoder.decode(parts[1], "UTF-8") : "";
                map.put(key,val);
            }
        }
        return map;
    }

    private String value(Map<String, String> map, String key, String fallback) {
        String v = map.get(key);
        return v == null ? fallback : v;
    }

    private void send(HttpExchange ex, int status, String response) throws IOException {
        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type","application/json; charset=UTF-8");
        ex.sendResponseHeaders(status,bytes.length);
        ex.getResponseBody().write(bytes);
        ex.getResponseBody().close();
    }
}
