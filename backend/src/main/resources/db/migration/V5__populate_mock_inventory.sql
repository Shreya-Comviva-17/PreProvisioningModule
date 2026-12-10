-- ==========================================
-- V5: Populate Inventory and Mock Order Tables
-- ==========================================

-- 1. Populate MSISDN Inventory

INSERT INTO CIN_T_NO_MGMT
(
    MSISDN,
    STATUS,
    LINE_OF_BUSINESS,
    CATEGORY,
    HLR,
    RESERVED_DEALER_ID,
    PAIRED_ICCID,
    BAR_FLAG
)
VALUES

-- Available MOBILE number
('628151200431', 2, 'MOBILE',  'PREPAID',  'HLR-JKT-01', NULL,        NULL, 'N'),

-- Reserved for DEALER001
('628151200432', 6, 'MOBILE',  'PREPAID',  'HLR-JKT-01', 'DEALER001', NULL, 'N'),

-- Reserved for DEALER002
('628151200433', 6, 'MOBILE',  'PREPAID',  'HLR-JKT-01', 'DEALER002', NULL, 'N'),

-- Invalid MSISDN status (already paired)
('628151200434', 3, 'MOBILE',  'PREPAID',  'HLR-JKT-01', NULL,        NULL, 'N'),

-- FIXLINE number
('628151200435', 2, 'FIXLINE', 'POSTPAID', 'HLR-JKT-02', NULL,        NULL, 'N'),

-- Another available MOBILE number
('628151200436', 2, 'MOBILE',  'POSTPAID', 'HLR-JKT-01', NULL,        NULL, 'N'),

-- Another reserved number for DEALER001
('628151200437', 6, 'MOBILE',  'POSTPAID', 'HLR-JKT-01', 'DEALER001', NULL, 'N');


-- 2. Populate SIM Inventory (all ICCIDs are 17 digits)

INSERT INTO CIN_M_SIM
(
    ICCID,
    IMSI,
    STATUS,
    HLR,
    LINE_OF_BUSINESS,
    CATEGORY,
    PAIRED_MSISDN,
    BAR_FLAG
)
VALUES

-- Available MOBILE SIM
('89620100000004311', '510011200004311', 2, 'HLR-JKT-01', 'MOBILE',  'PREPAID',  NULL, 'N'),

-- Another available MOBILE SIM
('89620100000004312', '510011200004312', 2, 'HLR-JKT-01', 'MOBILE',  'PREPAID',  NULL, 'N'),

-- SIM with invalid status (already paired)
('89620100000004313', '510011200004313', 3, 'HLR-JKT-01', 'MOBILE',  'PREPAID',  NULL, 'N'),

-- FIXLINE SIM
('89620100000004314', '510011200004314', 2, 'HLR-JKT-02', 'FIXLINE', 'POSTPAID', NULL, 'N'),

-- Another available MOBILE SIM
('89620100000004315', '510011200004315', 2, 'HLR-JKT-01', 'MOBILE',  'POSTPAID', NULL, 'N'),

-- Another available FIXLINE SIM
('89620100000004316', '510011200004316', 2, 'HLR-JKT-02', 'FIXLINE', 'POSTPAID', NULL, 'N'),

-- MOBILE SIM on a different HLR (tests the HLR check on its own)
('89620100000004317', '510011200004317', 2, 'HLR-JKT-02', 'MOBILE',  'PREPAID',  NULL, 'N'),

-- FIXLINE SIM on the same HLR as a MOBILE number (tests the line-of-business check on its own)
('89620100000004318', '510011200004318', 2, 'HLR-JKT-01', 'FIXLINE', 'POSTPAID', NULL, 'N');
