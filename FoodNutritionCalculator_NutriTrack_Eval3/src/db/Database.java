package db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * JDBC architecture in one class:
 *   Application -> DriverManager -> JDBC driver (jar in lib/) -> database file.
 * The URL, user and password can be changed with -D options, so the same code
 * also works with MySQL, e.g.
 *   -Dnutri.db.url=jdbc:mysql://localhost:3306/nutritrack -Dnutri.db.user=root -Dnutri.db.password=secret
 *   -Dnutri.db.driver=com.mysql.cj.jdbc.Driver
 */
public class Database {
    public static final String URL = System.getProperty("nutri.db.url", "jdbc:h2:./data/nutritrack;DB_CLOSE_DELAY=-1");
    public static final String USER = System.getProperty("nutri.db.user", "sa");
    public static final String PASSWORD = System.getProperty("nutri.db.password", "");
    public static final String DRIVER = System.getProperty("nutri.db.driver", "org.h2.Driver");

    /** Loads the driver class (step 1 of JDBC). Modern drivers also self-register. */
    public static void loadDriver() throws SQLException {
        try {
            Class.forName(DRIVER);
        } catch (ClassNotFoundException e) {
            throw new SQLException("JDBC driver " + DRIVER + " was not found. Put the driver jar in the lib folder "
                + "(RUN.bat downloads H2 automatically) and start with the lib folder on the classpath.", e);
        }
    }

    /** Opens a new connection (step 2). Callers close it with try-with-resources. */
    public static Connection connect() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    /** Creates the tables with plain Statement objects (no parameters needed for DDL). */
    public static void createTables() throws SQLException {
        try (Connection con = connect(); Statement st = con.createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS foods ("
                + "id INT PRIMARY KEY, name VARCHAR(60) NOT NULL, category VARCHAR(30) NOT NULL, "
                + "serving VARCHAR(40) NOT NULL, calories DOUBLE NOT NULL, protein DOUBLE NOT NULL, "
                + "carbs DOUBLE NOT NULL, fat DOUBLE NOT NULL, fibre DOUBLE NOT NULL, is_custom INT NOT NULL)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS favourites (food_id INT PRIMARY KEY)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS meal_entries ("
                + "log_date VARCHAR(10) NOT NULL, meal VARCHAR(20) NOT NULL, food_id INT NOT NULL, "
                + "servings DOUBLE NOT NULL, PRIMARY KEY (log_date, meal, food_id))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS settings ("
                + "setting_key VARCHAR(40) PRIMARY KEY, setting_value VARCHAR(100) NOT NULL)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS day_history ("
                + "log_date VARCHAR(10) PRIMARY KEY, calories DOUBLE NOT NULL, protein DOUBLE NOT NULL, "
                + "carbs DOUBLE NOT NULL, fat DOUBLE NOT NULL, fibre DOUBLE NOT NULL, goal DOUBLE NOT NULL, "
                + "summary VARCHAR(500) NOT NULL)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS water_log (log_date VARCHAR(10) PRIMARY KEY, amount_ml INT NOT NULL)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS user_allergies (allergy VARCHAR(80) PRIMARY KEY)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS shopping_items (id BIGINT PRIMARY KEY, item VARCHAR(100) NOT NULL)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS activity_log ("
                + "id BIGINT PRIMARY KEY, created_at VARCHAR(30) NOT NULL, thread_name VARCHAR(60) NOT NULL, "
                + "message VARCHAR(200) NOT NULL)");
        }
    }

    /** A simple Statement query used on the System tab to show the database is alive. */
    public static int countRows(String table) throws SQLException {
        // table names come from code, never from the user, so a Statement is safe here
        try (Connection con = connect(); Statement st = con.createStatement();
             java.sql.ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + table)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
