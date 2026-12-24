package cn.org.rapid_framework.xsql;

/**
 * Runtime exception for the Xsql engine (invalid parameters, unregistered templates/links, sort whitelist rejection, etc.).
 *
 * <p>Extends {@link IllegalArgumentException} so host projects can handle it uniformly as a parameter error (e.g. HTTP 400).
 */
public class XsqlException extends IllegalArgumentException {

	private static final long serialVersionUID = 1L;

	public XsqlException(String message) {
		super(message);
	}

	public XsqlException(String message, Throwable cause) {
		super(message, cause);
	}
}
