
package com.comviva.repository;

import com.comviva.entity.ModuleParameter;
import com.comviva.entity.ModuleParameterId;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

@ApplicationScoped
public class ModuleParameterRepository
        implements PanacheRepositoryBase<ModuleParameter, ModuleParameterId> {

    public Optional<ModuleParameter> findParameter(
            String moduleId,
            String paramName) {

        return find(
                "moduleId = ?1 and paramName = ?2",
                moduleId,
                paramName
        ).firstResultOptional();
    }
}
