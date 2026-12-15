-- =====================================================================
-- Tears – 04: موافقة العميل لكل قطعة والدفع للقطع المعتمدة
--
-- يضيف:
--   1) request_part.source_part_id          : هوية قطعة العمل لنسخ التقرير (المطابقة بالمعرّف لا بالاسم)
--   2) request_approval.modification_requested_at : وقت طلب التعديل من العميل
--   3) جدول request_part_decision           : قرار العميل لكل قطعة في كل إصدار (فريد لكل تقرير+قطعة)
--   4) جدول payment_intent_part             : القطع التي تغطيها كل محاولة دفع
--                                              + settled_part_id فريد يمنع سداد القطعة مرتين
--   5) payment_intents: فهرس عادي على report_id ثم إزالة القيد الفريد uk_payment_intent_report_type
--      (كان يسمح بمحاولة FINAL_PAYMENT واحدة فقط لكل تقرير؛ الدفع لكل قطعة يحتاج عدة محاولات للتقرير
--       نفسه مع حفظ كل محاولة كسجل). إزالة قيد لا تحذف أي بيانات.
--
-- لا DROP TABLE ولا TRUNCATE ولا UPDATE/DELETE لبيانات موجودة.
-- آمن للتكرار: كل خطوة مشروطة بفحص information_schema.
-- قبل التطبيق: شغّل 04_precheck_part_approval_readonly.sql وتأكد أن أنواع id كلها INT.
-- الترتيب: بعد 01 و 02 و 03. التراجع: 04_part_approval_payment_rollback.sql
--
-- مهم: طبّق هذا الملف قبل تشغيل الكود الجديد. إن شُغّل التطبيق أولًا فسينشئ ddl-auto الجداول
-- والأعمدة بنفس الأسماء (الملف يتخطاها)، لكنه لن يزيل uk_payment_intent_report_type؛ وبدون الخطوة 5
-- تفشل محاولة الدفع الثانية لنفس التقرير بخطأ قيد فريد.
-- =====================================================================

-- ---------- 1) request_part.source_part_id ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'request_part'
                  AND column_name = 'source_part_id') = 0,
    'ALTER TABLE request_part ADD COLUMN source_part_id INT NULL',
    'SELECT ''request_part.source_part_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'request_part'
                  AND index_name = 'idx_request_part_source') = 0,
    'CREATE INDEX idx_request_part_source ON request_part (source_part_id)',
    'SELECT ''idx_request_part_source exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- 2) request_approval.modification_requested_at ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'request_approval'
                  AND column_name = 'modification_requested_at') = 0,
    'ALTER TABLE request_approval ADD COLUMN modification_requested_at DATETIME(6) NULL',
    'SELECT ''request_approval.modification_requested_at exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- 3) request_part_decision ----------
CREATE TABLE IF NOT EXISTS request_part_decision (
    id               INT          NOT NULL AUTO_INCREMENT,
    request_id       INT          NOT NULL,
    report_id        INT          NOT NULL,
    part_id          INT          NOT NULL,
    source_part_id   INT          NULL,
    pricing_cycle_id INT          NULL,
    customer_id      INT          NOT NULL,
    decision         VARCHAR(16)  NOT NULL,
    note             VARCHAR(500) NULL,
    decided_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_part_decision_report_part UNIQUE (report_id, part_id),
    KEY idx_part_decision_request (request_id),
    CONSTRAINT fk_part_decision_request  FOREIGN KEY (request_id)       REFERENCES car_service_request (id),
    CONSTRAINT fk_part_decision_report   FOREIGN KEY (report_id)        REFERENCES request_report (id),
    CONSTRAINT fk_part_decision_part     FOREIGN KEY (part_id)          REFERENCES request_part (id),
    CONSTRAINT fk_part_decision_cycle    FOREIGN KEY (pricing_cycle_id) REFERENCES pricing_cycle (id),
    CONSTRAINT fk_part_decision_customer FOREIGN KEY (customer_id)      REFERENCES customers (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------- 4) payment_intent_part ----------
CREATE TABLE IF NOT EXISTS payment_intent_part (
    id                INT          NOT NULL AUTO_INCREMENT,
    payment_intent_id INT          NOT NULL,
    request_id        INT          NOT NULL,
    report_id         INT          NOT NULL,
    part_id           INT          NOT NULL,
    source_part_id    INT          NOT NULL,
    pricing_cycle_id  INT          NULL,
    decision_id       INT          NULL,
    line_amount       DOUBLE       NOT NULL,
    status            VARCHAR(16)  NOT NULL,
    settled_part_id   INT          NULL,
    created_at        DATETIME(6)  NOT NULL,
    settled_at        DATETIME(6)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_payment_part_settled UNIQUE (settled_part_id),
    KEY idx_payment_part_intent (payment_intent_id),
    KEY idx_payment_part_source (source_part_id),
    CONSTRAINT fk_payment_part_intent   FOREIGN KEY (payment_intent_id) REFERENCES payment_intents (id),
    CONSTRAINT fk_payment_part_request  FOREIGN KEY (request_id)        REFERENCES car_service_request (id),
    CONSTRAINT fk_payment_part_report   FOREIGN KEY (report_id)         REFERENCES request_report (id),
    CONSTRAINT fk_payment_part_part     FOREIGN KEY (part_id)           REFERENCES request_part (id),
    CONSTRAINT fk_payment_part_cycle    FOREIGN KEY (pricing_cycle_id)  REFERENCES pricing_cycle (id),
    CONSTRAINT fk_payment_part_decision FOREIGN KEY (decision_id)       REFERENCES request_part_decision (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------- 5) payment_intents: عدة محاولات لنفس التقرير ----------
-- 5أ) فهرس عادي على report_id (يحتاجه المفتاح الأجنبي بعد إزالة القيد الفريد)
SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'payment_intents'
                  AND index_name = 'idx_payment_intents_report') = 0,
    'CREATE INDEX idx_payment_intents_report ON payment_intents (report_id)',
    'SELECT ''idx_payment_intents_report exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 5ب) إزالة القيد الفريد (report_id, type) — لا يحذف أي صف
SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'payment_intents'
                  AND index_name = 'uk_payment_intent_report_type') > 0,
    'ALTER TABLE payment_intents DROP INDEX uk_payment_intent_report_type',
    'SELECT ''uk_payment_intent_report_type not found – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- تحقق (قراءة فقط) ----------
SELECT index_name, non_unique, GROUP_CONCAT(column_name ORDER BY seq_in_index) AS cols
FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name IN ('payment_intents', 'payment_intent_part', 'request_part_decision')
GROUP BY table_name, index_name, non_unique
ORDER BY index_name;
