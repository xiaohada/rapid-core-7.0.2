package cn.org.rapid_framework.xsql;

import cn.org.rapid_framework.jdbc.dialect.Dialect;
import cn.org.rapid_framework.jdbc.dialect.Dialects;
import cn.org.rapid_framework.jdbc.lob.LobBinder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Template-based SQL assembler with '?' bind parameters.
 * Expands /~ ... ~/ blocks and {param} placeholders, applies sort and link whitelists,
 * and emits data plus COUNT SQL with offset/limit.
 */
public final class XSqlBuilder {

    private static final Pattern BLOCK = Pattern.compile("/~(.*?)~/", Pattern.DOTALL);
    private static final Pattern PARAM = Pattern.compile("\\{([A-Za-z0-9_]+)}");
    private static final Pattern PREFIX = Pattern.compile(
            "^(?i)(S|LK|LIKE|LLK|RLK|GT|GTE|LT|LTE|NE|IN|NOTIN|NULL|NOTNULL|BETWEEN|REGEXP)_");
    private static final Pattern SORT_NAME = Pattern.compile("^[A-Za-z][A-Za-z0-9_]*$");
    private static final String LINK_JOIN_MARK = "{LINK_JOINS}";

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 500;
    private static final int MAX_LINK_IDS = 500;

    private XSqlBuilder() {}

    /** Query result: SQL, COUNT SQL, bind arguments, pagination and active links. */
    public record Result(String sql, String countSql, List<Object> args, List<Object> countArgs,
                         int start, int limit, Set<String> links) {}

    /** SQL fragment with its bind arguments. */
    public record Fragment(String sql, List<Object> args) {}

    /** Expands /~ ... ~/ blocks and {param} placeholders in a SQL fragment. */
    public static Fragment expandFragment(String template, Map<String, Object> params) {
        StringBuilder sb = new StringBuilder();
        List<Object> args = new ArrayList<>();
        expand(template, params == null ? Map.of() : new LinkedHashMap<>(params), sb, args);
        return new Fragment(sb.toString(), List.copyOf(args));
    }

    /** Builds data and COUNT SQL. */
    public static Result page(XSqlTemplate tpl, Map<String, Object> filters) {
        return build(tpl, filters, true, Dialects.getDefault());
    }

    public static Result page(XSqlTemplate tpl, Map<String, Object> filters, Dialect dialect) {
        return build(tpl, filters, true, dialect);
    }

    /** Builds data SQL only. */
    public static Result list(XSqlTemplate tpl, Map<String, Object> filters) {
        return build(tpl, filters, false, Dialects.getDefault());
    }

    public static Result list(XSqlTemplate tpl, Map<String, Object> filters, Dialect dialect) {
        return build(tpl, filters, false, dialect);
    }

    /** Assembles data and COUNT SQL from a template and filters. */
    private static Result build(XSqlTemplate tpl, Map<String, Object> raw, boolean withCount, Dialect dialect) {
        Dialect d = dialect == null ? Dialects.getDefault() : dialect;
        return Dialects.callWith(d, () -> buildUnderDialect(tpl, raw, withCount, d));
    }

