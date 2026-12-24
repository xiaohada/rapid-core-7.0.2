package cn.org.rapid_framework.util;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
/**
 * Runnable proxy that adds loop execution and controls such as shutdown(), pause() and resume().
 * 
 * 
 * 
 * <br />
 * Usage example:
 * <pre>
 * LoopRunnable lr = new LoopRunnable(new Runnable() {
 *	public void run() {
 *		System.out.println(new Timestamp(System.currentTimeMillis()));
 *	}
 * });
 * lr.setSleepInterval(100);
 *
 * Thread t = new Thread(lr);
 * t.start();
 * </pre>
 * 
 * @author badqiu
 *
 */
public class LoopRunnable implements Runnable{
	Log log = LogFactory.getLog(LoopRunnable.class);
	Runnable delegate;
	private boolean running = false;
	private boolean paused = false;
	private long sleepInterval = 0;
	
	public LoopRunnable(Runnable delegate) {
		this.delegate = delegate;
	}

	public void shutdown() {
		running = false;
	}
	
	public void pause() {
		paused = true;
	}
	
	public void resume() {
		paused = false;
		synchronized (this) {
			this.notify();
		}
	}
	
	public boolean isRunning() {
		return running;
	}
	
	public boolean isPaused() {
		return paused;
	}
	
	public long getSleepInterval() {
		return sleepInterval;
	}

	public void setSleepInterval(long sleepTimeMillis) {
		this.sleepInterval = sleepTimeMillis;
	}

	public void run() {
		running = true;
		try {
			beforeStart();
			while(running) {
				pausedIfRequired();
				try {
					delegate.run();
				}catch(Exception e) {
					handleIterateFailure(e);
				}
				sleepIfRequired();
			}
		}finally {
			paused = false;
			running = false;
			afterShutdown();
		}
	}
	
	/**
	 * Callback invoked when the thread starts, for initialization.
	 */
	protected void beforeStart() {
	}
	/**
	 * Callback invoked when the thread exits, for resource cleanup.
	 */
	protected void afterShutdown() {
	}

	protected void handleIterateFailure(Exception e) {
		if(log.isWarnEnabled()) {
			log.warn("delegate Runnable occer exception",e);
		}
	}

	private void sleepIfRequired() {
		if(sleepInterval > 0 && running && !paused) {
			try {
				Thread.sleep(sleepInterval);
			} catch (InterruptedException e) {
				//ignore
			}
		}
	}

	private void pausedIfRequired() {
		if(paused && running) {
			synchronized (this) {
				try {
					this.wait();
				} catch (InterruptedException e) {
					//ignore
				}
			}
		}
	}
	
}
