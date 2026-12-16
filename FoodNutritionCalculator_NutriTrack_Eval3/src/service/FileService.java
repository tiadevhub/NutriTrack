package service;

import exception.InvalidInputException;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StreamTokenizer;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import model.*;
import utility.Validator;

/**
 * File handling + collections integration.
 *  - export  : collection -> CSV text file         (FileWriter, BufferedWriter, PrintWriter)
 *  - import  : CSV text file -> validated objects  (FileReader, BufferedReader, StreamTokenizer)
 *  - backup  : byte-for-byte copy of a file        (FileInputStream, FileOutputStream)
 * Every stream is opened with try-with-resources so it is closed even when an exception happens.
 */
public class FileService {
    private final File exportDir = new File("data/exports");
    private final File backupDir = new File("data/backups");
    private final File importDir = new File("data/imports");
    public static final int MAX_IMPORT_CHARS = 200_000;
    public static final int MAX_IMPORT_ROWS = 500;
    /** Only these file names can be restored (stops path tricks such as ..\\). */
    private static final String BACKUP_NAME = "(foods|history)-\\d{8}-\\d{6}\\.csv";

    // ---------- export ----------
    public File exportFoods(List<Food> foods) throws IOException {
        File file = prepare(exportDir, "foods.csv");
        try (PrintWriter out = writer(file)) {
            out.println("name,category,serving,calories,protein,carbs,fat,fibre");
            for (Food f : foods) {
                out.println(csv(f.getName()) + "," + csv(f.getCategory()) + "," + csv(f.getServing()) + ","
                    + f.getCalories() + "," + f.getProtein() + "," + f.getCarbs() + "," + f.getFat() + "," + f.getFibre());
            }
        }
        return file;
    }

    public File exportMeals(String date, List<Meal> meals) throws IOException {
        File file = prepare(exportDir, "meals.csv");
        try (PrintWriter out = writer(file)) {
            out.println("date,meal,food,category,servings,calories,protein,carbs,fat,fibre");
            for (Meal meal : meals) {
                for (MealItem item : meal.getItems()) {
                    out.println(date + "," + csv(meal.getName()) + "," + csv(item.getFood().getName()) + ","
                        + csv(item.getFood().getCategory()) + "," + round(item.getServings()) + ","
                        + round(item.getCalories()) + "," + round(item.getProtein()) + "," + round(item.getCarbs()) + ","
                        + round(item.getFat()) + "," + round(item.getFibre()));
                }
            }
        }
        return file;
    }

    public File exportHistory(List<HistoryRecord> days) throws IOException {
        File file = prepare(exportDir, "history.csv");
        try (PrintWriter out = writer(file)) {
            out.println("date,calories,protein,carbs,fat,fibre,goal,summary");
            for (HistoryRecord r : days) {
                out.println(r.getDate() + "," + round(r.getCalories()) + "," + round(r.getProtein()) + ","
                    + round(r.getCarbs()) + "," + round(r.getFat()) + "," + round(r.getFibre()) + "," + round(r.getGoal())
                    + "," + csv(r.getSummary()));
            }
        }
        return file;
    }

    /** Copies the file with byte streams into data/backups with a time stamp in the name. */
    public File backup(File source) throws IOException {
        backupDir.mkdirs();
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        String name = source.getName();
        int dot = name.lastIndexOf('.');
        String copyName = (dot > 0 ? name.substring(0, dot) : name) + "-" + stamp + (dot > 0 ? name.substring(dot) : "");
        File target = new File(backupDir, copyName);
        try (InputStream in = new FileInputStream(source); OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
        }
        return target;
    }

    /** Backup now: custom foods and saved days, each written as a CSV and copied into data/backups. */
    public List<String> createBackup(List<Food> customFoods, List<HistoryRecord> days) throws IOException {
        List<String> names = new ArrayList<>();
        names.add(backup(exportFoods(customFoods)).getName());
        names.add(backup(exportHistory(days)).getName());
        return names;
    }

    /** Backup files that can be restored, newest first. */
    public List<String> listBackups() {
        List<String> names = new ArrayList<>();
        String[] found = backupDir.list();
        if (found != null) {
            for (String name : found) {
                if (name.matches(BACKUP_NAME)) names.add(name);
            }
        }
        Collections.sort(names, Collections.reverseOrder());
        return names;
    }

    /** Restore: foods-*.csv re-creates custom foods, history-*.csv puts saved days back. */
    public ImportResult restore(String name, FoodService foodService, MealService mealService)
            throws IOException, InvalidInputException {
        if (name == null || !name.matches(BACKUP_NAME)) throw new InvalidInputException("Choose a backup from the list.");
        File file = new File(backupDir, name);
        if (!file.isFile()) throw new InvalidInputException("That backup file no longer exists.");
        if (name.startsWith("foods-")) return importFoodsFile(file, foodService);
        return restoreHistoryFile(file, mealService);
    }

    private ImportResult restoreHistoryFile(File file, MealService mealService) throws IOException {
        ImportResult result = new ImportResult();
        try (BufferedReader in = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            String line;
            int lineNumber = 0;
            while ((line = in.readLine()) != null) {
                lineNumber++;
                if (line.trim().length() == 0) continue;
                List<String> f = splitCsv(line);
                if (lineNumber == 1 && f.get(0).equalsIgnoreCase("date")) continue;
                try {
                    if (f.size() != 7 && f.size() != 8) throw new InvalidInputException("expected 7 or 8 columns but found " + f.size() + ".");
                    try {
                        java.time.LocalDate.parse(f.get(0));
                    } catch (java.time.format.DateTimeParseException e) {
                        throw new InvalidInputException("date must use YYYY-MM-DD.");
                    }
                    double[] n = new double[6];
                    for (int i = 0; i < 6; i++) n[i] = Validator.number(f.get(1 + i), "value " + (i + 2));
                    String summary = f.size() == 8 && f.get(7).length() > 0 ? f.get(7) : "Restored from backup";
                    mealService.restoreDay(new HistoryRecord(f.get(0), n[0], n[1], n[2], n[3], n[4], n[5], summary));
                    result.imported++;
                } catch (InvalidInputException | SQLException e) {
                    result.skipped++;
                    result.errors.add("Line " + lineNumber + ": " + e.getMessage());
                }
            }
        }
        return result;
    }

