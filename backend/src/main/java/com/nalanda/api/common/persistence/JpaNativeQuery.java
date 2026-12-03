package com.nalanda.api.common.persistence;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.EntityManager;

import org.hibernate.query.NativeQuery;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JpaNativeQuery {

    private final EntityManager entityManager;

    public JpaNativeQuery(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public <T> List<T> query(String sql, NativeRowMapper<T> mapper, Object... parameters) {
        NativeQuery<NativeRow> query = nativeQuery(sql);
        bind(query, parameters);
        List<NativeRow> rows = query.getResultList();
        List<T> results = new ArrayList<>(rows.size());
        for (int index = 0; index < rows.size(); index++) {
            results.add(mapper.map(rows.get(index), index));
        }
        return results;
    }

    @Transactional(readOnly = true)
    public <T> T queryForObject(String sql, Class<T> resultType, Object... parameters) {
        NativeQuery<?> query = entityManager.createNativeQuery(sql).unwrap(NativeQuery.class);
        bind(query, parameters);
        List<?> results = query.getResultList();
        if (results.size() != 1) {
            throw new IllegalStateException("Expected one result, got " + results.size());
        }
        return convert(results.get(0), resultType);
    }

    @Transactional
    public int update(String sql, Object... parameters) {
        var query = entityManager.createNativeQuery(sql);
        bind(query.unwrap(NativeQuery.class), parameters);
        return query.executeUpdate();
    }

    @Transactional
    public void execute(String sql) {
        entityManager.createNativeQuery(sql).executeUpdate();
    }

    @Transactional
    public Long insertAndReturnId(String sql, Object... parameters) {
        update(sql, parameters);
        return queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private NativeQuery<NativeRow> nativeQuery(String sql) {
        @SuppressWarnings("unchecked")
        NativeQuery<NativeRow> query = (NativeQuery<NativeRow>) entityManager.createNativeQuery(sql)
                .unwrap(NativeQuery.class);
        query.setTupleTransformer((values, aliases) -> new NativeRow(values, aliases));
        return query;
    }

    private void bind(NativeQuery<?> query, Object... parameters) {
        for (int index = 0; index < parameters.length; index++) {
            query.setParameter(index + 1, parameters[index]);
        }
    }

    private <T> T convert(Object value, Class<T> resultType) {
        if (value == null) {
            return null;
        }
        if (resultType.isInstance(value)) {
            return resultType.cast(value);
        }
        if (resultType == Timestamp.class) {
            if (value instanceof LocalDateTime dateTime) {
                return resultType.cast(Timestamp.valueOf(dateTime));
            }
            if (value instanceof Instant instant) {
                return resultType.cast(Timestamp.from(instant));
            }
            if (value instanceof java.util.Date date) {
                return resultType.cast(new Timestamp(date.getTime()));
            }
        }
        if (resultType == LocalDate.class && value instanceof java.sql.Date date) {
            return resultType.cast(date.toLocalDate());
        }
        if (value instanceof Number number) {
            Object converted = switch (resultType.getName()) {
                case "java.lang.Long" -> number.longValue();
                case "java.lang.Integer" -> number.intValue();
                case "java.lang.Double" -> number.doubleValue();
                case "java.lang.Float" -> number.floatValue();
                case "java.lang.Short" -> number.shortValue();
                case "java.lang.Byte" -> number.byteValue();
                case "java.math.BigDecimal" -> value instanceof BigInteger integer
                        ? new BigDecimal(integer) : new BigDecimal(value.toString());
                default -> value;
            };
            if (resultType.isInstance(converted)) {
                return resultType.cast(converted);
            }
        }
        if (resultType == Boolean.class && value instanceof Number number) {
            return resultType.cast(number.intValue() != 0);
        }
        throw new IllegalArgumentException("Cannot convert " + value.getClass().getName()
                + " to " + resultType.getName());
    }
}
