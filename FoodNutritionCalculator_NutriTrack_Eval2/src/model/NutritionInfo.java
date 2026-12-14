package model;

public interface NutritionInfo {
    int CALORIES = 0;
    int PROTEIN = 1;
    int CARBS = 2;
    int FAT = 3;
    int FIBRE = 4;

    double getCalories();
    double getProtein();
    double getCarbs();
    double getFat();
    double getFibre();
}
