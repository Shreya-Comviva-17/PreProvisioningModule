
package com.comviva.repository;

import com.comviva.entity.MsisdnInventory;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

@ApplicationScoped
public class MsisdnInventoryRepository
        implements PanacheRepositoryBase<MsisdnInventory, String> {

    public Optional<MsisdnInventory> findByMsisdn(String msisdn) {
        return findByIdOptional(msisdn);
    }
}
