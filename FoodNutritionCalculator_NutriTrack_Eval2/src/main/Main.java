package main;

import db.ActivityDao;
import db.Database;
import db.FavouriteDao;
import db.FoodDao;
import db.HistoryDao;
import db.MealEntryDao;
import db.SettingsDao;
import service.FoodService;
import service.MealService;
import web.WebServer;

public class Main {
    public static void main(String[] args) {
        Thread.currentThread().setName("main");
        try {
            Database.loadDriver();           // JDBC step 1: load the driver
            Database.createTables();         // JDBC step 2-3: connect and create tables with Statement
            FoodService foodService = new FoodService(new FoodDao(), new FavouriteDao());
            MealService mealService = new MealService(foodService, new MealEntryDao(), new SettingsDao(), new HistoryDao());
            WebServer.start(foodService, mealService, new ActivityDao());
        } catch (Exception e) {
            System.out.println("Could not start the application: " + e.getMessage());
            System.out.println("Check that the driver jar is in the lib folder, the port is free and Java 17 is installed.");
            System.out.println("To use another port, start with -Dnutri.port=8081.");
        }
    }
}
