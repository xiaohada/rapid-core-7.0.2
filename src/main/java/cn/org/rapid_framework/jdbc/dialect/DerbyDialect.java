package cn.org.rapid_framework.jdbc.dialect;

/**
 * Apache Derby 10.5+: {@code OFFSET n ROWS FETCH NEXT m ROWS ONLY}.
 */
public class DerbyDialect extends Dialect {

	@Override
	public boolean supportsLimit() {
		return true;
	}

	@Override
	public boolean supportsLimitOffset() {
		return true;
	}

	@Override
	public String family() {
		return "derby";
	}

	@Override
	public String displayName() {
		return "Derby 10.5+ (OFFSET/FETCH)";
	}

	@Override
	public String getLimitString(String sql, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		requireLimit(offset);
		if (offset > 0) {
			return sql + " OFFSET " + offsetPlaceholder + " ROWS FETCH NEXT " + limitPlaceholder + " ROWS ONLY";
		}
		return sql + " FETCH NEXT " + limitPlaceholder + " ROWS ONLY";
	}
}
