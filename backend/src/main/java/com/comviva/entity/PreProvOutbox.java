
package com.comviva.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "CIN_T_PREPROV_OUTBOX")
public class PreProvOutbox {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "OUTBOX_ID")
    public Long outboxId;

    @Column(name = "REQUEST_ID", nullable = false, length = 30)
    public String requestId;

    @Column(name = "TOPIC", nullable = false, length = 100)
    public String topic;

    @Column(name = "MSG_KEY", nullable = false, length = 20)
    public String messageKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "HEADERS", columnDefinition = "json")
    public String headers;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "PAYLOAD", nullable = false, columnDefinition = "json")
    public String payload;

    @Column(name = "STATUS", length = 10)
    public String status = "NEW";

    @Column(name = "TRY_COUNT")
    public Integer tryCount = 0;

    @Column(name = "CREATED_AT", insertable = false, updatable = false)
    public LocalDateTime createdAt;

    @Column(name = "SENT_AT")
    public LocalDateTime sentAt;
}
