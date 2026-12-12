
package com.comviva.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "CIN_T_NO_MGMT")
public class MsisdnInventory {

    @Id
    @Column(name = "MSISDN", length = 20)
    public String msisdn;

    @Column(name = "STATUS", nullable = false)
    public Integer status;

    @Column(name = "LINE_OF_BUSINESS", nullable = false)
    public String lineOfBusiness;

    @Column(name = "CATEGORY", nullable = false)
    public String category;

    @Column(name = "RESERVED_DEALER_ID")
    public String reservedDealerId;

    @Column(name = "PAIRED_ICCID")
    public String pairedIccid;

    @Column(name = "BAR_FLAG")
    public String barFlag;
    @Column(name = "HLR", nullable = false, length = 30)
    public String hlr;
}
