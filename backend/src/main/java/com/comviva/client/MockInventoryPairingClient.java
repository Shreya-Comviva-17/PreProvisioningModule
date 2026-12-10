
package com.comviva.client;

import com.comviva.dto.InventoryPairingRequest;
import com.comviva.dto.InventoryPairingResponse;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

@ApplicationScoped
public class MockInventoryPairingClient
        implements InventoryPairingClient {

    private static final Logger LOG =
            Logger.getLogger(MockInventoryPairingClient.class);

    @Override
    public InventoryPairingResponse pair(
            InventoryPairingRequest request) {

        LOG.infof(
                "Mock pairing requested for MSISDN: %s and ICCID: %s",
                request.msisdn(),
                request.iccid()
        );

        return new InventoryPairingResponse(
                true,
                "Mock pairing successful"
        );
    }

    @Override
    public InventoryPairingResponse unpair(
            InventoryPairingRequest request) {

        LOG.infof(
                "Mock unpairing requested for MSISDN: %s and ICCID: %s",
                request.msisdn(),
                request.iccid()
        );

        return new InventoryPairingResponse(
                true,
                "Mock unpairing successful"
        );
    }
}
