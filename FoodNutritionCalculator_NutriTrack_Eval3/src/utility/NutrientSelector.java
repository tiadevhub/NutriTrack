package utility;

/**
 * Custom functional interface (exactly one abstract method) so it can be written as a lambda
 * or a method reference:  NutrientSelector<Food> byProtein = Food::getProtein;
 */
@FunctionalInterface
public interface NutrientSelector<T> {
    double pick(T item);
}
