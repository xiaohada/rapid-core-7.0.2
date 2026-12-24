package cn.org.rapid_framework.util;

import java.util.UUID;

import org.slf4j.MDC;

/**
 * Utility that prints debugging and tracing information at runtime.
 * 
 * Uses MDC to store traceID; all logs within a trace carry that ID.
 * You can grep all logs of a trace from the log file.
 * 
 * Add %X{traceId} to ConversionPattern in log4j.properties, for example:
 * log4j.appender.stdout.layout.ConversionPattern=%d [%c] %X{traceId}-%m%n
 * 
 * @author calvin
 * @authro badqiu
 */
public class LogTraceUtils {

	public static final String TRACE_ID_KEY = "traceId";

	/**
	 * Starts a trace; returns the existing traceId if present, otherwise generates a UUID and stores it in MDC.
	 * @return traceId
	 */
	public static String beginTrace() {
		String traceId = (String)MDC.get(TRACE_ID_KEY);
		if(traceId == null) {
			traceId = UUID.randomUUID().toString().replace("-","");
			MDC.put(TRACE_ID_KEY, traceId);
		}
		return traceId;
	}

	/**
	 * Ends a trace.
	 * Clears the traceId.
	 */
	public static void endTrace() {
		MDC.remove(TRACE_ID_KEY);
	}
}