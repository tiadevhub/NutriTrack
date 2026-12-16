package model;

import java.util.ArrayList;
import java.util.Iterator;
import exception.InvalidInputException;

public class Meal implements NutritionInfo {
    private String name;
    private ArrayList<MealItem> items = new ArrayList<MealItem>();

    public Meal(String name) { this.name = name; }
    public String getName() { return name; }
    public ArrayList<MealItem> getItems() { return items; }

    public void addFood(Food food, double servings) throws InvalidInputException {
        MealItem existing = findItem(food.getId());
        if (existing != null) {
            if (existing.getServings() + servings > MealItem.MAX_SERVINGS) {
                throw new InvalidInputException(food.getName() + " already has " + existing.getServings() +
                    " serving(s) in " + name + ". The total cannot exceed " + (int) MealItem.MAX_SERVINGS + ".");
            }
            existing.addServings(servings);
        } else {
            items.add(new MealItem(food, servings));
        }
    }

    public MealItem findItem(int foodId) {
        for (int i = 0; i < items.size(); i++) {
            MealItem item = items.get(i);
            if (item.getFood().getId() == foodId) return item;
        }
        return null;
    }

    public void updateServings(int foodId, double servings) throws InvalidInputException {
        MealItem item = findItem(foodId);
        if (item == null) throw new InvalidInputException("Food entry was not found in " + name + ".");
        if (servings < MealItem.MIN_SERVINGS || servings > MealItem.MAX_SERVINGS) {
            throw new InvalidInputException("Servings must be between " + MealItem.MIN_SERVINGS +
                " and " + (int) MealItem.MAX_SERVINGS + ". Use Remove to delete the food.");
        }
        item.setServings(servings);
    }

    public boolean removeFood(int foodId) {
        Iterator<MealItem> it = items.iterator();
        while (it.hasNext()) {
            MealItem item = it.next();
            if (item.getFood().getId() == foodId) {
                it.remove();
                return true;
            }
        }
        return false;
    }

    public void clear() { items.clear(); }

    /** After a custom food is edited, entries must point to the new Food object. */
    public void replaceFood(Food updated) {
        MealItem item = findItem(updated.getId());
        if (item != null) item.setFood(updated);
    }

    public double getCalories() { return total(CALORIES); }
    public double getProtein() { return total(PROTEIN); }
    public double getCarbs() { return total(CARBS); }
    public double getFat() { return total(FAT); }
    public double getFibre() { return total(FIBRE); }

    private double total(int type) {
        double sum = 0;
        for (int i = 0; i < items.size(); i++) {
            MealItem item = items.get(i);
            if (type == CALORIES) sum += item.getCalories();
            else if (type == PROTEIN) sum += item.getProtein();
            else if (type == CARBS) sum += item.getCarbs();
            else if (type == FAT) sum += item.getFat();
            else sum += item.getFibre();
        }
        return sum;
    }
}
