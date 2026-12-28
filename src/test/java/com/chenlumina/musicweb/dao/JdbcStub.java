package com.chenlumina.musicweb.dao;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 不引第三方 Mock 库的 JDBC 桩：用 JDK 动态代理把 Connection / PreparedStatement / ResultSet 拦下来，
 * 记录 DAO 发出去的 SQL 与按序号绑定的参数，再按测试预置的行回放结果集。
 * 只在 src/test 里用，验证的是「SQL 长什么样、参数怎么绑、结果怎么映射」。
 */
final class JdbcStub {

    /** 一次 prepareStatement 的现场：SQL + 绑上去的参数（序号 -> 值） */
    static final class Call {
        final String sql;
        final Map<Integer, Object> params = new TreeMap<>();
        final List<Map<Integer, Object>> batch = new ArrayList<>();
        int executeUpdateCalls;
        int executeQueryCalls;
        int addBatchCalls;
        int executeBatchCalls;

        Call(String sql) {
            this.sql = sql;
        }

        /** 按绑定顺序列出参数，断言用 */
        List<Object> paramsInOrder() {
            return new ArrayList<>(params.values());
        }

        Object param(int index) {
            return params.get(index);
        }
    }

    final List<Call> calls = new ArrayList<>();
    /** 结果集：每行一个 LinkedHashMap（列名 -> 值），保持列顺序方便按序号取 */
    final List<Map<String, Object>> rows = new ArrayList<>();
    /** 每次 executeUpdate 依次取；取完了默认回 1 */
    final Deque<Integer> updateCounts = new ArrayDeque<>();
    /** getGeneratedKeys 依次取；取完了默认不返回行 */
    final Deque<Long> generatedKeys = new ArrayDeque<>();
    /** executeBatch 的返回：默认每次 addBatch 返回 1 */
    boolean closed;

    JdbcStub updateCount(int... counts) {
        for (int c : counts) {
            updateCounts.add(c);
        }
        return this;
    }

    JdbcStub generatedKey(long id) {
        generatedKeys.add(id);
        return this;
    }

    JdbcStub row(Object... kv) {
        if (kv.length % 2 != 0) {
            throw new IllegalArgumentException("列名和值要成对");
        }
        Map<String, Object> r = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            r.put((String) kv[i], kv[i + 1]);
        }
        rows.add(r);
        return this;
    }

    Call single() {
        if (calls.size() != 1) {
            throw new AssertionError("期望只有 1 次 SQL，实际 " + calls.size() + " 次：" + sqls());
        }
        return calls.get(0);
    }

    List<String> sqls() {
        List<String> list = new ArrayList<>();
        for (Call c : calls) {
            list.add(c.sql);
        }
        return list;
    }

    /** 一个只认 prepareStatement / close 的 Connection 代理 */
    Connection connection() {
        return (Connection) Proxy.newProxyInstance(
                JdbcStub.class.getClassLoader(), new Class<?>[]{Connection.class}, new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method m, Object[] args) throws Throwable {
                        switch (m.getName()) {
                            case "prepareStatement": {
                                Call call = new Call((String) args[0]);
                                calls.add(call);
                                return statement(call);
                            }
                            case "close":
                                closed = true;
                                return null;
                            case "toString":
                                return "JdbcStubConnection" + calls.size();
                            default:
                                throw new UnsupportedOperationException("桩没实现的 Connection 方法：" + m.getName());
                        }
                    }
                });
    }

    private PreparedStatement statement(final Call call) {
        final Map<Integer, Object> snapshot = call.params;
        return (PreparedStatement) Proxy.newProxyInstance(
                JdbcStub.class.getClassLoader(), new Class<?>[]{PreparedStatement.class}, new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method m, Object[] args) throws Throwable {
                        switch (m.getName()) {
                            case "setLong":
                            case "setInt":
                            case "setString":
                            case "setBoolean":
                            case "setObject":
                                call.params.put((Integer) args[0], args[1]);
                                return null;
                            case "setNull":
                                call.params.put((Integer) args[0], null);
                                return null;
                            case "addBatch":
                                call.addBatchCalls++;
                                call.batch.add(new TreeMap<>(snapshot));
                                return null;
                            case "executeBatch": {
                                call.executeBatchCalls++;
                                int[] counts = new int[call.batch.size()];
                                Arrays.fill(counts, 1);
                                return counts;
                            }
                            case "executeUpdate":
                                call.executeUpdateCalls++;
                                return updateCounts.isEmpty() ? 1 : updateCounts.poll();
                            case "executeQuery":
                                call.executeQueryCalls++;
                                return resultSet(rows);
                            case "getGeneratedKeys": {
                                List<Map<String, Object>> keyRows = new ArrayList<>();
                                if (!generatedKeys.isEmpty()) {
                                    Map<String, Object> kr = new LinkedHashMap<>();
                                    kr.put("GENERATED_KEY", generatedKeys.poll());
                                    keyRows.add(kr);
                                }
                                return resultSet(keyRows);
                            }
                            case "close":
                            case "setFetchSize":
                                return null;
                            case "toString":
                                return call.sql;
                            default:
                                throw new UnsupportedOperationException("桩没实现的 Statement 方法：" + m.getName());
                        }
                    }
                });
    }

    private ResultSet resultSet(final List<Map<String, Object>> data) {
        final List<String> columns = data.isEmpty() ? new ArrayList<>() : new ArrayList<>(data.get(0).keySet());
        return (ResultSet) Proxy.newProxyInstance(
                JdbcStub.class.getClassLoader(), new Class<?>[]{ResultSet.class}, new InvocationHandler() {
                    private int cursor = -1;
                    private boolean lastWasNull;

                    @Override
                    public Object invoke(Object proxy, Method m, Object[] args) throws Throwable {
                        String name = m.getName();
                        if ("next".equals(name)) {
                            cursor++;
                            return cursor < data.size();
                        }
                        if ("close".equals(name)) {
                            return null;
                        }
                        if ("wasNull".equals(name)) {
                            return lastWasNull;
                        }
                        if (name.startsWith("get") && args != null && args.length >= 1) {
                            if (cursor < 0 || cursor >= data.size()) {
                                throw new SQLException("结果集没有当前行，先调用 next()");
                            }
                            Map<String, Object> row = data.get(cursor);
                            String col = args[0] instanceof Integer ? columns.get((Integer) args[0] - 1) : (String) args[0];
                            Object v = row.get(col);
                            lastWasNull = v == null;
                            return convert(v, name, m.getReturnType());
                        }
                        throw new UnsupportedOperationException("桩没实现的 ResultSet 方法：" + name);
                    }
                });
    }

    private Object convert(Object v, String getter, Class<?> returnType) {
        if (v == null) {
            if (returnType == long.class) return 0L;
            if (returnType == int.class) return 0;
            if (returnType == boolean.class) return false;
            return null;
        }
        if ("getLong".equals(getter)) {
            return ((Number) v).longValue();
        }
        if ("getInt".equals(getter)) {
            return ((Number) v).intValue();
        }
        if ("getBoolean".equals(getter)) {
            if (v instanceof Boolean) return v;
            return ((Number) v).intValue() != 0;
        }
        if ("getString".equals(getter)) {
            return String.valueOf(v);
        }
        return v;
    }
}
