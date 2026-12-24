package cn.org.rapid_framework.spring.util;

import java.io.File;
import java.util.Properties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.Ordered;
import org.springframework.core.PriorityOrdered;

/**
 * <p>
 * Sets system properties in System.properties <br/>
 * 
 * Also puts hostname=java.net.InetAddress.getLocalHost().getHostName() into the system properties.
 * </p>
 * 
 * @author badqiu
 * 
 */
public class SystemPropertyInitializingBean implements InitializingBean,PriorityOrdered {

    private static final Logger log = LoggerFactory.getLogger(SystemPropertyInitializingBean.class);

	private Properties systemProperties;
	
	private int order = Ordered.HIGHEST_PRECEDENCE;  

	public void setOrder(int order) {
	  this.order = order;
	}

	public int getOrder() {
	  return this.order;
	}
	
	public void setSystemProperties(Properties systemProperties) {
		this.systemProperties = systemProperties;
	}

	public void afterPropertiesSet() throws Exception {
		System.setProperty("hostname", getHostName());
		if (systemProperties != null) {
			System.getProperties().putAll(systemProperties);
		}
	}

	public String getHostName() {
		try {
			java.net.InetAddress localMachine = java.net.InetAddress
					.getLocalHost();
			return localMachine.getHostName();
		} catch (java.net.UnknownHostException e) {
			return "unknown_hostname";
		}
	}
	
    public static void log4jConfigureAndWatch(File file, long refreshInterval) {
        log.warn("log4j 1.x is no longer supported; configure Log4j2 or Logback instead: {}", file);
    }
}
