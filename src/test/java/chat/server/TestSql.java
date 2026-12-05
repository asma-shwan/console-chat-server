package chat.server;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** Small helpers for the tests to look straight into the database. */
public final class TestSql {

    private TestSql() {
    }

    /** The single number a query returns. */
    public static long count(Database db, String sql) throws SQLException {
        synchronized (db) {
            try (Statement st = db.connection().createStatement(); ResultSet rs = st.executeQuery(sql)) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    /** The single text value a query returns. */
    public static String text(Database db, String sql) throws SQLException {
        synchronized (db) {
            try (Statement st = db.connection().createStatement(); ResultSet rs = st.executeQuery(sql)) {
                rs.next();
                return rs.getString(1);
            }
        }
    }

    /** One text per row, built from the given columns joined by a space. */
    public static List<String> rows(Database db, String sql, String... columns) throws SQLException {
        List<String> result = new ArrayList<>();
        synchronized (db) {
            try (Statement st = db.connection().createStatement(); ResultSet rs = st.executeQuery(sql)) {
                while (rs.next()) {
                    List<String> values = new ArrayList<>();
                    for (String column : columns) {
                        values.add(rs.getString(column));
                    }
                    result.add(String.join(" ", values));
                }
            }
        }
        return result;
    }
}
