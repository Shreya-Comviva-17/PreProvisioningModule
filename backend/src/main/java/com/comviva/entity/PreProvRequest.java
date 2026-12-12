
package com.comviva.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDateTime;

@Entity
@Table(name = "CIN_T_PREPROV_REQUEST")
public class PreProvRequest {

    @Id
    @Column(name     = "REQUEST_ID", length = 30)
    public String requestId;

    @Column(name = "ORDER_ID", nullable = false, length = 50)
    public String orderId;

    @Column(name = "PRODUCTION_TYPE", length = 20)
    public String productionType;

    @Column(name = "MSISDN", length = 20)
    public String msisdn;

    @Column(name = "ICCID", length = 22)
    public String iccid;

    @Column(name = "IMSI", length = 16)
    public String imsi;

    @Column(name = "HLR", length = 30)
    public String hlr;

    @Column(name = "LINE_OF_BUSINESS", length = 10)
    public String lineOfBusiness;

    @Column(name = "CATEGORY", length = 20)
    public String category;

    @Column(name = "PLAN_CODE", length = 50)
    public String planCode;

    @Column(name = "CHANNEL", length = 10)
    public String channel;

    @Column(name = "JOB_ID")
    public Long jobId;

    @Column(name = "STATUS", nullable = false, length = 20)
    public String status;

    @Column(name = "ATTEMPT_COUNT", nullable = false)
    public Integer attemptCount = 0;

    @Column(name = "PREV_MSISDN_STATUS")
    public Integer previousMsisdnStatus;

    @Column(name = "PREV_SIM_STATUS")
    public Integer previousSimStatus;

    @Column(name = "RESULT_CODE", length = 30)
    public String resultCode;

    @Column(name = "RESULT_MESSAGE", length = 500)
    public String resultMessage;

    @Column(name = "TIMEOUT_AT")
    public LocalDateTime timeoutAt;

    @Column(name = "NEXT_RETRY_AT")
    public LocalDateTime nextRetryAt;

    @Column(name = "BAR_FLAG", nullable = false, length = 1)
    public String barFlag = "N";

    @Column(name = "UNBARRED_BY", length = 50)
    public String unbarredBy;

    @Column(name = "UNBARRED_AT")
    public LocalDateTime unbarredAt;

    @Column(name = "REMARKS", length = 250)
    public String remarks;

    @Column(name = "CREATED_BY", length = 50)
    public String createdBy;

    @Column(
        name = "CREATED_AT",
        insertable = false,
        updatable = false
    )
    public LocalDateTime createdAt;

    @Column(
        name = "UPDATED_AT",
        insertable = false,
        updatable = false
    )
    public LocalDateTime updatedAt;

    @Version
    @Column(name = "VERSION", nullable = false)
    public Integer version;
}
