
package com.comviva.entity;

import java.io.Serializable;
import java.util.Objects;

public class ModuleParameterId implements Serializable {

    public String moduleId;
    public String paramName;

    public ModuleParameterId() {
    }

    public ModuleParameterId(String moduleId, String paramName) {
        this.moduleId = moduleId;
        this.paramName = paramName;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof ModuleParameterId other)) {
            return false;
        }

        return Objects.equals(moduleId, other.moduleId)
                && Objects.equals(paramName, other.paramName);
    }

    @Override
    public int hashCode() {
        return Objects.hash(moduleId, paramName);
    }
}
