
package com.comviva.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@ApplicationScoped
public class PreProvRequestIdGenerator {

    private final EntityManager entityManager;

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd");

    @Inject
    public PreProvRequestIdGenerator(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional
    public String generateRequestId() {

        LocalDate today = LocalDate.now();

        entityManager.createNativeQuery("""
                INSERT INTO CIN_M_PREPROV_SEQ (SEQ_DATE, LAST_NO)
                VALUES (?1, 1)
                ON DUPLICATE KEY UPDATE LAST_NO = LAST_NO + 1
                """)
                .setParameter(1, today)
                .executeUpdate();

        Number result = (Number) entityManager
                .createNativeQuery("""
                        SELECT LAST_NO
                        FROM CIN_M_PREPROV_SEQ
                        WHERE SEQ_DATE = ?1
                        """)
                .setParameter(1, today)
                .getSingleResult();

        int sequenceNumber = result.intValue();

        return "PP-" +
                today.format(DATE_FORMAT) +
                "-" +
                String.format("%06d", sequenceNumber);
    }
}
