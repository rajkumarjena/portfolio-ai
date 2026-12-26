package com.artech.portfolio.common;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Logger;

/**
 * Workaround for xerial sqlite-jdbc 3.45.1.0: {@code DatabaseMetaData.getColumns}
 * builds one {@code SELECT} per column and joins them with {@code UNION ALL}.
 * SQLite allows at most 500 terms in a compound SELECT ("too many terms in
 * compound SELECT"). Hibernate reads the metadata of every table at startup
 * (ddl-auto=update), so the application fails to start once the database has
 * more than 500 columns between all its tables.
 *
 * <p>This wrapper catches that specific error and repeats the call one table at
 * a time, then joins the rows in memory. Every other call goes straight to the
 * real connection and metadata.</p>
 */
public final class ColumnLimitSafeDataSource implements DataSource {

    private final DataSource delegate;

    public ColumnLimitSafeDataSource(DataSource delegate) {
        this.delegate = delegate;
    }

    @Override
    public Connection getConnection() throws SQLException {
        return wrapConnection(delegate.getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return wrapConnection(delegate.getConnection(username, password));
    }

    @Override
    public PrintWriter getLogWriter() throws SQLException {
        return delegate.getLogWriter();
    }

    @Override
    public void setLogWriter(PrintWriter out) throws SQLException {
        delegate.setLogWriter(out);
    }

    @Override
    public void setLoginTimeout(int seconds) throws SQLException {
        delegate.setLoginTimeout(seconds);
    }

    @Override
    public int getLoginTimeout() throws SQLException {
        return delegate.getLoginTimeout();
    }

    @Override
    public Logger getParentLogger() throws java.sql.SQLFeatureNotSupportedException {
        return delegate.getParentLogger();
    }

    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
        if (iface != null && iface.isInstance(this)) {
            return iface.cast(this);
        }
        return delegate.unwrap(iface);
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) throws SQLException {
        if (iface != null && iface.isInstance(this)) {
            return true;
        }
        return delegate.isWrapperFor(iface);
    }

    // ------------------------------------------------------------ proxy --

