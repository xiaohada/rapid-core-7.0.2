package cn.org.rapid_framework.page;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

import cn.org.rapid_framework.util.page.PageQuery;
import cn.org.rapid_framework.xsql.RapidXsqlBuilder;

/**
 * Pagination request model. New code should use {@link PageQuery}; if this class is still used, sorting must be sanitized against a whitelist.
 *
 * @param <T> filters type
 * @author badqiu
 */
public class PageRequest<T> implements Serializable {

	public static final int DEFAULT_PAGE_SIZE = 10;
	/** Maximum page size. */
	public static final int MAX_PAGE_SIZE = 500;

	@Deprecated
	private T filters;
	/** Page numbers start at 1. */
	private int pageNumber;
	private int pageSize = DEFAULT_PAGE_SIZE;
	private String sortColumns;

	public PageRequest() {
	}

	@Deprecated
	public PageRequest(T filters) {
		setFilters(filters);
	}

	public PageRequest(int pageNumber, int pageSize) {
		this(pageNumber, pageSize, (T) null);
	}

	@Deprecated
	public PageRequest(int pageNumber, int pageSize, T filters) {
		this(pageNumber, pageSize, filters, null);
	}

	public PageRequest(int pageNumber, int pageSize, String sortColumns) {
		this(pageNumber, pageSize, null, sortColumns);
	}

	@Deprecated
	public PageRequest(int pageNumber, int pageSize, T filters, String sortColumns) {
		this.pageNumber = pageNumber;
		setPageSize(pageSize);
		setFilters(filters);
		setSortColumns(sortColumns);
	}

	@Deprecated
	public T getFilters() {
		return filters;
	}

	@Deprecated
	public void setFilters(T filters) {
		this.filters = filters;
	}

	public int getPageNumber() {
		return pageNumber;
	}

	public void setPageNumber(int pageNumber) {
		this.pageNumber = pageNumber;
	}

	public int getPageSize() {
		return pageSize;
	}

	public void setPageSize(int pageSize) {
		if (pageSize <= 0) {
			this.pageSize = DEFAULT_PAGE_SIZE;
		} else if (pageSize > MAX_PAGE_SIZE) {
			this.pageSize = MAX_PAGE_SIZE;
		} else {
			this.pageSize = pageSize;
		}
	}

	public String getSortColumns() {
		return sortColumns;
	}

	/**
	 * Sort columns, comma separated, e.g. {@code username desc,age asc}.
	 * Sanitized by {@link RapidXsqlBuilder#sanitizeSort}; invalid fragments are dropped.
	 */
	public void setSortColumns(String sortColumns) {
		if (sortColumns != null && sortColumns.length() > 200) {
			throw new IllegalArgumentException("sortColumns.length() <= 200 must be true");
		}
		String safe = RapidXsqlBuilder.sanitizeSort(sortColumns);
		this.sortColumns = safe.isEmpty() ? null : safe;
	}

	public List<SortInfo> getSortInfos() {
		return Collections.unmodifiableList(SortInfo.parseSortColumns(sortColumns));
	}
}
