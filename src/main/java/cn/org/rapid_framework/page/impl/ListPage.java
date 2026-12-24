package cn.org.rapid_framework.page.impl;


import java.util.List;

import cn.org.rapid_framework.page.Page;
import cn.org.rapid_framework.page.PageRequest;

/**
 * Paginates a List.
 * @author badqiu
 * @see BasePage
 */
@Deprecated
public class ListPage extends Page {
    /**
     * Builds a ListPage and performs pagination over List data.
     *
     * @param elements List data source
     * @param pageNumber current page number, starting at 1; Integer.MAX_VALUE means the last page.
     * If you do not know the last page number, pass Integer.MAX_VALUE. A page beyond the total also means the last page.
     * In both cases the current page number is reset to the last page.
     * @param pageSize number of items per page
     */
    public ListPage(List elements, int pageNumber, int pageSize){
    	super(pageNumber,pageSize,elements.size());
    	List subList = ((List)elements).subList(getThisPageFirstElementNumber() - 1, getThisPageLastElementNumber());
    	setResult(subList);
    }

    public ListPage(List elements, PageRequest p){
    	this(elements,p.getPageNumber(),p.getPageSize());
    }
}

