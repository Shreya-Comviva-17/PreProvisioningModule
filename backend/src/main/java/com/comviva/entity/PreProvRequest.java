
package com.comviva.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "CIN_T_PREPROV_REQUEST")
public class PreProvRequest {

    @Id
    @Column(name = "REQUEST_ID", length = 30)
    public String requestId;

    @Column(name = "MSISDN", length = 20)
    public String msisdn;

    @Column(name = "ICCID", length = 22)
    public String iccid;

    @Column(name = "STATUS", nullable = false)
    public String status;
}
