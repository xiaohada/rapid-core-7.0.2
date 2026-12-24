package cn.org.rapid_framework.page;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import cn.org.rapid_framework.util.page.PageQuery;
import java.util.Collections;

/**
 * <pre>
 * Pagination information.
 * The first page starts at 1.
 * 
 * Deprecated; use PageList instead.
 * </pre>
 * 
 * @see cn.org.rapid_framework.util.page.PageList
 * @see cn.org.rapid_framework.util.page.Paginator
 * @author badqiu
 */
public class Page<T> implements Serializable, Iterable<T> {

	protected List<T> result;

	protected int pageSize;

	protected int pageNumber;

	protected int totalCount = 0;

	public Page(PageRequest p, int totalCount) {
		this(p.getPageNumber(), p.getPageSize(), totalCount);
	}

	public Page(PageQuery p, int totalCount) {
		this(p.getPage(), p.getPageSize(), totalCount);
	}

	public Page(int pageNumber, int pageSize, int totalCount) {
		this(pageNumber, pageSize, totalCount, new ArrayList(0));
	}

	public Page(int pageNumber, int pageSize, int totalCount, List<T> result) {
		if (pageSize <= 0)
			throw new IllegalArgumentException("[pageSize] must great than zero");
		this.pageSize = pageSize;
		this.pageNumber = PageUtils.computePageNumber(pageNumber, pageSize, totalCount);
		this.totalCount = totalCount;
		setResult(result);
	}

	public void setResult(List<T> elements) {
		if (elements == null)
			throw new IllegalArgumentException("'result' must be not null");
		this.result = elements;
	}

	/**
	 * Data contained in the current page.
	 *
	 * @return data source of the current page
	 */
	public List<T> getResult() {
		return result;
	}

	/**
	 * Whether this is the first page (page 1).
	 *
	 * @return first-page flag
	 */
	public boolean isFirstPage() {
		return getThisPageNumber() == 1;
	}

	/**
	 * Whether this is the last page.
	 *
	 * @return last-page flag
	 */
	public boolean isLastPage() {
		return getThisPageNumber() >= getLastPageNumber();
	}

	/**
	 * Whether there is a next page.
	 *
	 * @return next-page flag
	 */
	public boolean isHasNextPage() {
		return getLastPageNumber() > getThisPageNumber();
	}

	/**
	 * Whether there is a previous page.
	 *
	 * @return previous-page flag
	 */
	public boolean isHasPreviousPage() {
		return getThisPageNumber() > 1;
	}

	/**
	 * Gets the last page number, i.e. the total page count.
	 *
	 * @return last page number
	 */
	public int getLastPageNumber() {
		return PageUtils.computeLastPageNumber(totalCount, pageSize);
	}

	/**
	 * Total number of items; 0 means no data.
	 *
	 * @return total count
	 */
	public int getTotalCount() {
		return totalCount;
	}

	/**
	 * Gets the row number of the first item on the current page.
	 *
	 * @return row number of the first item on the current page
	 */
	public int getThisPageFirstElementNumber() {
		return (getThisPageNumber() - 1) * getPageSize() + 1;
	}

	/**
	 * Gets the row number of the last item on the current page.
	 *
	 * @return row number of the last item on the current page
	 */
	public int getThisPageLastElementNumber() {
		int fullPage = getThisPageFirstElementNumber() + getPageSize() - 1;
		return getTotalCount() < fullPage ? getTotalCount() : fullPage;
	}

	/**
	 * Gets the next page number.
	 *
	 * @return next page number
	 */
	public int getNextPageNumber() {
		return getThisPageNumber() + 1;
	}

	/**
	 * Gets the previous page number.
	 *
	 * @return previous page number
	 */
	public int getPreviousPageNumber() {
		return getThisPageNumber() - 1;
	}

	/**
	 * Number of items displayed per page.
	 *
	 * @return number of items per page
	 */
	public int getPageSize() {
		return pageSize;
	}

	/**
	 * Current page number.
	 *
	 * @return current page number
	 */
	public int getThisPageNumber() {
		return pageNumber;
	}

	/**
	 * Gets page numbers for multi-page navigation.
	 * @return
	 */
	public Integer[] getLinkPageNumbers() {
		return linkPageNumbers(7);
	}

	/**
	 * Gets page numbers for multi-page navigation.
	 * Note: do not name this getLinkPageNumbers(10), because JSP would conflict with getLinkPageNumbers() and throw an exception.
	 * @return
	 */
	public Integer[] linkPageNumbers(int count) {
		return PageUtils.generateLinkPageNumbers(getThisPageNumber(), getLastPageNumber(), count);
	}

	/**
	 * Gets the first record number in the database.
	 * @return
	 */
	public int getFirstResult() {
		return PageUtils.getFirstResult(pageNumber, pageSize);
	}

	public Iterator<T> iterator() {
		return result == null ? Collections.<T>emptyList().iterator() : result.iterator();
	}
}
