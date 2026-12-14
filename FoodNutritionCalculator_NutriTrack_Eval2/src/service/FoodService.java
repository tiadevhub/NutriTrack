package service;

import db.FavouriteDao;
import db.FoodDao;
import exception.FoodNotFoundException;
import exception.InvalidInputException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.PriorityQueue;
import java.util.stream.Collectors;
import model.*;
import utility.CalorieComparator;
import utility.Page;
import utility.ProteinComparator;

/**
 * Food catalogue. The database (JDBC) is the permanent store, the collections below are the fast working copy.
 * Every public method is synchronized: several request threads share this one object, and the intrinsic lock
 * makes each operation atomic and visible to the other threads.
 *
 * Lock order rule (avoids deadlock): MealService lock first, FoodService lock second - never the reverse.
 */
public class FoodService {

    public static final int FIRST_CUSTOM_ID = 100;

    private final ArrayList<Food> foods = new ArrayList<>();
    private final HashMap<Integer, Food> byId = new HashMap<>();
    private final LinkedList<String> recentSearches = new LinkedList<>();
    private final HashSet<Food> favourites = new HashSet<>();
    private final FoodDao foodDao;
    private final FavouriteDao favouriteDao;
    private int nextId = FIRST_CUSTOM_ID;

    public FoodService(FoodDao foodDao, FavouriteDao favouriteDao) throws SQLException {
        this.foodDao = foodDao;
        this.favouriteDao = favouriteDao;
        seedIfEmpty();
        ArrayList<Food> stored = foodDao.readAll();               // ResultSet -> Food objects
        for (Food food : stored) {
            foods.add(food);
            byId.put(Integer.valueOf(food.getId()), food);
        }
        for (Integer id : favouriteDao.readAll()) {
            Food food = byId.get(id);
            if (food != null) favourites.add(food);
        }
        nextId = Math.max(FIRST_CUSTOM_ID, foodDao.maxId() + 1);
    }

    /** First start only: write the 40 predefined foods into the database in one batch. */
    private void seedIfEmpty() throws SQLException {
        if (!foodDao.readAll().isEmpty()) return;
        ArrayList<Food> seed = new ArrayList<>();
        String[][] data = FoodData.DATA;
        for (int i = 0; i < data.length; i++) {
            seed.add(FoodFactory.create(i + 1, data[i][0], data[i][1], data[i][2],
                Double.parseDouble(data[i][3]), Double.parseDouble(data[i][4]), Double.parseDouble(data[i][5]),
                Double.parseDouble(data[i][6]), Double.parseDouble(data[i][7])));
        }
        foodDao.createAll(seed);
    }

    public synchronized ArrayList<Food> getAll() { return new ArrayList<>(foods); }

    public synchronized Food findById(int id) throws FoodNotFoundException {
        Food food = byId.get(Integer.valueOf(id));
        if (food == null) throw new FoodNotFoundException("Food ID " + id + " was not found.");
        return food;
    }

    // ---------- search (lambdas + streams) ----------
    /** Comparator written as a lambda: most fibre first. */
    private static final Comparator<Food> BY_FIBRE = (a, b) -> {
        int r = Double.compare(b.getFibre(), a.getFibre());
        return r != 0 ? r : a.compareTo(b);
    };
    /** Comparator built from a method reference: least carbohydrate first. */
    private static final Comparator<Food> BY_CARBS = Comparator.comparingDouble(Food::getCarbs).thenComparing(Food::getName);

    public synchronized ArrayList<Food> search(String query, String category, String sort, boolean favouritesOnly) {
        String q = query == null ? "" : query.trim().toLowerCase();
        boolean anyCategory = category == null || category.length() == 0 || category.equalsIgnoreCase("All");

        List<Food> matches = foods.stream()
            .filter(f -> f.getName().toLowerCase().contains(q))
            .filter(f -> anyCategory || f.getCategory().equalsIgnoreCase(category))
            .filter(f -> !favouritesOnly || favourites.contains(f))
            .sorted(comparatorFor(sort))
            .collect(Collectors.toList());

        if (q.length() > 0) rememberSearch(q);
        return new ArrayList<>(matches);
    }

