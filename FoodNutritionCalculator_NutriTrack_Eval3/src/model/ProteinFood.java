package model;

public class ProteinFood extends Food {
    public ProteinFood(int id, String name, String serving, double calories,
                 double protein, double carbs, double fat, double fibre) {
        super(id, name, serving, calories, protein, carbs, fat, fibre);
    }
    public String getCategory() { return "Protein Foods"; }
}
