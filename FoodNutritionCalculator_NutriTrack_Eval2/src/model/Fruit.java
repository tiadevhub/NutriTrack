package model;

public class Fruit extends Food {
    public Fruit(int id, String name, String serving, double calories,
                 double protein, double carbs, double fat, double fibre) {
        super(id, name, serving, calories, protein, carbs, fat, fibre);
    }
    public String getCategory() { return "Fruits"; }
}
