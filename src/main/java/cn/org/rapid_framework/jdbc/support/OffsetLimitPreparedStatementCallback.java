package cn.org.rapid_framework.jdbc.support;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ParameterDisposer;
import org.springframework.jdbc.core.PreparedStatementCallback;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.JdbcUtils;
import org.springframework.util.Assert;

/**
 * PreparedStatementCallback for paginated queries: moves the cursor to offset and extracts rows according to limit.
 * Sets PreparedStatement.setMaxRows(limit) before executing the query.
 * 
 * @author badqiu
 *
 */
public class OffsetLimitPreparedStatementCallback  implements PreparedStatementCallback{
	private int offset;
	private int limit;
	private RowMapper rowMapper;
	
	public OffsetLimitPreparedStatementCallback(int offset, int limit,RowMapper rowMapper) {
		Assert.notNull(rowMapper,"'rowMapper' must be not null");
		this.offset = offset;
		this.limit = limit;
		this.rowMapper = rowMapper;
	}

	public Object doInPreparedStatement(PreparedStatement ps)throws SQLException, DataAccessException {
		ps.setMaxRows(limit);
		ResultSet rs = null;
		try {
			rs = ps.executeQuery();
			OffsetLimitResultSetExtractor rse = new OffsetLimitResultSetExtractor(offset,limit,rowMapper);
			return (List)rse.extractData(rs);
		}finally {
			JdbcUtils.closeResultSet(rs);
		}
	}
}
