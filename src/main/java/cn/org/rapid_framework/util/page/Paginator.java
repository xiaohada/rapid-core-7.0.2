package cn.org.rapid_framework.util.page;

/**
 * Paginator: computes page numbers and offsets from page, pageSize and totalItem to render pagination.
 * 
 * @author badqiu
 * @version $Id: Paginator.java,v 0.1 2010-11-29 badqiu Exp $
 */
public class Paginator implements java.io.Serializable {
	private static final long serialVersionUID = 6089482156906595931L;
	
	private static final int DEFAULT_SLIDERS_COUNT = 7;
	
    /** Page size */
    private int               pageSize;
    /** Page count */
    private int               page;
    /** Total record count */
    private int               totalItems;
	
	public Paginator(int page, int pageSize, int totalItems) {
		super();
		this.pageSize = pageSize;
		this.totalItems = totalItems;
		this.page = computePageNo(page);
	}
	
    /**
     * Gets the current page.
     */
	public int getPage() {
		return page;
	}

	public int getPageSize() {
		return pageSize;
	}

    /**
     * Gets the total item count.
     *
     * @return total item count
     */
	public int getTotalItems() {
		return totalItems;
	}

    /**
     * Whether this is the first page (page 1).
     *
     * @return first-page flag
     */
	public boolean isFirstPage() {
		return page <= 1;
	}

    /**
     * Whether this is the last page.
     *
     * @return last-page flag
     */
	public boolean isLastPage() {
		return page >= getTotalPages();
	}
	
	public int getPrePage() {
		if (isHasPrePage()) {
			return page - 1;
		} else {
			return page;
		}
	}
	
	public int getNextPage() {
		if (isHasNextPage()) {
			return page + 1;
		} else {
			return page;
		}
	}
	
    /**
     * Whether a page number is disabled, i.e. out of range or equal to the current page.
     *
     * @param page page number
     *
     * @return boolean whether the page number is disabled
     */
    public boolean isDisabledPage(int page) {
        return ((page < 1) || (page > getTotalPages()) || (page == this.page));
    }
    
    /**
     * Whether there is a previous page.
     *
     * @return previous-page flag
     */
	public boolean isHasPrePage() {
		return (page - 1 >= 1);
	}	
    /**
     * Whether there is a next page.
     *
     * @return next-page flag
     */
	public boolean isHasNextPage() {
		return (page + 1 <= getTotalPages());
	}
	
	/**
	 * Start row for Oracle pagination (1-based).
	 **/
	public int getStartRow() {
		if(getPageSize() <= 0 || totalItems <= 0) return 0;
		return page > 0 ? (page - 1) * getPageSize() + 1 : 0;
	}
	
	/**
     * End row for Oracle pagination (1-based).
     **/
	public int getEndRow() {
	    return page > 0 ? Math.min(pageSize * page, getTotalItems()) : 0; 
	}
	
    /**
     * offset, counting from 0, for MySQL pagination (0-based).
     **/	
	public int getOffset() {
		return page > 0 ? (page - 1) * getPageSize() : 0;
	}
	
	/**
     * limit, for MySQL pagination (0-based).
     **/
    public int getLimit() {
        if (page > 0) {
            return Math.min(pageSize * page, getTotalItems()) - (pageSize * (page - 1));
        } else {
            return 0;
        }
    }
	/**
	 * Gets the total page count.
	 * @return
	 */
	public int getTotalPages() {
		if (totalItems <= 0) {
			return 0;
		}
		if (pageSize <= 0) {
			return 0;
		}

		int count = totalItems / pageSize;
		if (totalItems % pageSize > 0) {
			count++;
		}
		return count;
	}

    protected int computePageNo(int page) {
        return computePageNumber(page,pageSize,totalItems);
    }
    /**
     * Sliding window of page numbers, keeping the current page near the middle.
     * @return
     */
    public Integer[] getSlider() {
    	return slider(DEFAULT_SLIDERS_COUNT);
    }
    /**
     * Sliding window of page numbers, keeping the current page near the middle.
     * Note: do not name this getSlider(1), because JSP would conflict with getSlider() and throw an exception.
     * @return
     */
    public Integer[] slider(int slidersCount) {
    	return generateLinkPageNumbers(getPage(),(int)getTotalPages(), slidersCount);
    }
    
    private static int computeLastPageNumber(int totalItems,int pageSize) {
    	if(pageSize <= 0) return 1;
        int result = (int)(totalItems % pageSize == 0 ? 
                totalItems / pageSize 
                : totalItems / pageSize + 1);
        if(result <= 1)
            result = 1;
        return result;
    }
    
    private static int computePageNumber(int page, int pageSize,int totalItems) {
        if(page <= 1) {
            return 1;
        }
        if (Integer.MAX_VALUE == page
                || page > computeLastPageNumber(totalItems,pageSize)) { //last page
            return computeLastPageNumber(totalItems,pageSize);
        }
        return page;
    }
    
    private static Integer[] generateLinkPageNumbers(int currentPageNumber,int lastPageNumber,int count) {
        int avg = count / 2;
        
        int startPageNumber = currentPageNumber - avg;
        if(startPageNumber <= 0) {
            startPageNumber = 1;
        }
        
        int endPageNumber = startPageNumber + count - 1;
        if(endPageNumber > lastPageNumber) {
            endPageNumber = lastPageNumber;
        }
        
        if(endPageNumber - startPageNumber < count) {
            startPageNumber = endPageNumber - count;
            if(startPageNumber <= 0 ) {
                startPageNumber = 1;
            }
        }
        
        java.util.List<Integer> result = new java.util.ArrayList<Integer>();
        for(int i = startPageNumber; i <= endPageNumber; i++) {
            result.add(new Integer(i));
        }
        return result.toArray(new Integer[result.size()]);
    }
    
    public String toString() {
        return "page:"+page+" pageSize:"+pageSize+" totalItems:"+totalItems;
    }
    
}
