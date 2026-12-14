package service;

import db.HistoryDao;
import db.MealEntryDao;
import db.SettingsDao;
import exception.FoodNotFoundException;
import exception.InvalidGoalException;
import exception.InvalidInputException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import model.*;

/**
 * Today's meals, the calorie goal and the saved-day history.
 * Working copy in collections, permanent copy in the database (write-through on every change).
 * Synchronized methods: request threads and the auto-saver thread share this object safely.
 */
public class MealService {
    private final LinkedHashMap<String, Meal> meals = new LinkedHashMap<>();
    private double calorieGoal = 2000;
    private final MealEntryDao entryDao;
    private final SettingsDao settingsDao;
    private final HistoryDao historyDao;
    private final FoodService foodService;
    private String currentDate = LocalDate.now().toString();

    public MealService(FoodService foodService, MealEntryDao entryDao, SettingsDao settingsDao, HistoryDao historyDao)
            throws SQLException {
        this.foodService = foodService;
        this.entryDao = entryDao;
        this.settingsDao = settingsDao;
        this.historyDao = historyDao;
        meals.put("Breakfast", new Meal("Breakfast"));
        meals.put("Lunch", new Meal("Lunch"));
        meals.put("Dinner", new Meal("Dinner"));
        meals.put("Snacks", new Meal("Snacks"));
        try {
            calorieGoal = Double.parseDouble(settingsDao.get("calorie_goal", "2000"));
        } catch (NumberFormatException e) {
            calorieGoal = 2000;
        }
        loadDay(currentDate);
    }

    private void loadDay(String date) throws SQLException {
        for (MealEntryDao.Row row : entryDao.readDay(date)) {
            Meal meal = meals.get(row.meal);
            if (meal == null) continue;
            try {
                meal.addFood(foodService.findById(row.foodId), row.servings);
            } catch (FoodNotFoundException | InvalidInputException e) {
                // a row that points to a deleted food is ignored
            }
        }
    }

    /** If the calendar day changed while the server kept running, archive yesterday and start a clean day. */
    private void rollDayIfNeeded() throws SQLException {
        String today = LocalDate.now().toString();
        if (today.equals(currentDate)) return;
        if (!allItems().isEmpty()) historyDao.save(buildRecord(currentDate));
        Iterator<Meal> it = meals.values().iterator();
        while (it.hasNext()) it.next().clear();
        currentDate = today;
    }

    public synchronized String getCurrentDate() { return currentDate; }

    // ---------- meal changes (all write-through) ----------
    public synchronized void addFood(String mealName, Food food, double servings)
            throws InvalidInputException, SQLException {
        rollDayIfNeeded();
        Meal meal = requireMeal(mealName);
        meal.addFood(food, servings);
        entryDao.save(currentDate, mealName, food.getId(), meal.findItem(food.getId()).getServings());
    }

    public synchronized void updateServings(String mealName, int foodId, double servings)
            throws InvalidInputException, SQLException {
        rollDayIfNeeded();
        Meal meal = requireMeal(mealName);
        meal.updateServings(foodId, servings);
        entryDao.save(currentDate, mealName, foodId, servings);
    }

    public synchronized boolean removeFood(String mealName, int foodId) throws SQLException {
        rollDayIfNeeded();
        Meal meal = meals.get(mealName);
        if (meal == null || !meal.removeFood(foodId)) return false;
        entryDao.delete(currentDate, mealName, foodId);
        return true;
    }

    public synchronized void clearMeal(String mealName) throws InvalidInputException, SQLException {
        rollDayIfNeeded();
        requireMeal(mealName).clear();
        entryDao.clearMeal(currentDate, mealName);
    }

    private Meal requireMeal(String name) throws InvalidInputException {
        Meal meal = meals.get(name);
        if (meal == null) throw new InvalidInputException("Choose a valid meal.");
        return meal;
    }

    public synchronized int removeFoodEverywhere(int foodId) throws SQLException {
        int removed = 0;
        Iterator<Meal> it = meals.values().iterator();
        while (it.hasNext()) {
            if (it.next().removeFood(foodId)) removed++;
        }
        entryDao.deleteFoodEverywhere(foodId);
        return removed;
    }

    public synchronized void replaceFood(Food updated) {
        Iterator<Meal> it = meals.values().iterator();
        while (it.hasNext()) it.next().replaceFood(updated);
    }

    public synchronized LinkedHashMap<String, Meal> getMeals() { return meals; }

    public synchronized void setGoal(double goal) throws SQLException {
        if (Double.isNaN(goal) || Double.isInfinite(goal) || goal < 500 || goal > 10000)
            throw new InvalidGoalException("Please enter a goal between 500 and 10000 kcal.");
        settingsDao.put("calorie_goal", String.valueOf(goal));
        calorieGoal = goal;
    }
    public synchronized double getGoal() { return calorieGoal; }

    public synchronized double total(int type) {
        double sum = 0;
        Iterator<Meal> it = meals.values().iterator();
        while (it.hasNext()) {
            Meal m = it.next();
            if (type == NutritionInfo.CALORIES) sum += m.getCalories();
            else if (type == NutritionInfo.PROTEIN) sum += m.getProtein();
            else if (type == NutritionInfo.CARBS) sum += m.getCarbs();
            else if (type == NutritionInfo.FAT) sum += m.getFat();
            else sum += m.getFibre();
        }
        return sum;
    }

