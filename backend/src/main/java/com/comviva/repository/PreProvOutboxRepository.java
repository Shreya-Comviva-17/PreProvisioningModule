
package com.comviva.repository;

import com.comviva.entity.PreProvOutbox;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class PreProvOutboxRepository
        implements PanacheRepositoryBase<PreProvOutbox, Long> {

    public void saveOutboxMessage(PreProvOutbox outbox) {
        persistAndFlush(outbox);
    }
}
