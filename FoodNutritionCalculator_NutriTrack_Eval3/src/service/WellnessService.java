package service;

import db.Database;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** New personal wellness tools: water log, allergy preferences and shopping list. */
public class WellnessService {
    public WellnessService() throws SQLException {
        try (Connection c=Database.connect(); Statement s=c.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS water_log (log_date VARCHAR(10) PRIMARY KEY, amount_ml INT NOT NULL)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS user_allergies (allergy VARCHAR(80) PRIMARY KEY)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS shopping_items (id BIGINT PRIMARY KEY, item VARCHAR(100) NOT NULL)");
        }
    }
    public int waterToday() throws SQLException {
        try(Connection c=Database.connect(); PreparedStatement p=c.prepareStatement("SELECT amount_ml FROM water_log WHERE log_date=?")) {
            p.setString(1, LocalDate.now().toString()); try(ResultSet r=p.executeQuery()){return r.next()?r.getInt(1):0;}
        }
    }
    public int addWater(int ml) throws SQLException {
        if(ml<1 || ml>2000) throw new IllegalArgumentException("Enter water amount between 1 and 2000 ml.");
        int total=waterToday()+ml;
        try(Connection c=Database.connect()) {
            int changed;
            try(PreparedStatement p=c.prepareStatement("UPDATE water_log SET amount_ml=? WHERE log_date=?")) { p.setInt(1,total); p.setString(2,LocalDate.now().toString()); changed=p.executeUpdate(); }
            if(changed==0) try(PreparedStatement p=c.prepareStatement("INSERT INTO water_log(log_date,amount_ml) VALUES(?,?)")) { p.setString(1,LocalDate.now().toString()); p.setInt(2,total); p.executeUpdate(); }
        }
        return total;
    }
    public void resetWater() throws SQLException {
        try(Connection c=Database.connect(); PreparedStatement p=c.prepareStatement("DELETE FROM water_log WHERE log_date=?")) { p.setString(1, LocalDate.now().toString()); p.executeUpdate(); }
    }
    public List<String> allergies() throws SQLException { List<String> a=new ArrayList<>(); try(Connection c=Database.connect(); Statement s=c.createStatement(); ResultSet r=s.executeQuery("SELECT allergy FROM user_allergies ORDER BY allergy")){while(r.next())a.add(r.getString(1));} return a; }
    public void addAllergy(String value) throws SQLException { String v=clean(value); if(v.isEmpty())throw new IllegalArgumentException("Enter an allergy or ingredient."); try(Connection c=Database.connect()){try(PreparedStatement d=c.prepareStatement("DELETE FROM user_allergies WHERE allergy=?")){d.setString(1,v);d.executeUpdate();}try(PreparedStatement p=c.prepareStatement("INSERT INTO user_allergies(allergy) VALUES(?)")){p.setString(1,v);p.executeUpdate();}} }
    public void removeAllergy(String value) throws SQLException {try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("DELETE FROM user_allergies WHERE allergy=?")){p.setString(1,value);p.executeUpdate();}}
    public List<String> shopping() throws SQLException {List<String> a=new ArrayList<>();try(Connection c=Database.connect();Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT item FROM shopping_items ORDER BY id")){while(r.next())a.add(r.getString(1));}return a;}
    public void addShopping(String value) throws SQLException {String v=clean(value);if(v.isEmpty())throw new IllegalArgumentException("Enter a shopping item.");try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("INSERT INTO shopping_items(id,item) VALUES(?,?)")){p.setLong(1,System.currentTimeMillis());p.setString(2,v);p.executeUpdate();}}
    public void removeShopping(String value) throws SQLException {try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("DELETE FROM shopping_items WHERE id=(SELECT MIN(id) FROM shopping_items WHERE item=?)")){p.setString(1,value);p.executeUpdate();}}
    private String clean(String s){return s==null?"":s.trim().replaceAll("\\s+"," ");}
}
