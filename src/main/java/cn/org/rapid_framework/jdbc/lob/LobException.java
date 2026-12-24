package cn.org.rapid_framework.jdbc.lob;

/** Exception for BLOB / CLOB / JSON read-write errors */
public class LobException extends RuntimeException {
	public LobException(String message) {
		super(message);
	}

	public LobException(String message, Throwable cause) {
		super(message, cause);
	}
}
