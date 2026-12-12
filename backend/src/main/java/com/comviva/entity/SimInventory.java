
package com.comviva.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "CIN_M_SIM")
public class SimInventory {

    @Id
    @Column(name = "ICCID", length = 22)
    public String iccid;

    @Column(name = "IMSI", nullable = false, unique = true)
    public String imsi;

    @Column(name = "STATUS", nullable = false)
    public Integer status;

    @Column(name = "LINE_OF_BUSINESS", nullable = false)
    public String lineOfBusiness;

    @Column(name = "CATEGORY", nullable = false)
    public String category;

    @Column(name = "PAIRED_MSISDN")
    public String pairedMsisdn;

    @Column(name = "BAR_FLAG")
    public String barFlag;

    @Column(name = "HLR", nullable = false, length = 30)
    public String hlr;
}
