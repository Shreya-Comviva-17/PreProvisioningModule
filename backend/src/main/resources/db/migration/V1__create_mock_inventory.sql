-- ==========================================
-- V1: Create Inventory Tables (number, SIM) and Mock Order
-- ==========================================

-- Status codes used in the STATUS columns:
--   2  = free              3  = paired
--   6  = reserved          11 = generated
--   20 = pre-provisioning pending   (placeholder code)
--   21 = pre-activated              (placeholder code)
--   22 = pre-provisioning failed    (placeholder code)

-- 1. MSISDN Inventory
CREATE TABLE CIN_T_NO_MGMT (
    MSISDN             VARCHAR(20) PRIMARY KEY,
    STATUS             INT         NOT NULL,
    LINE_OF_BUSINESS   VARCHAR(10) NOT NULL,
    CATEGORY           VARCHAR(20) NOT NULL,
    HLR                VARCHAR(30) NOT NULL,
    RESERVED_DEALER_ID VARCHAR(30),
    PAIRED_ICCID       VARCHAR(22),
    BAR_FLAG           CHAR(1)     NOT NULL DEFAULT 'N',
    CREATED_AT         DATETIME    DEFAULT CURRENT_TIMESTAMP
);

-- 2. SIM Inventory
CREATE TABLE CIN_M_SIM (
    ICCID            VARCHAR(22) PRIMARY KEY,
    IMSI             VARCHAR(16) NOT NULL UNIQUE,
    STATUS           INT         NOT NULL,
    HLR              VARCHAR(30) NOT NULL,
    LINE_OF_BUSINESS VARCHAR(10) NOT NULL,
    CATEGORY         VARCHAR(20) NOT NULL,
    PAIRED_MSISDN    VARCHAR(20),
    BAR_FLAG         CHAR(1)     NOT NULL DEFAULT 'N',
    CREATED_AT       DATETIME    DEFAULT CURRENT_TIMESTAMP
);


-- Indexes for frequently searched fields
CREATE INDEX IDX_NO_MGMT_STATUS ON CIN_T_NO_MGMT(STATUS);
CREATE INDEX IDX_SIM_STATUS     ON CIN_M_SIM(STATUS);