    private static Result buildUnderDialect(XSqlTemplate tpl, Map<String, Object> raw, boolean withCount, Dialect d) {
        Map<String, Object> f = raw == null ? new LinkedHashMap<>() : new LinkedHashMap<>(raw);

        int start = intVal(pull(f, "start"), 0);
        int limit = intVal(pull(f, "limit"), DEFAULT_LIMIT);
        String orderName = strVal(pull(f, "ordername"));
        String order = strVal(pull(f, "order"));
        if (start < 0) start = 0;
        if (limit <= 0) limit = DEFAULT_LIMIT;
        if (limit > MAX_LIMIT) limit = MAX_LIMIT;

        Set<String> links = new LinkedHashSet<>();
        for (String k : new ArrayList<>(f.keySet())) {
            if (k.toLowerCase(Locale.ROOT).startsWith("link_")) {
                String name = k.substring(5);
                Object v = f.remove(k);
                String canonLink = resolveLinkName(tpl, name);
                if (canonLink == null) {
                    throw new XsqlException("unregistered link query: " + k + "; available: " +
                            tpl.links().keySet().stream().map(x -> "link_" + x).collect(Collectors.joining("、")));
                }
                if (truthy(v)) links.add(canonLink);
            }
        }

        Map<String, Object> cond = new LinkedHashMap<>();
        f.forEach((k, v) -> {
            String canon = resolveFilterKey(tpl, k);
            if (canon != null) cond.put(canon, v);
        });

        String selectColumns = tpl.selectSql() + linkColumns(tpl, links)
                + ",\n       " + baseFieldColumns(tpl);
        String fromSql = injectLinkJoins(tpl, links);

        StringBuilder sb = new StringBuilder();
        List<Object> args = new ArrayList<>();
        expand(fromSql, cond, sb, args);
        String fromExpanded = sb.toString();

        String sql = "SELECT " + selectColumns + "\nFROM " + fromExpanded;
        String orderBy = safeOrderBy(tpl, orderName, order);
        if (!orderBy.isEmpty()) sql = sql + " ORDER BY " + orderBy;
        sql = d.getLimitString(sql, start, limit);

        String countSql = null;
        List<Object> countArgs = List.of();
        if (withCount) {
            StringBuilder cb = new StringBuilder();
            List<Object> ca = new ArrayList<>();
            expand(fromSql, cond, cb, ca);
            countSql = "SELECT COUNT(*) FROM " + cb;
            countArgs = List.copyOf(ca);
        }
        return new Result(sql, countSql, List.copyOf(args), countArgs, start, limit, links);
    }

    /** Appends the six standard base fields to SELECT. */
    private static String baseFieldColumns(XSqlTemplate tpl) {
        return XSqlTemplate.BASE_FIELDS.stream()
                .map(c -> tpl.baseFields().getOrDefault(c, "NULL") + " AS " + c)
                .collect(Collectors.joining(", "));
    }

    /** Injects active JOIN fragments into {LINK_JOINS}. */
    private static String injectLinkJoins(XSqlTemplate tpl, Set<String> links) {
        List<String> joins = new ArrayList<>();
        for (String name : links) {
            XSqlTemplate.Link l = tpl.links().get(name);
            if (l != null && !l.isBatch() && l.joinSql() != null && !l.joinSql().isBlank()) {
                joins.add(l.joinSql());
            }
        }
        String from = tpl.fromSql();
        if (joins.isEmpty()) return from.replace(LINK_JOIN_MARK, "");
        if (!from.contains(LINK_JOIN_MARK)) {
            throw new XsqlException("template " + tpl.key() + " does not declare a {LINK_JOINS} injection point; link queries cannot be enabled");
        }
        return from.replace(LINK_JOIN_MARK, String.join("\n", joins));
    }

    /** Returns SELECT columns contributed by active JOIN links. */
    private static String linkColumns(XSqlTemplate tpl, Set<String> links) {
        StringBuilder sb = new StringBuilder();
        for (String name : links) {
            XSqlTemplate.Link l = tpl.links().get(name);
            if (l != null && !l.isBatch() && l.columns() != null && !l.columns().isBlank()) {
                sb.append(", ").append(l.columns());
            }
        }
        return sb.toString();
    }

    /* ---------- template expansion ---------- */

    private static void expand(String template, Map<String, Object> f, StringBuilder out, List<Object> args) {
        Matcher bm = BLOCK.matcher(template);
        int last = 0;
        while (bm.find()) {
            apply(out, template.substring(last, bm.start()), f, args);
            String block = bm.group(1);
            if (blockSatisfied(block, f)) apply(out, block, f, args);
            last = bm.end();
        }
        apply(out, template.substring(last), f, args);
    }

