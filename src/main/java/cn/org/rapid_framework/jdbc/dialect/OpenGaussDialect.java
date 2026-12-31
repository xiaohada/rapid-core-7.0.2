package cn.org.rapid_framework.jdbc.dialect;

/**
 * openGauss (open-source GaussDB lineage). Same SQL surface as {@link GaussDBDialect}.
 */
public class OpenGaussDialect extends GaussDBDialect {

	@Override
	public String family() {
		return "opengauss";
	}

	@Override
	public String displayName() {
		return "openGauss (LIMIT/OFFSET)";
	}
}
