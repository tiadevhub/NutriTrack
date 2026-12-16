package web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import service.ActivityLogger;
import db.ActivityDao;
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
    private final WellnessService wellness;

    public ApiHandler(FoodService fs, MealService ms, ReportService rs, FileService files,
                      ActivityLogger activity, ActivityDao activityDao) {
        foodService = fs;
        mealService = ms;
        reportService = rs;
        fileService = files;
        this.activity = activity;
        this.activityDao = activityDao;
        try { this.wellness = new WellnessService(); } catch (SQLException e) { throw new IllegalStateException(e); }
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
            } else if ("/api/wellness".equals(path) && "GET".equals(method)) {
                response = "{\"waterMl\":" + wellness.waterToday() + ",\"allergies\":" + Json.stringArray(new ArrayList<String>(wellness.allergies())) + ",\"shopping\":" + Json.stringArray(new ArrayList<String>(wellness.shopping())) + "}";
            } else if ("/api/water/add".equals(path) && "POST".equals(method)) {
                int ml = Validator.integer(value(params,"ml",""), "Water amount");
                int total = wellness.addWater(ml);
                response = "{\"waterMl\":" + total + ",\"message\":\"Water intake updated.\"}";
            } else if ("/api/water/reset".equals(path) && "POST".equals(method)) {
                wellness.resetWater();
                response = "{\"waterMl\":0,\"message\":\"Today's water total was reset.\"}";
            } else if ("/api/allergies/check".equals(path) && "GET".equals(method)) {
                Food checked = foodService.findById(Validator.integer(value(params,"id",""), "Food ID"));
                ArrayList<String> matches = new ArrayList<String>();
                String searchable = (checked.getName() + " " + checked.getCategory() + " " + checked.getServing()).toLowerCase(Locale.ROOT);
                for (String allergy : wellness.allergies()) if (searchable.contains(allergy.toLowerCase(Locale.ROOT))) matches.add(allergy);
                response = "{\"matches\":" + Json.stringArray(matches) + "}";
            } else if ("/api/allergies/add".equals(path) && "POST".equals(method)) {
                wellness.addAllergy(value(params,"allergy","")); response = "{\"message\":\"Allergy saved.\"}";
            } else if ("/api/allergies/remove".equals(path) && "POST".equals(method)) {
                wellness.removeAllergy(value(params,"allergy","")); response = "{\"message\":\"Allergy removed.\"}";
            } else if ("/api/shopping/add".equals(path) && "POST".equals(method)) {
                wellness.addShopping(value(params,"item","")); response = "{\"message\":\"Shopping item added.\"}";
            } else if ("/api/shopping/remove".equals(path) && "POST".equals(method)) {
                wellness.removeShopping(value(params,"item","")); response = "{\"message\":\"Shopping item removed.\"}";
            } else if ("/api/recipes".equals(path) && "GET".equals(method)) {
                response = recipeResponse(parseShuffle(value(params,"shuffle","0")));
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
        } catch (IllegalArgumentException ex2) {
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
        {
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
        {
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
        {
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

    private int parseShuffle(String raw) {
        try { return Math.abs(Integer.parseInt(raw.trim())) % 1000; } catch (NumberFormatException e) { return 0; }
    }

    private boolean matchesAvoid(Food f, List<String> avoid) {
        String searchable = (f.getName() + " " + f.getCategory() + " " + f.getServing()).toLowerCase(Locale.ROOT);
        for (String a : avoid) if (searchable.contains(a.toLowerCase(Locale.ROOT))) return true;
        return false;
    }

    private List<Food> safeFoods(String category, String sort, List<String> avoid) {
        List<Food> out = new ArrayList<>();
        for (Food f : foodService.search("", category, sort, false)) if (!matchesAvoid(f, avoid)) out.add(f);
        return out;
    }

    /** Builds meal ideas from the real library: protein + grain + vegetable, skipping saved ingredient reminders. */
    private String recipeResponse(int shuffle) throws SQLException {
        List<String> avoid = wellness.allergies();
        List<Food> protein = safeFoods("Protein Foods", "name", avoid);
        List<Food> grains = safeFoods("Grains", "name", avoid);
        List<Food> veg = safeFoods("Vegetables", "name", avoid);
        List<Food> fruit = safeFoods("Fruits", "name", avoid);
        StringBuilder b = new StringBuilder("{\"ideas\":[");
        int count = 0;
        for (int i = 0; i < 4; i++) {
            List<Food> picked = new ArrayList<>();
            if (!protein.isEmpty()) picked.add(protein.get((shuffle + i) % protein.size()));
            if (!grains.isEmpty()) picked.add(grains.get((shuffle + i * 2) % grains.size()));
            if (!veg.isEmpty()) picked.add(veg.get((shuffle + i * 3) % veg.size()));
            if (i % 2 == 1 && !fruit.isEmpty()) picked.add(fruit.get((shuffle + i) % fruit.size()));
            if (picked.size() < 2) continue;
            double kcal = 0, prot = 0, fibre = 0;
            StringBuilder items = new StringBuilder("[");
            for (int k = 0; k < picked.size(); k++) {
                Food f = picked.get(k);
                kcal += f.getCalories(); prot += f.getProtein(); fibre += f.getFibre();
                if (k > 0) items.append(',');
                items.append(Json.quote(f.getName() + " (" + f.getServing() + ")"));
            }
            items.append(']');
            if (count++ > 0) b.append(',');
            b.append("{\"name\":").append(Json.quote("Idea " + count + ": " + picked.get(0).getName() + " plate"))
             .append(",\"items\":").append(items)
             .append(",\"calories\":").append(Json.num(kcal))
             .append(",\"protein\":").append(Json.num(prot))
             .append(",\"fibre\":").append(Json.num(fibre)).append('}');
        }
        return b.append("],\"skipped\":").append(Json.stringArray(new ArrayList<String>(avoid))).append('}').toString();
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
