package service;

import model.*;

/** Creates the right Food subclass for a category name (accepts both "Fruit" and "Fruits" spellings). */
public class FoodFactory {
    public static Food create(int id, String name, String category, String serving,
                              double cal, double protein, double carbs, double fat, double fibre) {
        String c = category == null ? "" : category.toLowerCase();
        if (c.startsWith("fruit")) return new Fruit(id, name, serving, cal, protein, carbs, fat, fibre);
        if (c.startsWith("vegetable")) return new Vegetable(id, name, serving, cal, protein, carbs, fat, fibre);
        if (c.startsWith("grain")) return new Grain(id, name, serving, cal, protein, carbs, fat, fibre);
        if (c.startsWith("dairy")) return new DairyFood(id, name, serving, cal, protein, carbs, fat, fibre);
        return new ProteinFood(id, name, serving, cal, protein, carbs, fat, fibre);
    }

    public static boolean isValidCategory(String category) {
        return "Fruits".equals(category) || "Vegetables".equals(category) || "Grains".equals(category)
            || "Protein Foods".equals(category) || "Dairy".equals(category);
    }
}
