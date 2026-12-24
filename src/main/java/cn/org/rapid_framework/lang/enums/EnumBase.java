package cn.org.rapid_framework.lang.enums;
/**
 * Interface to be implemented by enums.
 * 
 * @author badqiu
 */
public interface EnumBase<K> {

	/** Gets the enum code, normally persisted in the database */
    public K getCode();
    /** Gets the enum description */
    public String getDesc();
    /** Gets the enum name */
    public String name();
    
}
