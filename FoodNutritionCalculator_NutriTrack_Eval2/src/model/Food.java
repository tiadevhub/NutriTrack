package model;

public abstract class Food implements NutritionInfo, Comparable<Food> {
    private int id;
    private String name;
    private String serving;
    private double calories, protein, carbs, fat, fibre;

    public Food(int id, String name, String serving, double calories,
                double protein, double carbs, double fat, double fibre) {
        this.id = id;
        this.name = name;
        this.serving = serving;
        this.calories = calories;
        this.protein = protein;
        this.carbs = carbs;
        this.fat = fat;
        this.fibre = fibre;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public String getServing() { return serving; }
    public abstract String getCategory();
    public String describe() { return name + " (" + getCategory() + ")"; }

    public double getCalories() { return calories; }
    public double getProtein() { return protein; }
    public double getCarbs() { return carbs; }
    public double getFat() { return fat; }
    public double getFibre() { return fibre; }

    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof Food)) return false;
        Food food = (Food) other;
        return id == food.id;
    }
    public int hashCode() { return Integer.hashCode(id); }

    public int compareTo(Food other) {
        return name.compareToIgnoreCase(other.name);
    }
}
