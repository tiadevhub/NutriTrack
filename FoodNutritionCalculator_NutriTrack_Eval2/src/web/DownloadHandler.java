package web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import concurrent.ActivityLogger;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import model.Food;
import model.Meal;
import service.FileService;
import service.FoodService;
import service.MealService;

/**
 * CSV downloads:  /download/foods.csv?scope=custom|all   /download/meals.csv   /download/history.csv
 * Each download is written to data/exports with FileWriter, copied to data/backups with byte streams,
 * and then sent to the browser.
 */
public class DownloadHandler implements HttpHandler {
    private final FoodService foods;
    private final MealService meals;
    private final FileService files;
    private final ActivityLogger activity;

    public DownloadHandler(FoodService foods, MealService meals, FileService files, ActivityLogger activity) {
        this.foods = foods;
        this.meals = meals;
        this.files = files;
        this.activity = activity;
    }

    public void handle(HttpExchange ex) throws IOException {
        try {
            if (!"GET".equalsIgnoreCase(ex.getRequestMethod())) {
                text(ex, 405, "Method not allowed");
                return;
            }
            String path = ex.getRequestURI().getPath();
            String query = ex.getRequestURI().getQuery();
            File file;
            if ("/download/foods.csv".equals(path)) {
                boolean all = query != null && query.contains("scope=all");
                List<Food> list = new ArrayList<>();
                for (Food f : foods.getAll()) {
                    if (all || FoodService.isCustomId(f.getId())) list.add(f);
                }
                file = files.exportFoods(list);
            } else if ("/download/meals.csv".equals(path)) {
                synchronized (meals) {
                    file = files.exportMeals(meals.getCurrentDate(), new ArrayList<Meal>(meals.getMeals().values()));
                }
            } else if ("/download/history.csv".equals(path)) {
                file = files.exportHistory(meals.getHistory());
            } else {
                text(ex, 404, "File not found");
                return;
            }
            File copy = files.backup(file);
            byte[] bytes = files.readBytes(file);
            activity.log("Exported " + file.getName() + " (backup: " + copy.getName() + ")");
            ex.getResponseHeaders().set("Content-Type", "text/csv; charset=UTF-8");
            ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + file.getName() + "\"");
            ex.sendResponseHeaders(200, bytes.length);
            ex.getResponseBody().write(bytes);
        } catch (Exception e) {
            e.printStackTrace();
            text(ex, 500, "Export failed");
        } finally {
            ex.close();
        }
    }

    private void text(HttpExchange ex, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
    }
}

//this is practice comment 
