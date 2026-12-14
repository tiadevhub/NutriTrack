package service;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;
import model.*;
import utility.Stats;

/**
 * Stream-based reporting. Each method is a pipeline:  source -> intermediate operations -> terminal operation.
 * Intermediate operations (filter, map, sorted, distinct, skip, limit) are lazy: nothing runs until the
 * terminal operation (collect, count, sum ...) is called.
 */
public class ReportService {
    public static final String[] CATEGORIES = {"Fruits", "Vegetables", "Grains", "Protein Foods", "Dairy"};

    private final MealService meals;

    public ReportService(MealService meals) {
        this.meals = meals;
    }

    public static class Contributor {
        public final String name;
        public final double calories;
        public final double percent;
        public Contributor(String name, double calories, double percent) {
            this.name = name; this.calories = calories; this.percent = percent;
        }
    }

    public static class Weekly {
        public List<HistoryRecord> days = new ArrayList<>();
        public double averageCalories, averageProtein;
        public long daysWithinGoal;
        public long distinctDates;
        public HistoryRecord highestProteinDay;
        public HistoryRecord highestCalorieDay;
    }

    /** Calories eaten today per food category. filter -> mapToDouble -> sum for each category. */
    public LinkedHashMap<String, Double> caloriesByCategory() {
        List<MealItem> items = meals.allItems();
        LinkedHashMap<String, Double> result = new LinkedHashMap<>();
        for (String category : CATEGORIES) {
            double sum = items.stream()
                .filter(item -> item.getFood().getCategory().equals(category))
                .mapToDouble(MealItem::getCalories)
                .sum();
            result.put(category, Double.valueOf(sum));
        }
        return result;
    }

    /** The foods that gave most calories today: sorted -> limit. */
    public List<Contributor> topContributors(int count) {
        List<MealItem> items = meals.allItems();
        double total = Stats.total(items, MealItem::getCalories);          // generic method + method reference
        LinkedHashMap<String, Double> byName = new LinkedHashMap<>();
        items.forEach(item -> byName.merge(item.getFood().getName(), item.getCalories(), Double::sum));
        return byName.entrySet().stream()
            .sorted((a, b) -> Double.compare(b.getValue().doubleValue(), a.getValue().doubleValue()))
            .limit(count)
            .map(e -> new Contributor(e.getKey(), e.getValue().doubleValue(),
                total > 0 ? e.getValue().doubleValue() / total * 100 : 0))
            .collect(Collectors.toList());
    }

    /** How many different foods were eaten today: map -> distinct -> count. */
    public long distinctFoodCount() {
        return meals.allItems().stream()
            .map(item -> item.getFood().getName())
            .distinct()
            .count();
    }

    /** Runner-up foods (skip the first one): sorted -> skip -> limit. */
    public List<String> runnersUp(int skip, int count) {
        return meals.allItems().stream()
            .sorted(Comparator.comparingDouble(MealItem::getCalories).reversed())
            .map(item -> item.getFood().getName())
            .distinct()
            .skip(skip)
            .limit(count)
            .collect(Collectors.toList());
    }

    /** Insights from the latest 7 saved days. */
    public Weekly weekly() throws SQLException {
        List<HistoryRecord> all = meals.getHistory();
        Weekly w = new Weekly();
        w.days = all.stream()
            .sorted(Comparator.comparing(HistoryRecord::getDate).reversed())   // newest first
            .limit(7)                                                          // keep 7 days
            .sorted(Comparator.comparing(HistoryRecord::getDate))              // oldest first for the chart
            .collect(Collectors.toList());
        if (w.days.isEmpty()) return w;
        w.averageCalories = Stats.total(w.days, HistoryRecord::getCalories) / w.days.size();
        w.averageProtein = Stats.averageProtein(w.days);                       // wildcard generic method
        w.daysWithinGoal = w.days.stream().filter(HistoryRecord::isWithinGoal).count();
        w.distinctDates = w.days.stream().map(HistoryRecord::getDate).distinct().count();
        w.highestProteinDay = w.days.stream()
            .sorted(Comparator.comparingDouble(HistoryRecord::getProtein).reversed()).limit(1)
            .collect(Collectors.toList()).get(0);
        w.highestCalorieDay = w.days.stream()
            .sorted(Comparator.comparingDouble(HistoryRecord::getCalories).reversed()).limit(1)
            .collect(Collectors.toList()).get(0);
        return w;
    }
}