    /** Every meal entry of today in one list (used by the stream reports). */
    public synchronized ArrayList<MealItem> allItems() {
        ArrayList<MealItem> all = new ArrayList<>();
        Iterator<Meal> it = meals.values().iterator();
        while (it.hasNext()) all.addAll(it.next().getItems());
        return all;
    }

    // ---------- history (saved days) ----------
    private HistoryRecord buildRecord(String date) {
        StringBuilder summary = new StringBuilder();
        Iterator<Meal> it = meals.values().iterator();
        while (it.hasNext()) {
            Meal m = it.next();
            summary.append(m.getName()).append(": ")
                .append(m.getItems().size()).append(" item(s), ")
                .append(Math.round(m.getCalories())).append(" kcal | ");
        }
        summary.append("Total ").append(Math.round(total(NutritionInfo.CALORIES))).append(" kcal");
        return new HistoryRecord(date, total(NutritionInfo.CALORIES), total(NutritionInfo.PROTEIN),
            total(NutritionInfo.CARBS), total(NutritionInfo.FAT), total(NutritionInfo.FIBRE), calorieGoal,
            summary.toString());
    }

    public synchronized void saveDay(String date) throws SQLException {
        rollDayIfNeeded();
        historyDao.save(buildRecord(date));       // UPDATE if the date exists, else INSERT
    }

    private String lastAutoSaved = "";

    /** Called by the auto-saver daemon thread. Returns true only when the day changed since the last auto-save. */
    public synchronized boolean autoSave() throws SQLException {
        rollDayIfNeeded();
        if (allItems().isEmpty()) return false;
        HistoryRecord record = buildRecord(currentDate);
        String fingerprint = record.getDate() + "|" + record.getSummary() + "|" + record.getProtein() + "|"
            + record.getCarbs() + "|" + record.getFat() + "|" + record.getGoal();
        if (fingerprint.equals(lastAutoSaved)) return false;
        historyDao.save(record);
        lastAutoSaved = fingerprint;
        return true;
    }

    /** Used by restore: writes a saved day back (replaces the same date). */
    public synchronized void restoreDay(HistoryRecord record) throws SQLException {
        historyDao.save(record);
    }

    public synchronized ArrayList<HistoryRecord> getHistory() throws SQLException { return historyDao.readAll(); }

    public synchronized boolean deleteHistory(String date) throws SQLException { return historyDao.delete(date); }

    // ---------- status and targets ----------
    public synchronized String goalStatus() {
        double consumed = total(NutritionInfo.CALORIES);
        if (consumed > calorieGoal) return "Goal exceeded";
        if (consumed >= calorieGoal) return "Goal reached";
        return "In progress";
    }

    public synchronized String goalStatusDetail() {
        double consumed = total(NutritionInfo.CALORIES);
        if (consumed == 0) return "Nothing logged yet: " + Math.round(calorieGoal) + " kcal remaining";
        if (consumed > calorieGoal) return "Over goal by " + Math.round(consumed - calorieGoal) + " kcal";
        if (consumed == calorieGoal) return "Goal reached exactly";
        return "Under goal: " + Math.round(calorieGoal - consumed) + " kcal remaining";
    }

    public synchronized double target(int type) {
        if (type == NutritionInfo.CALORIES) return calorieGoal;
        if (type == NutritionInfo.PROTEIN) return calorieGoal * 0.20 / 4;
        if (type == NutritionInfo.CARBS) return calorieGoal * 0.50 / 4;
        if (type == NutritionInfo.FAT) return calorieGoal * 0.30 / 9;
        return calorieGoal / 1000 * 14;
    }

    public synchronized double mealPercent(String mealName) {
        double all = total(NutritionInfo.CALORIES);
        Meal m = meals.get(mealName);
        if (m == null || all <= 0) return 0;
        return m.getCalories() / all * 100;
    }

    public synchronized LinkedHashMap<String, Double> servingsByFood() {
        LinkedHashMap<String, Double> totals = new LinkedHashMap<>();
        for (MealItem item : allItems()) {
            String name = item.getFood().getName();
            Double old = totals.get(name);
            totals.put(name, Double.valueOf(old == null ? item.getServings() : old.doubleValue() + item.getServings()));
        }
        return totals;
    }

    public synchronized String mostConsumedFood() {
        String best = null;
        double bestServings = 0;
        LinkedHashMap<String, Double> totals = servingsByFood();
        Iterator<String> it = totals.keySet().iterator();
        while (it.hasNext()) {
            String name = it.next();
            double s = totals.get(name).doubleValue();
            if (s > bestServings) {
                bestServings = s;
                best = name;
            }
        }
        return best;
    }

    public synchronized Meal highestProteinMeal() {
        Meal best = null;
        double bestProtein = 0;
        Iterator<Meal> it = meals.values().iterator();
        while (it.hasNext()) {
            Meal m = it.next();
            if (m.getProtein() > bestProtein) {
                bestProtein = m.getProtein();
                best = m;
            }
        }
        return best;
    }
}
