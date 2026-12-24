package cn.org.rapid_framework.page.impl;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.RowMapperResultSetExtractor;

import cn.org.rapid_framework.page.Page;
import cn.org.rapid_framework.page.PageRequest;

/**
 * JDBC pagination information; requires JDK 1.5.
 * @author badqiu
 * @see Page
 */
@Deprecated
public class JdbcScrollPage extends Page //implements Page
{

    /**
     * Builds a JdbcPage and performs pagination over a JDBC ResultSet.
     *
     * @param rs ResultSet; must be scrollable and produced by a statement like the following.
     *                   Statement stmt = conn.createStatement( ResultSet.TYPE_SCROLL_INSENSITIVE, ResultSet.CONCUR_READ_ONLY);
     * @param pageNumber current page number, starting at 1; Integer.MAX_VALUE means the last page.
     * If you do not know the last page number, pass Integer.MAX_VALUE. A page beyond the total also means the last page.
     * In both cases the current page number is reset to the last page.
     * @param pageSize number of items per page
     * @throws SQLException 
     */
    public JdbcScrollPage(ResultSet rs,RowMapper rowMapper,int pageNumber, int pageSize) throws SQLException
    {
    	super(pageNumber,pageSize,moveToLast(rs));
        this.result = extractDataList(rs,rowMapper,pageNumber,pageSize);
    }

    public JdbcScrollPage(ResultSet rs,int totalCount,RowMapper rowMapper,int pageNumber, int pageSize) throws SQLException
    {
    	super(pageNumber,pageSize,totalCount);
        this.result = extractDataList(rs,rowMapper,pageNumber,pageSize);
    }
    
    public JdbcScrollPage(ResultSet rs,int totalCount,RowMapper rowMapper,PageRequest p) throws SQLException{
    	this(rs,totalCount,rowMapper,p.getPageNumber(),p.getPageSize());
    }
    
    public JdbcScrollPage(ResultSet rs,RowMapper rowMapper,PageRequest p) throws SQLException{
    	this(rs,rowMapper,p.getPageNumber(),p.getPageSize());
    }

	private static int moveToLast(ResultSet rs) throws SQLException {
		rs.last();
		return rs.getRow();
	}
    
	private List extractDataList(ResultSet rs, RowMapper rowMapper,int pageNumber, int pageSize) throws SQLException {
		List result = new ArrayList(pageSize);
		if (pageNumber > 1) {
			rs.absolute(((pageNumber - 1) * pageSize));
		}
		int rowNum = 0;
		while (rs.next()) {
			Object row = rowMapper.mapRow(rs, rowNum++);
			result.add(row);
			if(pageSize == (rowNum + 1))
				break;
		}
		return result;
	}
	
}

