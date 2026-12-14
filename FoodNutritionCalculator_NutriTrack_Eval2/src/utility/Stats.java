package utility;

import java.util.List;
import model.NutritionInfo;

/** Generic helper methods: bounded types, wildcards and lambdas. */
public class Stats {

    /** Sum of any nutrient chosen by a lambda or method reference, e.g. Stats.total(foods, Food::getFibre). */
    public static <T> double total(List<? extends T> items, NutrientSelector<? super T> selector) {
        return items.stream().mapToDouble(item -> selector.pick(item)).sum();
    }

    /** Bounded type parameter: T must implement NutritionInfo (Food, MealItem, Meal, HistoryRecord ...). */
    public static <T extends NutritionInfo> double totalCalories(List<T> items) {
        double sum = 0;
        for (T item : items) sum += item.getCalories();
        return sum;
    }

    /** Wildcard: a list of ANY subtype of NutritionInfo can be passed (read-only use). */
    public static double averageProtein(List<? extends NutritionInfo> items) {
        if (items.isEmpty()) return 0;
        return items.stream().mapToDouble(NutritionInfo::getProtein).sum() / items.size();
    }

    /** Bounded generic method: the largest element according to its natural order (Comparable). */
    public static <T extends Comparable<T>> T maxOf(List<T> items) {
        T best = null;
        for (T item : items) {
            if (best == null || item.compareTo(best) > 0) best = item;
        }
        return best;
    }
}
