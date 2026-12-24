package cn.org.rapid_framework.jdbc.sqlgenerator.metadata;

import java.beans.BeanInfo;
import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;

/** Builds Table metadata from JPA-annotated JavaBeans. */
public class MetadataCreateUtils {

	private static final ConcurrentHashMap<Class<?>, Table> CACHE = new ConcurrentHashMap<>();

	public static Table createTable(Class clazz) {
		return CACHE.computeIfAbsent(clazz, MetadataCreateUtils::buildTable);
	}

	public static void clearCache() {
		CACHE.clear();
	}

	private static Table buildTable(Class clazz) {
		BeanInfo info = getBeanInfo(clazz);
		PropertyDescriptor[] pds = info.getPropertyDescriptors();
		List<Column> columns = new ArrayList<>();
		for (PropertyDescriptor pd : pds) {
			if ("class".equals(pd.getName())) {
				continue;
			}
			Method readMethod = pd.getReadMethod();
			if (readMethod == null || pd.getWriteMethod() == null) {
				continue;
			}
			if (isTransientProperty(clazz, pd, readMethod)) {
				continue;
			}
			Class<?> javaType = readMethod.getReturnType();
			if (!isPersistableJavaType(javaType)) {
				continue;
			}
			boolean isPrimaryKey = isPrimaryKeyColumn(clazz, pd, readMethod);
			String sqlName = getColumnSqlName(clazz, pd, readMethod);
			Column column = new Column(sqlName, pd.getName(), isPrimaryKey);
			column.setJavaType(javaType);
			column.setInsertable(getColumnInsertable(clazz, pd, readMethod));
			column.setUpdatable(getColumnUpdatable(clazz, pd, readMethod));
			column.setUnique(getColumnUnique(clazz, pd, readMethod));
			column.setVersion(hasAnn(clazz, pd, readMethod, Version.class));
			column.setLob(hasAnn(clazz, pd, readMethod, Lob.class) || byte[].class.equals(javaType)
					|| Byte[].class.equals(javaType));
			Enumerated en = findAnn(clazz, pd, readMethod, Enumerated.class);
			if (en != null || javaType.isEnum()) {
				column.setEnumerated(true);
				column.setEnumOrdinal(en != null && en.value() == EnumType.ORDINAL);
			}
			if (column.isVersion()) {
				/* version participates in UPDATE SET; usually inserted as 0/null by DB default */
				column.setInsertable(column.isInsertable() && !isDbGenerated(clazz, pd, readMethod));
			}
			columns.add(column);
		}
		return new Table(getTableName(clazz), columns);
	}

	/** Primitive wrappers, java.*, jakarta.*, enums, byte[] (BLOB). */
	static boolean isPersistableJavaType(Class<?> clazz) {
		if (clazz == null) {
			return false;
		}
		if (clazz.isEnum()) {
			return true;
		}
		if (byte[].class.equals(clazz) || Byte[].class.equals(clazz)) {
			return true;
		}
		if (clazz.isArray()) {
			return false;
		}
		if (clazz.isPrimitive()) {
			return true;
		}
		String n = clazz.getName();
		return n.startsWith("java.") || n.startsWith("javax.") || n.startsWith("jakarta.");
	}

	/** @deprecated use {@link #isPersistableJavaType(Class)} */
	static boolean isNativeJavaType(Class clazz) {
		return isPersistableJavaType(clazz);
	}

	private static boolean isTransientProperty(Class clazz, PropertyDescriptor pd, Method readMethod) {
		if (!isJPAClassAvailable) {
			return false;
		}
		if (readMethod.isAnnotationPresent(Transient.class)) {
			return true;
		}
		Field f = findField(clazz, pd.getName());
		return f != null && f.isAnnotationPresent(Transient.class);
	}

	private static BeanInfo getBeanInfo(Class clazz) {
		try {
			return Introspector.getBeanInfo(clazz);
		} catch (IntrospectionException e) {
			throw new IllegalArgumentException("error: generate Table instance from Class,clazz:" + clazz, e);
		}
	}

	private static boolean isJPAClassAvailable = false;
	static {
		try {
			Class.forName("jakarta.persistence.Table");
			isJPAClassAvailable = true;
		} catch (ClassNotFoundException e) {
			/* optional */
		}
	}

	private static boolean isPrimaryKeyColumn(Class clazz, PropertyDescriptor pd, Method readMethod) {
		return hasAnn(clazz, pd, readMethod, Id.class);
	}

