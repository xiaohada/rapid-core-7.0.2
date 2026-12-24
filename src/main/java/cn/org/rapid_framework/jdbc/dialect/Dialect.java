package cn.org.rapid_framework.jdbc.dialect;
/**
 * Similar to the Hibernate Dialect but reduced to pagination only.
 * @author badqiu
 */
public class Dialect {
	
    public boolean supportsLimit(){
    	return false;
    }

    public boolean supportsLimitOffset() {
    	return supportsLimit();
    }
    
    /**
     * Converts SQL into a paginated statement, using the offset/limit values directly as placeholders.</br>
     * Source code: getLimitString(sql,offset,String.valueOf(offset),limit,String.valueOf(limit))
     */
    public String getLimitString(String sql, int offset, int limit) {
    	return getLimitString(sql,offset,Integer.toString(offset),limit,Integer.toString(limit));
    }
    
    /**
     * Converts SQL into a paginated statement by replacing offset and limit with placeholders.
     * <pre>
     * For example, MySQL:
     * dialect.getLimitString("select * from user", 12, ":offset",0,":limit") returns
     * select * from user limit :offset,:limit
     * </pre>
     * @return paginated SQL containing placeholders
     */
    public String getLimitString(String sql, int offset,String offsetPlaceholder, int limit,String limitPlaceholder) {
    	throw new UnsupportedOperationException("paged queries not supported");
    }
    
}
