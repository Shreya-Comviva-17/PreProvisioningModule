
package com.comviva.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

@Entity
@Table(name = "FDS_M_MODULE_PARAM")
@IdClass(ModuleParameterId.class)
public class ModuleParameter {

    @Id
    @Column(name = "MODULE_ID", length = 30)
    public String moduleId;

    @Id
    @Column(name = "PARAM_NAME", length = 100)
    public String paramName;

    @Column(name = "PARAM_VALUE", length = 500)
    public String paramValue;

    @Column(name = "DESCRIPTION", length = 500)
    public String description;
}
