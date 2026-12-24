package cn.org.rapid_framework.util.concurrent.async;

/**
 * Catches exceptions thrown by IResponder while AsyncToken notifies results.
 * @author badqiu
 *
 */
@SuppressWarnings("all")
public interface UncaughtExceptionHandler {
	
	void uncaughtException(IResponder responder,Throwable e);
	
}