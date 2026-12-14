package model;

public class Vegetable extends Food {
    public Vegetable(int id, String name, String serving, double calories,
                 double protein, double carbs, double fat, double fibre) {
        super(id, name, serving, calories, protein, carbs, fat, fibre);
    }
    public String getCategory() { return "Vegetables"; }
}
