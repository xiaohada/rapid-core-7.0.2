package cn.org.rapid_framework.util.page;

import java.util.Collections;
import java.util.List;

import cn.org.rapid_framework.page.SortInfo;

/**
 * Pagination query object.
 * @author badqiu
 * @author hunhun 
 * @version $Id: PageQuery.java,v 0.1 2010-11-29 badqiu Exp $
 */
public class PageQuery implements java.io.Serializable {
	private static final long serialVersionUID = -8000900575354501298L;

	public static final int DEFAULT_PAGE_SIZE = 10;
	/** Page count */
	private int page;
	/** Page size */
	private int pageSize = DEFAULT_PAGE_SIZE;

	public PageQuery() {
	}

	public PageQuery(int pageSize) {
		this.pageSize = pageSize;
	}

	public PageQuery(PageQuery query) {
		this.page = query.page;
		this.pageSize = query.pageSize;
	}

	public PageQuery(int page, int pageSize) {
		this.page = page;
		this.pageSize = pageSize;
	}

	public int getPage() {
		return page;
	}

	public void setPage(int page) {
		this.page = page;
	}

	public int getPageSize() {
		return pageSize;
	}

	public void setPageSize(int pageSize) {
		this.pageSize = pageSize;
	}

	public String toString() {
		return "page:" + page + ",pageSize:" + pageSize;
	}

}
