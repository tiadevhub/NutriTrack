package utility;

import java.util.Comparator;
import model.Food;

public class CalorieComparator implements Comparator<Food> {
    public int compare(Food first, Food second) {
        int result = Double.compare(first.getCalories(), second.getCalories());
        if (result != 0) return result;
        return first.getName().compareToIgnoreCase(second.getName());
    }
}