    private Comparator<Food> comparatorFor(String sort) {
        if ("calories".equals(sort)) return new CalorieComparator();
        if ("protein".equals(sort)) return new ProteinComparator();
        if ("fibre".equals(sort)) return BY_FIBRE;
        if ("carbs".equals(sort)) return BY_CARBS;
        return Comparator.naturalOrder();                          // Food implements Comparable<Food>
    }

    /** One page of the search result (Page<Food> is a generic class). */
    public synchronized Page<Food> searchPage(String query, String category, String sort,
                                              boolean favouritesOnly, int page, int size) {
        return Page.of(search(query, category, sort, favouritesOnly), page, size);
    }

    /** Foods that fit into the calories still left, richest in protein first. */
    public synchronized List<Food> fitting(double remainingCalories, int count) {
        return foods.stream()
            .filter(f -> f.getCalories() > 0 && f.getCalories() <= remainingCalories)
            .sorted(new ProteinComparator())
            .limit(count)
            .collect(Collectors.toList());
    }

    // ---------- favourites ----------
    public synchronized void addFavourite(int id) throws FoodNotFoundException, SQLException {
        Food food = findById(id);
        if (favourites.add(food)) favouriteDao.add(id);
    }

    public synchronized boolean removeFavourite(int id) throws SQLException {
        Food food = byId.get(Integer.valueOf(id));
        boolean removed = food != null && favourites.remove(food);
        if (removed) favouriteDao.remove(id);
        return removed;
    }

    public synchronized boolean isFavourite(Food food) { return favourites.contains(food); }

    public synchronized ArrayList<Food> getFavourites() {
        ArrayList<Food> result = new ArrayList<>(favourites);
        Collections.sort(result);
        return result;
    }

    private void rememberSearch(String q) {
        recentSearches.remove(q);
        recentSearches.addFirst(q);
        while (recentSearches.size() > 5) recentSearches.removeLast();
    }

    public synchronized ArrayList<Food> getTopProtein(int count) {
        PriorityQueue<Food> queue = new PriorityQueue<>(11, new ProteinComparator());
        queue.addAll(foods);
        ArrayList<Food> result = new ArrayList<>();
        while (!queue.isEmpty() && result.size() < count) result.add(queue.poll());
        return result;
    }

    public synchronized ArrayList<String> getRecentSearches() { return new ArrayList<>(recentSearches); }

    public synchronized boolean nameExists(String name, int ignoreId) {
        return foods.stream().anyMatch(f -> f.getId() != ignoreId && f.getName().equalsIgnoreCase(name));
    }

    // ---------- custom foods: Create / Update / Delete ----------
    public synchronized Food addCustom(String name, String category, String serving, double cal,
                                       double protein, double carbs, double fat, double fibre) throws SQLException {
        int id = nextId;
        Food food = FoodFactory.create(id, name, category, serving, cal, protein, carbs, fat, fibre);
        foodDao.create(food);                 // write to the database first; if it fails nothing changes in memory
        nextId++;
        foods.add(food);
        byId.put(Integer.valueOf(id), food);
        return food;
    }

    public synchronized Food updateCustom(int id, String name, String category, String serving, double cal,
                                          double protein, double carbs, double fat, double fibre)
            throws FoodNotFoundException, InvalidInputException, SQLException {
        Food old = findById(id);
        if (!isCustomId(id)) throw new InvalidInputException("Only custom foods can be edited.");
        Food updated = FoodFactory.create(id, name, category, serving, cal, protein, carbs, fat, fibre);
        if (!foodDao.update(updated)) throw new InvalidInputException("The food could not be updated.");
        foods.set(foods.indexOf(old), updated);
        byId.put(Integer.valueOf(id), updated);
        if (favourites.remove(old)) favourites.add(updated);
        return updated;
    }

    public static boolean isCustomId(int id) { return id >= FIRST_CUSTOM_ID; }

    public synchronized boolean deleteCustom(int id) throws SQLException {
        Food food = byId.get(Integer.valueOf(id));
        if (food == null || !isCustomId(id)) return false;
        if (!foodDao.delete(Integer.valueOf(id))) return false;
        favouriteDao.remove(id);
        byId.remove(Integer.valueOf(id));
        favourites.remove(food);
        return foods.remove(food);
    }

    public synchronized int customCount() {
        return (int) foods.stream().filter(f -> isCustomId(f.getId())).count();
    }
}