    /** Checks that all parameters referenced in a block have values. */
    private static boolean blockSatisfied(String block, Map<String, Object> f) {
        Matcher pm = PARAM.matcher(block);
        while (pm.find()) {
            String name = pm.group(1);
            if ("LINK_JOINS".equals(name)) continue;
            Object v = f.get(name);
            if (isSwitch(name)) {
                if (!truthy(v)) return false;
            } else if (isEmptyValue(v)) {
                return false;
            }
        }
        return true;
    }

    /** Appends a segment with bound '?' placeholders. */
    private static void apply(StringBuilder out, String segment, Map<String, Object> f, List<Object> args) {
        Matcher pm = PARAM.matcher(segment);
        int last = 0;
        while (pm.find()) {
            String name = pm.group(1);
            out.append(segment, last, pm.start());
            if (name.equals("LINK_JOINS")) {
            } else if (isSwitch(name)) {
                if (!truthy(f.get(name))) throw new XsqlException("query switch not enabled: " + stripPrefix(name));
            } else {
                Object v = f.get(name);
                if (isEmptyValue(v)) throw new XsqlException("query parameter is empty: " + stripPrefix(name));
                bind(out, args, prefixOf(name), v);
            }
            last = pm.end();
        }
        out.append(segment.substring(last));
    }

    private static void bind(StringBuilder out, List<Object> args, String prefix, Object v) {
        switch (prefix) {
            case "LK", "LIKE" -> {
                args.add("%" + RapidXsqlBuilder.escapeLike(String.valueOf(v)) + "%");
                out.append("? ESCAPE '\\'");
            }
            case "LLK" -> {
                args.add("%" + RapidXsqlBuilder.escapeLike(String.valueOf(v)));
                out.append("? ESCAPE '\\'");
            }
            case "RLK" -> {
                args.add(RapidXsqlBuilder.escapeLike(String.valueOf(v)) + "%");
                out.append("? ESCAPE '\\'");
            }
            case "REGEXP" -> {
                args.add(v);
                out.append('?');
            }
            case "IN", "NOTIN" -> {
                List<Object> list = splitIn(v);
                if (list.isEmpty()) throw new XsqlException("collection query parameter is empty");
                int inLimit = SqlBuildUtils.maxInItems();
                if (inLimit > 0 && list.size() > inLimit) {
                    throw new XsqlException("collection query elements exceed the limit of " + inLimit + " items");
                }
                out.append(list.stream().map(x -> "?").collect(Collectors.joining(",")));
                args.addAll(list);
            }
            case "BETWEEN" -> {
                List<Object> list = splitIn(v);
                if (list.size() != 2) throw new XsqlException("range query requires 2 values (comma separated)");
                out.append("? AND ?");
                args.addAll(list);
            }
            default -> {
                args.add(LobBinder.toBindable(v));
                out.append('?');
            }
        }
    }

    /* ---------- utility methods ---------- */

    /** Matches NULL_ and NOTNULL_ switch keys. */
    private static boolean isSwitch(String name) {
        String p = prefixOf(name);
        return "NULL".equals(p) || "NOTNULL".equals(p);
    }