    private static Connection wrapConnection(Connection real) {
        return (Connection) Proxy.newProxyInstance(
                ColumnLimitSafeDataSource.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("getMetaData".equals(name)) {
                        return wrapMetaData(real.getMetaData());
                    }
                    if (isWrapperCall(proxy, method, args)) {
                        return wrapperCall(proxy, method, args);
                    }
                    return call(real, method, args);
                });
    }

    private static DatabaseMetaData wrapMetaData(DatabaseMetaData real) {
        return (DatabaseMetaData) Proxy.newProxyInstance(
                ColumnLimitSafeDataSource.class.getClassLoader(),
                new Class<?>[]{DatabaseMetaData.class},
                (proxy, method, args) -> {
                    if ("getColumns".equals(method.getName()) && args != null && args.length == 4) {
                        try {
                            return call(real, method, args);
                        } catch (SQLException e) {
                            if (!isCompoundLimitError(e)) {
                                throw e;
                            }
                            return columnsPerTable(real,
                                    (String) args[0], (String) args[1],
                                    (String) args[2], (String) args[3]);
                        }
                    }
                    if (isWrapperCall(proxy, method, args)) {
                        return wrapperCall(proxy, method, args);
                    }
                    return call(real, method, args);
                });
    }

    private static boolean isWrapperCall(Object proxy, Method method, Object[] args) {
        String name = method.getName();
        if (args == null || args.length != 1 || !(args[0] instanceof Class<?> type)) {
            return false;
        }
        return ("unwrap".equals(name) || "isWrapperFor".equals(name)) && type.isInstance(proxy);
    }

    private static Object wrapperCall(Object proxy, Method method, Object[] args) {
        return "unwrap".equals(method.getName()) ? proxy : Boolean.TRUE;
    }

    private static boolean isCompoundLimitError(SQLException e) {
        String message = e.getMessage();
        return message != null
                && message.toLowerCase(Locale.ROOT).contains("too many terms in compound select");
    }

    /**
     * Same result as getColumns, built from one getColumns call per table. The
     * rows are filtered to the exact table because the table name is passed as
     * a LIKE pattern, where "_" matches any single character.
     */
    private static ResultSet columnsPerTable(DatabaseMetaData meta, String catalog, String schema,
                                             String tablePattern, String columnPattern) throws SQLException {
        List<String> tableNames = new ArrayList<>();
        try (ResultSet tables = meta.getTables(catalog, schema, tablePattern, null)) {
            while (tables.next()) {
                tableNames.add(tables.getString("TABLE_NAME"));
            }
        }
        List<String> labels = new ArrayList<>();
        List<Object[]> rows = new ArrayList<>();
        for (String table : tableNames) {
            try (ResultSet rs = meta.getColumns(catalog, schema, table, columnPattern)) {
                ResultSetMetaData rsMeta = rs.getMetaData();
                if (labels.isEmpty()) {
                    for (int i = 1; i <= rsMeta.getColumnCount(); i++) {
                        labels.add(rsMeta.getColumnLabel(i));
                    }
                }
                int tableIdx = findColumn(labels, "TABLE_NAME");
                while (rs.next()) {
                    Object[] values = new Object[labels.size()];
                    for (int i = 0; i < values.length; i++) {
                        values[i] = rs.getObject(i + 1);
                    }
                    Object rowTable = tableIdx > 0 ? values[tableIdx - 1] : null;
                    if (rowTable == null || table.equalsIgnoreCase(rowTable.toString())) {
                        rows.add(values);
                    }
                }
            }
        }
        return memoryResultSet(labels, rows);
    }

    private static ResultSet memoryResultSet(List<String> labels, List<Object[]> rows) {
        return (ResultSet) Proxy.newProxyInstance(
                ColumnLimitSafeDataSource.class.getClassLoader(),
                new Class<?>[]{ResultSet.class},
                new MemoryResultSetHandler(labels, rows));
    }

    private static Object call(Object target, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw e.getCause();
        }
    }

    /** 1-based column index for a label; -1 when not found. */
    private static int findColumn(List<String> labels, String label) {
        if (label == null) {
            return -1;
        }
        for (int i = 0; i < labels.size(); i++) {
            if (label.equalsIgnoreCase(labels.get(i))) {
                return i + 1;
            }
        }
        return -1;
    }

    private static Object defaultValue(Class<?> type) {
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == short.class) return (short) 0;
        if (type == byte.class) return (byte) 0;
        if (type == double.class) return 0d;
        if (type == float.class) return 0f;
        if (type == boolean.class) return false;
        if (type == char.class) return (char) 0;
        return null;
    }

    private static Object convert(Object value, Class<?> type) {
        if (type == void.class) {
            return null;
        }
        if (value == null) {
            return defaultValue(type);
        }
        if (type == String.class) {
            return value.toString();
        }
        if (type == boolean.class || type == Boolean.class) {
            if (value instanceof Boolean b) {
                return b;
            }
            if (value instanceof Number n) {
                return n.intValue() != 0;
            }
            String s = value.toString().trim();
            return "1".equals(s) || "true".equalsIgnoreCase(s) || "yes".equalsIgnoreCase(s);
        }
        if (type == BigDecimal.class) {
            return value instanceof BigDecimal b ? b : new BigDecimal(value.toString().trim());
        }
        if (type == double.class || type == Double.class) {
            return toNumber(value).doubleValue();
        }
        if (type == float.class || type == Float.class) {
            return toNumber(value).floatValue();
        }
        if (type == long.class || type == Long.class) {
            return toNumber(value).longValue();
        }
        if (type == int.class || type == Integer.class) {
            return toNumber(value).intValue();
        }
        if (type == short.class || type == Short.class) {
            return toNumber(value).shortValue();
        }
        if (type == byte.class || type == Byte.class) {
            return toNumber(value).byteValue();
        }
        if (type.isInstance(value)) {
            return value;
        }
        return value.toString();
    }

    private static Number toNumber(Object value) {
        if (value instanceof Number n) {
            return n;
        }
        try {
            return new BigDecimal(value.toString().trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ------------------------------------------------------- result sets --

    private static final class MemoryResultSetHandler implements InvocationHandler {

        private final List<String> labels;
        private final List<Object[]> rows;
        private final ResultSetMetaData meta;
        private int cursor = -1;
        private boolean closed;
        private boolean lastWasNull;

        MemoryResultSetHandler(List<String> labels, List<Object[]> rows) {
            this.labels = labels;
            this.rows = rows;
            this.meta = (ResultSetMetaData) Proxy.newProxyInstance(
                    ColumnLimitSafeDataSource.class.getClassLoader(),
                    new Class<?>[]{ResultSetMetaData.class},
                    new MetaDataHandler(labels));
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            switch (name) {
                case "next":
                    if (cursor + 1 >= rows.size()) {
                        cursor = rows.size();
                        return false;
                    }
                    cursor++;
                    return true;
                case "close":
                    closed = true;
                    return null;
                case "isClosed":
                    return closed;
                case "wasNull":
                    return lastWasNull;
                case "getRow":
                    return cursor >= 0 && cursor < rows.size() ? cursor + 1 : 0;
                case "getMetaData":
                    return meta;
                case "getType":
                    return ResultSet.TYPE_FORWARD_ONLY;
                case "getConcurrency":
                    return ResultSet.CONCUR_READ_ONLY;
                case "getFetchDirection":
                    return ResultSet.FETCH_FORWARD;
                case "getFetchSize":
                    return 0;
                case "isBeforeFirst":
                    return cursor < 0 && !rows.isEmpty();
                case "isAfterLast":
                    return cursor >= rows.size() && !rows.isEmpty();
                case "isFirst":
                    return cursor == 0 && !rows.isEmpty();
                case "isLast":
                    return cursor == rows.size() - 1 && !rows.isEmpty();
                case "findColumn":
                    return findColumn(labels, String.valueOf(args[0]));
                case "unwrap":
                case "isWrapperFor":
                    if (args != null && args.length == 1 && args[0] instanceof Class<?> type) {
                        if ("isWrapperFor".equals(name)) {
                            return type.isInstance(proxy);
                        }
                        if (type.isInstance(proxy)) {
                            return proxy;
                        }
                    }
                    return name.equals("isWrapperFor") ? Boolean.FALSE : null;
                default:
                    break;
            }
            if (name.startsWith("get") && args != null && args.length >= 1) {
                int index = -1;
                if (args[0] instanceof Integer i) {
                    index = i;
                } else if (args[0] instanceof String label) {
                    index = findColumn(labels, label);
                }
                if (index >= 1) {
                    if (cursor < 0 || cursor >= rows.size()) {
                        throw new SQLException("Result set is not on a row");
                    }
                    Object value = rows.get(cursor)[index - 1];
                    lastWasNull = value == null;
                    if (name.equals("getObject") && args.length == 2 && args[1] instanceof Class<?> type) {
                        return convert(value, type);
                    }
                    return convert(value, method.getReturnType());
                }
            }
            return defaultValue(method.getReturnType());
        }
    }

    private static final class MetaDataHandler implements InvocationHandler {

        private final List<String> labels;

        MetaDataHandler(List<String> labels) {
            this.labels = labels;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            switch (name) {
                case "getColumnCount":
                    return labels.size();
                case "getColumnLabel":
                case "getColumnName": {
                    int i = (Integer) args[0];
                    if (i < 1 || i > labels.size()) {
                        throw new SQLException("Invalid column index " + i);
                    }
                    return labels.get(i - 1);
                }
                case "getColumnType":
                    return Types.VARCHAR;
                case "getColumnTypeName":
                    return "TEXT";
                case "getColumnClassName":
                    return String.class.getName();
                case "isNullable":
                    return ResultSetMetaData.columnNullable;
                case "isCaseSensitive":
                case "isSearchable":
                case "isReadOnly":
                    return true;
                case "isAutoIncrement":
                case "isCurrency":
                case "isSigned":
                case "isWritable":
                case "isDefinitelyWritable":
                    return false;
                case "unwrap":
                case "isWrapperFor":
                    if (args != null && args.length == 1 && args[0] instanceof Class<?> type) {
                        if ("isWrapperFor".equals(name)) {
                            return type.isInstance(proxy);
                        }
                        if (type.isInstance(proxy)) {
                            return proxy;
                        }
                    }
                    return name.equals("isWrapperFor") ? Boolean.FALSE : null;
                default:
                    return defaultValue(method.getReturnType());
            }
        }
    }
}
