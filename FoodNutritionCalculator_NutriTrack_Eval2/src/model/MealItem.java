package model;

public class MealItem implements NutritionInfo {

    public static final double MIN_SERVINGS = 0.1;
    public static final double MAX_SERVINGS = 20;

    private Food food;
    private double servings;

    public MealItem(Food food, double servings) {
        this.food = food;
        this.servings = servings;
    }

    public Food getFood() { return food; }
    public void setFood(Food food) { this.food = food; }
    public double getServings() { return servings; }
    public void addServings(double amount) { servings += amount; }

    public void setServings(double newServings) { servings = newServings; }
    public double getCalories() { return food.getCalories() * servings; }
    public double getProtein() { return food.getProtein() * servings; }
    public double getCarbs() { return food.getCarbs() * servings; }
    public double getFat() { return food.getFat() * servings; }
    public double getFibre() { return food.getFibre() * servings; }
}