    private static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() != 0;
        String s = String.valueOf(v).trim().toLowerCase(Locale.ROOT);
        return "1".equals(s) || "true".equals(s) || "yes".equals(s) || "on".equals(s);
    }

    private static String prefixOf(String name) {
        Matcher m = PREFIX.matcher(name);
        return m.find() ? m.group(1).toUpperCase(Locale.ROOT) : "";
    }

    private static String stripPrefix(String name) {
        Matcher m = PREFIX.matcher(name);
        return m.find() ? name.substring(m.end()) : name;
    }

    /** Resolves a filter key against the template whitelist (case-insensitive). */
    private static String resolveFilterKey(XSqlTemplate tpl, String key) {
        if (key == null) return null;
        if (tpl.filters().contains(key)) return key;
        for (String f : tpl.filters()) {
            if (f.equalsIgnoreCase(key)) return f;
        }
        return null;
    }

    /** Resolves a link name against the template links (case-insensitive). */
    private static String resolveLinkName(XSqlTemplate tpl, String name) {
        if (name == null) return null;
        if (tpl.links().containsKey(name)) return name;
        for (String n : tpl.links().keySet()) {
            if (n.equalsIgnoreCase(name)) return n;
        }
        return null;
    }

    /** Parses IN / BETWEEN values from collections, arrays or strings. */
    private static List<Object> splitIn(Object v) {
        if (v instanceof Collection<?> c) return new ArrayList<>(c);
        if (v instanceof Object[] a) return new ArrayList<>(List.of(a));
        String s = String.valueOf(v).trim();
        if (s.startsWith("[") && s.endsWith("]")) {
            String inner = s.substring(1, s.length() - 1).trim();
            List<Object> out = new ArrayList<>();
            if (inner.isEmpty()) return out;
            for (String part : inner.split(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)")) {
                String t = part.trim();
                if (t.length() >= 2 && t.startsWith("\"") && t.endsWith("\"")) t = t.substring(1, t.length() - 1);
                if (!t.isBlank()) out.add(t);
            }
            return out;
        }
        List<Object> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean esc = false;
        for (char ch : s.toCharArray()) {
            if (esc) { cur.append(ch); esc = false; }
            else if (ch == '\\') { esc = true; }
            else if (ch == ',' || ch == '，') { if (!cur.toString().isBlank()) out.add(cur.toString().trim()); cur.setLength(0); }
            else cur.append(ch);
        }
        if (esc) cur.append('\\');
        if (!cur.toString().isBlank()) out.add(cur.toString().trim());
        return out;
    }

    private static boolean isEmptyValue(Object v) {
        if (v == null) return true;
        if (v instanceof String s) return s.isBlank();
        if (v instanceof Collection<?> c) return c.isEmpty();
        if (v instanceof Map<?, ?> m) return m.isEmpty();
        if (v instanceof Object[] a) return a.length == 0;
        return false;
    }

    /** Resolves orderName through the template sort whitelist. */
    private static String safeOrderBy(XSqlTemplate tpl, String orderName, String order) {
        String dir = "desc".equalsIgnoreCase(order) ? "DESC" : "ASC";
        if (orderName == null || orderName.isBlank()) {
            if (tpl.defaultOrderBy().isBlank()) return "";
            String d = tpl.defaultOrderBy().toUpperCase(Locale.ROOT);
            return (d.endsWith(" ASC") || d.endsWith(" DESC"))
                    ? tpl.defaultOrderBy() : tpl.defaultOrderBy() + " " + dir;
        }
        StringBuilder sb = new StringBuilder();
        for (String col : orderName.split(",")) {
            String key = col.trim();
            if (key.isEmpty()) continue;
            if (!SORT_NAME.matcher(key).matches()) throw new XsqlException("invalid sort field: " + key);
            String expr = tpl.sortable().get(key);
            if (expr == null) expr = tpl.sortable().get(humpToLine(key));
            if (expr == null) {
                throw new XsqlException("sort field not in whitelist: " + key + "; available: " +
                        String.join("、", tpl.sortable().keySet()));
            }
            if (sb.length() > 0) sb.append(", ");
            sb.append(expr).append(' ').append(dir);
        }
        return sb.toString();
    }

    private static String humpToLine(String s) {
        return s.replaceAll("([A-Z]+)([A-Z][a-z])", "$1_$2")
                .replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                .toLowerCase(Locale.ROOT);
    }

    private static Object pull(Map<String, Object> f, String key) {
        for (String k : new ArrayList<>(f.keySet())) {
            if (k.equalsIgnoreCase(key)) return f.remove(k);
        }
        return null;
    }

    private static int intVal(Object v, int def) {
        if (v == null) return def;
        if (v instanceof Number n) return n.intValue();
        try { return Integer.parseInt(String.valueOf(v).trim()); } catch (Exception e) { return def; }
    }

    private static String strVal(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    /** Returns the parent key limit for batch child fetches. */
    public static int maxLinkIds() { return MAX_LINK_IDS; }
}
