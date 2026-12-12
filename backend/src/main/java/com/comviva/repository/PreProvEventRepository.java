
package com.comviva.repository;

import com.comviva.entity.PreProvEvent;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class PreProvEventRepository
        implements PanacheRepositoryBase<PreProvEvent, Long> {

    public boolean existsByKafkaEventId(String kafkaEventId) {
        if (kafkaEventId == null || kafkaEventId.isBlank()) {
            return false;
        }

        return count("kafkaEventId", kafkaEventId) > 0;
    }
}
