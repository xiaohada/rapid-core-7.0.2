package cn.org.rapid_framework.util.concurrent.async;

import java.util.concurrent.Callable;
import java.util.concurrent.Executor;

/**
 * AsyncToken utilities: runs a task with an executor and stores the result in the returned AsyncToken.
 * @author badqiu
 *
 */
@SuppressWarnings("all")
public class AsyncTokenUtils {
	/**
	 * Runs a Callable through the executor and stores its result in the token.
	 */
	public static void execute(Executor executor,AsyncToken token,final Callable task) {
		executor.execute(new AsyncTokenRunnable(token,task));
	}
	/**
	 * Runs a Runnable through the executor.
	 */
	public static void execute(Executor executor,AsyncToken token,final Runnable task) {
		executor.execute(new AsyncTokenRunnable(token,task));
	}
	
	/**
	 * Runs a Callable through the executor and stores its result in the token.
	 */
	public static AsyncToken execute(Executor executor,AsyncTokenFactory factory,final Callable task) {
		AsyncToken token = factory.newToken();
		executor.execute(new AsyncTokenRunnable(token,task));
		return token;
	}
	/**
	 * Runs a Runnable through the executor.
	 */
	public static AsyncToken execute(Executor executor,AsyncTokenFactory factory,final Runnable task) {
		AsyncToken token = factory.newToken();
		executor.execute(new AsyncTokenRunnable(token,task));
		return token;
	}
	
}
