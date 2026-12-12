
package com.comviva.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "CIN_T_PREPROV_EVENT")
public class PreProvEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "EVENT_ID")
    public Long eventId;

    @Column(name = "REQUEST_ID", nullable = false, length = 30)
    public String requestId;

    @Column(name = "ATTEMPT")
    public Integer attempt;

    @Column(name = "EVENT_TYPE", nullable = false, length = 30)
    public String eventType;

    @Column(name = "FROM_STATUS", length = 20)
    public String fromStatus;

    @Column(name = "TO_STATUS", length = 20)
    public String toStatus;

    @Column(name = "KAFKA_EVENT_ID", length = 36, unique = true)
    public String kafkaEventId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "PAYLOAD", columnDefinition = "json")
    public String payload;

    @Column(name = "CREATED_BY", length = 50)
    public String createdBy;

    @Column(name = "CREATED_AT", insertable = false, updatable = false)
    public LocalDateTime createdAt;
}
