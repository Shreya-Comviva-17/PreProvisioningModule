
package com.comviva.repository;

import com.comviva.entity.SimInventory;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

@ApplicationScoped
public class SimInventoryRepository
        implements PanacheRepositoryBase<SimInventory, String> {

    public Optional<SimInventory> findByIccid(String iccid) {
        return findByIdOptional(iccid);
    }
}
