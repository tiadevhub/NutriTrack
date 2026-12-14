package model;

public class DairyFood extends Food {
    public DairyFood(int id, String name, String serving, double calories,
                 double protein, double carbs, double fat, double fibre) {
        super(id, name, serving, calories, protein, carbs, fat, fibre);
    }
    public String getCategory() { return "Dairy"; }
}
