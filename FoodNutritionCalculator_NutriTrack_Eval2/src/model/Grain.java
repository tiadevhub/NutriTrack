package model;

public class Grain extends Food {
    public Grain(int id, String name, String serving, double calories,
                 double protein, double carbs, double fat, double fibre) {
        super(id, name, serving, calories, protein, carbs, fat, fibre);
    }
    public String getCategory() { return "Grains"; }
}
