
package com.comviva.repository;

import com.comviva.entity.PreProvRequest;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.util.List;

@ApplicationScoped
public class PreProvRequestRepository
        implements PanacheRepositoryBase<PreProvRequest, String> {

    private static final List<String> FINAL_STATUSES = List.of(
            "REJECTED",
            "CANCELLED",
            "SUCCESS",
            "ROLLED_BACK"
    );

    public boolean hasOpenRequestForMsisdn(String msisdn) {
        return count(
                "msisdn = ?1 and status not in ?2",
                msisdn,
                FINAL_STATUSES
        ) > 0;
    }

    public boolean hasOpenRequestForIccid(String iccid) {
        return count(
                "iccid = ?1 and status not in ?2",
                iccid,
                FINAL_STATUSES
        ) > 0;
    }

    @Transactional
    public void claimRequest(PreProvRequest request) {
        persistAndFlush(request);
    }
    public List<PreProvRequest> findDueRetriesForUpdate(int batchSize) {

        return getEntityManager()
                .createNativeQuery(
                        "SELECT * FROM CIN_T_PREPROV_REQUEST " +
                        "WHERE STATUS IN ('FAILED', 'TIMEOUT') " +
                        "AND NEXT_RETRY_AT IS NOT NULL " +
                        "AND NEXT_RETRY_AT <= CURRENT_TIMESTAMP " +
                        "ORDER BY NEXT_RETRY_AT " +
                        "LIMIT ?1 FOR UPDATE SKIP LOCKED",
                        PreProvRequest.class
                )
                .setParameter(1, batchSize)
                .getResultList();
    }
    public List<PreProvRequest> findTimedOutRequestsForUpdate(int batchSize) {

        return getEntityManager()
                .createNativeQuery(
                        "SELECT * FROM CIN_T_PREPROV_REQUEST " +
                        "WHERE STATUS IN ('PUBLISHED', 'ACKNOWLEDGED') " +
                        "AND TIMEOUT_AT IS NOT NULL " +
                        "AND TIMEOUT_AT <= CURRENT_TIMESTAMP " +
                        "ORDER BY TIMEOUT_AT " +
                        "LIMIT ?1 FOR UPDATE SKIP LOCKED",
                        PreProvRequest.class
                )
                .setParameter(1, batchSize)
                .getResultList();
    }
}
