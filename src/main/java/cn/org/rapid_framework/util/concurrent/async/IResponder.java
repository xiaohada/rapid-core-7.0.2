package cn.org.rapid_framework.util.concurrent.async;

/**
 * Callback interface for AsyncToken results.
 * @see AsyncToken
 * @author badqiu
 */
public interface IResponder<T> {
	
	public void onResult(T result);
	
	public void onFault(Exception fault);
	
}