	private static String getColumnSqlName(Class clazz, PropertyDescriptor pd, Method readMethod) {
		jakarta.persistence.Column annColumn = findAnn(clazz, pd, readMethod, jakarta.persistence.Column.class);
		if (annColumn != null && annColumn.name() != null && !annColumn.name().isBlank()) {
			return annColumn.name();
		}
		JoinColumn join = findAnn(clazz, pd, readMethod, JoinColumn.class);
		if (join != null && join.name() != null && !join.name().isBlank()) {
			return join.name();
		}
		return toUnderscoreName(pd.getName());
	}

	private static boolean getColumnInsertable(Class clazz, PropertyDescriptor pd, Method method) {
		boolean insertable = true;
		jakarta.persistence.Column annColumn = findAnn(clazz, pd, method, jakarta.persistence.Column.class);
		if (annColumn != null) {
			insertable = annColumn.insertable();
		}
		JoinColumn join = findAnn(clazz, pd, method, JoinColumn.class);
		if (join != null) {
			insertable = join.insertable();
		}
		if (insertable && isDbGenerated(clazz, pd, method)) {
			insertable = false;
		}
		return insertable;
	}

	private static boolean isDbGenerated(Class clazz, PropertyDescriptor pd, Method method) {
		GeneratedValue gv = findAnn(clazz, pd, method, GeneratedValue.class);
		if (gv == null) {
			return false;
		}
		GenerationType t = gv.strategy();
		return t == GenerationType.IDENTITY || t == GenerationType.AUTO || t == GenerationType.SEQUENCE
				|| t == GenerationType.TABLE || t == GenerationType.UUID;
	}

	private static boolean getColumnUpdatable(Class clazz, PropertyDescriptor pd, Method method) {
		jakarta.persistence.Column annColumn = findAnn(clazz, pd, method, jakarta.persistence.Column.class);
		if (annColumn != null) {
			return annColumn.updatable();
		}
		JoinColumn join = findAnn(clazz, pd, method, JoinColumn.class);
		if (join != null) {
			return join.updatable();
		}
		return true;
	}

	private static boolean getColumnUnique(Class clazz, PropertyDescriptor pd, Method method) {
		jakarta.persistence.Column annColumn = findAnn(clazz, pd, method, jakarta.persistence.Column.class);
		return annColumn != null && annColumn.unique();
	}

	private static <A extends Annotation> boolean hasAnn(Class clazz, PropertyDescriptor pd, Method method,
			Class<A> type) {
		return findAnn(clazz, pd, method, type) != null;
	}

	private static <A extends Annotation> A findAnn(Class clazz, PropertyDescriptor pd, Method method, Class<A> type) {
		if (!isJPAClassAvailable) {
			return null;
		}
		A onMethod = method.getAnnotation(type);
		if (onMethod != null) {
			return onMethod;
		}
		Field f = findField(clazz, pd.getName());
		return f == null ? null : f.getAnnotation(type);
	}

	static Field findField(Class clazz, String propertyName) {
		if (clazz == null || propertyName == null || propertyName.isBlank()) {
			return null;
		}
		for (Class<?> cur = clazz; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
			try {
				return cur.getDeclaredField(propertyName);
			} catch (NoSuchFieldException ignore) {
				/* continue */
			}
		}
		return null;
	}

	private static String getTableName(Class clazz) {
		String tableName = toUnderscoreName(clazz.getSimpleName());
		if (isJPAClassAvailable) {
			jakarta.persistence.Table annTable = (jakarta.persistence.Table) clazz
					.getAnnotation(jakarta.persistence.Table.class);
			if (annTable != null && annTable.name() != null && !annTable.name().isBlank()) {
				tableName = annTable.name();
			}
		}
		return tableName;
	}

	private static String toUnderscoreName(String name) {
		if (name == null) {
			return null;
		}
		String filteredName = name;
		if (filteredName.indexOf('_') >= 0 && filteredName.equals(filteredName.toUpperCase())) {
			filteredName = filteredName.toLowerCase();
		}
		if (filteredName.indexOf('_') == -1 && filteredName.equals(filteredName.toUpperCase())) {
			filteredName = filteredName.toLowerCase();
		}
		StringBuilder result = new StringBuilder();
		if (!filteredName.isEmpty()) {
			result.append(filteredName.substring(0, 1).toLowerCase());
			for (int i = 1; i < filteredName.length(); i++) {
				String preChart = filteredName.substring(i - 1, i);
				String c = filteredName.substring(i, i + 1);
				if ("_".equals(c)) {
					result.append('_');
					continue;
				}
				if ("_".equals(preChart)) {
					result.append(c.toLowerCase());
					continue;
				}
				if (c.matches("\\d")) {
					result.append(c);
				} else if (c.equals(c.toUpperCase())) {
					result.append('_');
					result.append(c.toLowerCase());
				} else {
					result.append(c);
				}
			}
		}
		return result.toString();
	}
}
