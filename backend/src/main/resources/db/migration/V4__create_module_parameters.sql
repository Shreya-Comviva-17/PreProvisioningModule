
-- ==========================================
-- V4: Create Module Parameter Configuration
-- ==========================================

CREATE TABLE FDS_M_MODULE_PARAM (

    MODULE_ID VARCHAR(30) NOT NULL,

    PARAM_NAME VARCHAR(100) NOT NULL,

    PARAM_VALUE VARCHAR(500),

    DESCRIPTION VARCHAR(500),

    CREATED_AT DATETIME(3) NOT NULL
        DEFAULT CURRENT_TIMESTAMP(3),

    UPDATED_AT DATETIME(3) NOT NULL
        DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3),

    PRIMARY KEY (MODULE_ID, PARAM_NAME),

    INDEX IDX_MODULE_PARAM_NAME (PARAM_NAME)

) ENGINE=InnoDB;


-- ==========================================
-- Insert Pre-Provisioning Module Parameters
-- MODULE_ID = PREPV
-- ==========================================

INSERT INTO FDS_M_MODULE_PARAM
    (MODULE_ID, PARAM_NAME, PARAM_VALUE, DESCRIPTION)
VALUES

('PREPV', 'PREPROV_REQUEST_TOPIC',
 'nms.preprov.request.v1',
 'Kafka topic for pre-provisioning requests'),

('PREPV', 'PREPROV_RESULT_TOPIC',
 'nms.preprov.result.v1',
 'Kafka topic for provisioning results'),

('PREPV', 'PREPROV_STATUS_TOPIC',
 'nms.preprov.status.v1',
 'Kafka topic for request status messages'),

('PREPV', 'PREPROV_RESULT_DLQ_TOPIC',
 'nms.preprov.result.dlq',
 'Kafka dead letter topic'),

('PREPV', 'PREPROV_CONSUMER_GROUP',
 'nms-preprov',
 'Kafka consumer group'),

('PREPV', 'PREPROV_TIMEOUT_SEC',
 '300',
 'Time to wait for provisioning response in seconds'),

('PREPV', 'PREPROV_MAX_ATTEMPTS',
 '3',
 'Maximum number of provisioning attempts'),

('PREPV', 'PREPROV_RETRY_BACKOFF_SEC',
 '60,120,240',
 'Retry delay intervals in seconds'),

('PREPV', 'PREPROV_ROLLBACK_ON_FAIL',
 'Y',
 'Automatically rollback after final failure'),

('PREPV', 'PREPROV_ALLOWED_MSISDN_STATUS',
 '2,6',
 'Allowed initial MSISDN statuses'),

('PREPV', 'PREPROV_ALLOWED_SIM_STATUS',
 '2',
 'Allowed initial SIM status'),

('PREPV', 'PREPROV_ICCID_LENGTH',
 '17',
 'ICCID length must be confirmed'),

('PREPV', 'PREPROV_HLR_MATCH_RULE',
 'Y',
 'Enable HLR matching validation'),

('PREPV', 'PREPROV_BAR_ON_SUCCESS',
 'Y',
 'Bar stock after successful provisioning'),

('PREPV', 'PREPROV_SAP_UNBLOCK',
 'N',
 'Whether to notify SAP to release SIM stock'),

('PREPV', 'PREPROV_SWEEPER_INTERVAL_SEC',
 '30',
 'Timeout job execution interval in seconds'),

('PREPV', 'PREPROV_OUTBOX_POLL_MS',
 '1000',
 'Outbox publisher polling interval in milliseconds'),

('PREPV', 'PREPROV_BULK_MAX_ROWS',
 '50000',
 'Maximum rows allowed in bulk upload'),

('PREPV', 'PREPROV_BULK_RATE_PER_SEC',
 '50',
 'Maximum bulk requests sent per second'),

('PREPV', 'PREPROV_COMPLETION_EMAIL',
 'BUSINESS_UNIT_LIST_TO_BE_CONFIGURED',
 'Email recipients for bulk job completion');
