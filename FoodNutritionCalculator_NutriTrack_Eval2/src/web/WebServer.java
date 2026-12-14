package web;

import com.sun.net.httpserver.HttpServer;
import concurrent.ActivityLogger;
import concurrent.AutoSaver;
import concurrent.RequestExecutor;
import db.ActivityDao;
import java.io.File;
import java.net.InetSocketAddress;
import service.FileService;
import service.FoodService;
import service.MealService;
import service.ReportService;

public class WebServer {
    public static void start(FoodService foods, MealService meals, ActivityDao activityDao) throws Exception {
        int port = Integer.getInteger("nutri.port", 8080).intValue();

        ReportService reports = new ReportService(meals);
        FileService files = new FileService();

        // Consumer thread of the producer-consumer pair (daemon)
        ActivityLogger activity = new ActivityLogger(activityDao);
        activity.start();

        // Background daemon thread that saves today's summary
        long seconds = Long.getLong("nutri.autosave.seconds", 60L).longValue();
        AutoSaver saver = new AutoSaver(meals, activity, seconds * 1000);
        saver.start();

        // One thread per request
        RequestExecutor executor = new RequestExecutor();

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.setExecutor(executor);
        server.createContext("/api", new ApiHandler(foods, meals, reports, files, activity, activityDao, saver, executor));
        server.createContext("/download", new DownloadHandler(foods, meals, files, activity));
        server.createContext("/", new StaticFileHandler(new File("frontend")));
        server.start();

        // Shutdown hook = a thread that runs when the JVM exits (Ctrl+C): stop helpers and flush the queue
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            saver.stop();
            activity.stop();
        }, "nutri-shutdown"));

        activity.log("NutriTrack started on port " + port);
        System.out.println("Food Nutrition Calculator running at http://localhost:" + port);
        System.out.println("Database: " + db.Database.URL);
        System.out.println("Keep this terminal open while using the application.");
    }
}
