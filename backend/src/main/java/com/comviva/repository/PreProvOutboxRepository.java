
package com.comviva.repository;

import com.comviva.entity.PreProvOutbox;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;

import java.util.List;

@ApplicationScoped
public class PreProvOutboxRepository
        implements PanacheRepositoryBase<PreProvOutbox, Long> {

    public void saveOutboxMessage(PreProvOutbox outbox) {
        persistAndFlush(outbox);
    }

    public List<PreProvOutbox> findNewForUpdate(int batchSize) {

        return getEntityManager()
                .createNativeQuery(
                    "SELECT * FROM CIN_T_PREPROV_OUTBOX " +
                    "WHERE STATUS = 'NEW' " +
                    "ORDER BY OUTBOX_ID " +
                    "LIMIT ?1 FOR UPDATE SKIP LOCKED",
                    PreProvOutbox.class
                )
                .setParameter(1, batchSize)
                .getResultList();
    }
}
