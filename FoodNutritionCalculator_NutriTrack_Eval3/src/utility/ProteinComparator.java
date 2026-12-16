package utility;

import java.util.Comparator;
import model.Food;

public class ProteinComparator implements Comparator<Food> {
    public int compare(Food first, Food second) {
        int result = Double.compare(second.getProtein(), first.getProtein());
        if (result != 0) return result;
        return first.getName().compareToIgnoreCase(second.getName());
    }
}
