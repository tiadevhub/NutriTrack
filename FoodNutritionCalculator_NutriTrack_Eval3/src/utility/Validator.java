package utility;

import exception.InvalidInputException;
import model.MealItem;

public class Validator {

    public static double servings(String value, String label) throws InvalidInputException {
        double number = number(value, label);
        if (number < MealItem.MIN_SERVINGS || number > MealItem.MAX_SERVINGS) {
            throw new InvalidInputException(label + " must be between " + MealItem.MIN_SERVINGS +
                " and " + (int) MealItem.MAX_SERVINGS + ".");
        }
        return number;
    }

    public static double number(String value, String label) throws InvalidInputException {
        if (value == null || !isPlainDecimal(value.trim())) {
            throw new InvalidInputException(label + " must be a valid number.");
        }
        double number;
        try {
            number = Double.parseDouble(value.trim());
        } catch (NumberFormatException ex) {
            throw new InvalidInputException(label + " must be a valid number.");
        }
        if (Double.isNaN(number) || Double.isInfinite(number)) {
            throw new InvalidInputException(label + " must be a valid number.");
        }
        return number;
    }

    private static boolean isPlainDecimal(String text) {
        int start = 0;
        if (text.length() > 0 && (text.charAt(0) == '-' || text.charAt(0) == '+')) start = 1;
        int digits = 0;
        int dots = 0;
        for (int i = start; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9') digits++;
            else if (c == '.') dots++;
            else return false;
        }
        return digits > 0 && dots <= 1;
    }

    public static int integer(String value, String label) throws InvalidInputException {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException | NullPointerException ex) {
            throw new InvalidInputException(label + " must be a whole number.");
        }
    }
}
