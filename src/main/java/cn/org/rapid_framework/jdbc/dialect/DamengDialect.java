package cn.org.rapid_framework.jdbc.dialect;

/**
 * Dameng DM DBMS (达梦). Recent versions accept PostgreSQL/Oracle-style
 * {@code LIMIT count OFFSET offset}; identifier quotes: double-quote.
 * Product name often reported as {@code DM DBMS}.
 */
public class DamengDialect extends PostgreSQLDialect {

	@Override
	public String family() {
		return "dameng";
	}

	@Override
	public String displayName() {
		return "Dameng (LIMIT/OFFSET)";
	}

	@Override
	public String regexpMatch(String columnExpr, String patternExpr) {
		return "REGEXP_LIKE(" + columnExpr + ", " + patternExpr + ")";
	}
}
