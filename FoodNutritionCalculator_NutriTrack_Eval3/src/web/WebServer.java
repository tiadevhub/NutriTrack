package web;

import com.sun.net.httpserver.HttpServer;
import service.ActivityLogger;
import db.ActivityDao;
import java.io.File;
import java.net.InetSocketAddress;
import service.FileService;
import service.FoodService;
import service.MealService;
import service.ReportService;

public class WebServer {
    public static void start(FoodService foods, MealService meals, ActivityDao activityDao) throws Exception {
        int port = Integer.getInteger("nutri.port", 8080);
        ReportService reports = new ReportService(meals);
        FileService files = new FileService();
        ActivityLogger activity = new ActivityLogger(activityDao);
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api", new ApiHandler(foods, meals, reports, files, activity, activityDao));
        server.createContext("/download", new DownloadHandler(foods, meals, files, activity));
        server.createContext("/", new StaticFileHandler(new File("frontend")));
        server.start();
        activity.log("NutriTrack started on port " + port);
        System.out.println("Food Nutrition Calculator running at http://localhost:" + port);
        System.out.println("Database: " + db.Database.URL);
        System.out.println("Keep this terminal open while using the application.");
    }
}
