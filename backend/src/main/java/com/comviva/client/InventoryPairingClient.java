
package com.comviva.client;

import com.comviva.dto.InventoryPairingRequest;
import com.comviva.dto.InventoryPairingResponse;

public interface InventoryPairingClient {

    InventoryPairingResponse pair(
            InventoryPairingRequest request
    );

    InventoryPairingResponse unpair(
            InventoryPairingRequest request
    );
}