    /** Reads a whole file into a byte array (byte stream) so the web layer can send it. */
    public byte[] readBytes(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            return in.readAllBytes();
        }
    }

    // ---------- import ----------
    public ImportResult importFoods(String csvText, FoodService foodService) throws IOException, InvalidInputException {
        if (csvText == null || csvText.trim().length() == 0) throw new InvalidInputException("The file is empty.");
        if (csvText.length() > MAX_IMPORT_CHARS) throw new InvalidInputException("The file is too large (limit 200 KB).");

        File file = prepare(importDir, "upload.csv");
        try (PrintWriter out = writer(file)) {          // keep a copy of what was uploaded
            out.print(csvText);
        }

        return importFoodsFile(file, foodService);
    }

    /** Reads a CSV file of foods, validates every line and adds the good ones. */
    private ImportResult importFoodsFile(File file, FoodService foodService) throws IOException {
        ImportResult result = new ImportResult();
        HashSet<String> namesInFile = new HashSet<>();
        try (BufferedReader in = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            String line;
            int lineNumber = 0;
            int dataRows = 0;
            while ((line = in.readLine()) != null) {
                lineNumber++;
                if (line.trim().length() == 0) continue;
                List<String> f = splitCsv(line);
                if (lineNumber == 1 && f.get(0).equalsIgnoreCase("name")) continue;   // header row
                dataRows++;
                if (dataRows > MAX_IMPORT_ROWS) {
                    result.errors.add("Stopped at line " + lineNumber + ": at most " + MAX_IMPORT_ROWS + " rows per import.");
                    break;
                }
                try {
                    saveRow(f, foodService, namesInFile);
                    result.imported++;
                } catch (InvalidInputException | SQLException e) {
                    result.skipped++;
                    result.errors.add("Line " + lineNumber + ": " + e.getMessage());
                }
            }
        }
        return result;
    }

    private void saveRow(List<String> f, FoodService foodService, HashSet<String> namesInFile)
            throws InvalidInputException, SQLException {
        if (f.size() != 8) throw new InvalidInputException("expected 8 columns but found " + f.size() + ".");
        String name = f.get(0);
        if (name.length() < 2 || name.length() > 60) throw new InvalidInputException("name must have 2 to 60 characters.");
        String category = normaliseCategory(f.get(1));
        if (category == null) throw new InvalidInputException("unknown category \"" + f.get(1) + "\".");
        String serving = f.get(2).length() == 0 ? "1 serving" : f.get(2);
        if (serving.length() > 40) throw new InvalidInputException("serving must be 40 characters or fewer.");
        double[] n = new double[5];
        String[] labels = {"calories", "protein", "carbs", "fat", "fibre"};
        for (int i = 0; i < 5; i++) {
            n[i] = Validator.number(f.get(3 + i), labels[i]);
            if (n[i] < 0 || n[i] > 10000) throw new InvalidInputException(labels[i] + " must be between 0 and 10000.");
        }
        String key = name.toLowerCase();
        if (namesInFile.contains(key) || foodService.nameExists(name, -1))
            throw new InvalidInputException("\"" + name + "\" already exists.");
        foodService.addCustom(name, category, serving, n[0], n[1], n[2], n[3], n[4]);
        namesInFile.add(key);
    }

    private String normaliseCategory(String text) {
        String c = text.trim().toLowerCase();
        if (c.startsWith("fruit")) return "Fruits";
        if (c.startsWith("vegetable")) return "Vegetables";
        if (c.startsWith("grain")) return "Grains";
        if (c.startsWith("protein")) return "Protein Foods";
        if (c.startsWith("dairy")) return "Dairy";
        return null;
    }

    /**
     * Splits one CSV line with StreamTokenizer: commas separate fields, double quotes protect commas inside a field.
     */
    private List<String> splitCsv(String line) throws IOException {
        StreamTokenizer st = new StreamTokenizer(new StringReader(line));
        st.resetSyntax();                 // forget the default rules (numbers, comments ...)
        st.wordChars(0, 255);             // every character is ordinary text ...
        st.ordinaryChar(',');             // ... except the comma, which separates fields
        st.quoteChar('"');                // "text, with comma" is one token
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int token;
        while ((token = st.nextToken()) != StreamTokenizer.TT_EOF) {
            if (token == ',') {
                fields.add(current.toString().trim());
                current.setLength(0);
            } else if (token == StreamTokenizer.TT_WORD || token == '"') {
                current.append(st.sval);
            } else {
                current.append((char) token);
            }
        }
        fields.add(current.toString().trim());
        return fields;
    }

    // ---------- helpers ----------
    private File prepare(File folder, String name) throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Could not create folder " + folder.getPath());
        return new File(folder, name);
    }

    private PrintWriter writer(File file) throws IOException {
        return new PrintWriter(new BufferedWriter(new FileWriter(file, StandardCharsets.UTF_8)));
    }

    private String csv(String value) {
        if (value.indexOf(',') >= 0 || value.indexOf('"') >= 0)
            return "\"" + value.replace("\"", "\"\"") + "\"";
        return value;
    }

    private String round(double v) {
        return String.valueOf(Math.round(v * 100) / 100.0);
    }
}
