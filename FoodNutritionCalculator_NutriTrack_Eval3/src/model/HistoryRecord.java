package model;

/** One saved day: totals for the date plus the goal that applied. Mapped from a day_history row. */
public class HistoryRecord implements NutritionInfo {
    private String date;
    private double calories, protein, carbs, fat, fibre, goal;
    private String summary;

    public HistoryRecord(String date, double calories, double protein, double carbs,
                         double fat, double fibre, double goal, String summary) {
        this.date = date;
        this.calories = calories;
        this.protein = protein;
        this.carbs = carbs;
        this.fat = fat;
        this.fibre = fibre;
        this.goal = goal;
        this.summary = summary;
    }

    public String getDate() { return date; }
    public double getCalories() { return calories; }
    public double getProtein() { return protein; }
    public double getCarbs() { return carbs; }
    public double getFat() { return fat; }
    public double getFibre() { return fibre; }
    public double getGoal() { return goal; }
    public String getSummary() { return summary; }
    public boolean isWithinGoal() { return calories <= goal; }
}
