-- =====================================================================
-- Tears – 03: دورة تسجيل القطع والتسعير وتقارير الإصلاح
--
-- يضيف:
--   1) جدول pricing_cycle        : كل إرسال للقطع لموظف التسعير (دورة تسعير)
--   2) جدول request_part_change  : سجل تاريخي لكل إضافة/تعديل/حذف/تسعير للقطع
--   3) أعمدة في request_report   : ربط التقرير بدورة التسعير + مبالغ التقرير + وقت/مرسل الإرسال
--   4) فهرس request_part(request_id, report_id) لقراءة "قطع العمل" (report_id IS NULL)
--
-- إضافي فقط: لا DROP ولا TRUNCATE ولا UPDATE/DELETE لبيانات موجودة.
-- آمن للتكرار: كل خطوة مشروطة بفحص information_schema.
-- يعمل قبل أو بعد تشغيل التطبيق (ddl-auto=update قد ينشئ نفس الأعمدة بنفس الأسماء).
-- التقارير القديمة تبقى pricing_cycle_id = NULL وتظل ظاهرة للعميل كما كانت.
-- التراجع: 03_parts_pricing_reports_rollback.sql
--
-- قبل التطبيق: شغّل 00_precheck_readonly.sql وتأكد أن car_service_request.id و employee.id
-- من نوع INT (هكذا ينشئها Hibernate لحقول Integer). إن كانت BIGINT عدّل أنواع الأعمدة أدناه.
-- =====================================================================

-- ---------- 1) pricing_cycle ----------
CREATE TABLE IF NOT EXISTS pricing_cycle (
    id                  INT          NOT NULL AUTO_INCREMENT,
    request_id          INT          NOT NULL,
    cycle_number        INT          NOT NULL,
    technician_id       INT          NULL,
    pricing_employee_id INT          NULL,
    status              VARCHAR(32)  NOT NULL,
    sent_at             DATETIME(6)  NULL,
    started_at          DATETIME(6)  NULL,
    priced_at           DATETIME(6)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_pricing_cycle_request_number UNIQUE (request_id, cycle_number),
    CONSTRAINT fk_pricing_cycle_request    FOREIGN KEY (request_id)          REFERENCES car_service_request (id),
    CONSTRAINT fk_pricing_cycle_technician FOREIGN KEY (technician_id)       REFERENCES employee (id),
    CONSTRAINT fk_pricing_cycle_pricer     FOREIGN KEY (pricing_employee_id) REFERENCES employee (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------- 2) request_part_change ----------
-- part_id بلا مفتاح أجنبي عمدًا: يبقى السجل بعد حذف قطعة العمل.
CREATE TABLE IF NOT EXISTS request_part_change (
    id               INT          NOT NULL AUTO_INCREMENT,
    request_id       INT          NOT NULL,
    part_id          INT          NULL,
    pricing_cycle_id INT          NULL,
    action           VARCHAR(16)  NOT NULL,
    changed_by       INT          NULL,
    changed_by_role  VARCHAR(32)  NULL,
    request_status   VARCHAR(32)  NULL,
    old_value        TEXT         NULL,
    new_value        TEXT         NULL,
    changed_at       DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_part_change_request_time (request_id, changed_at),
    CONSTRAINT fk_part_change_request FOREIGN KEY (request_id)       REFERENCES car_service_request (id),
    CONSTRAINT fk_part_change_cycle   FOREIGN KEY (pricing_cycle_id) REFERENCES pricing_cycle (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------- 3) request_report: أعمدة جديدة ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'request_report'
                  AND column_name = 'pricing_cycle_id') = 0,
    'ALTER TABLE request_report ADD COLUMN pricing_cycle_id INT NULL',
    'SELECT ''request_report.pricing_cycle_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'request_report'
                  AND column_name = 'subtotal') = 0,
    'ALTER TABLE request_report ADD COLUMN subtotal DOUBLE NULL',
    'SELECT ''request_report.subtotal exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'request_report'
                  AND column_name = 'discount_amount') = 0,
    'ALTER TABLE request_report ADD COLUMN discount_amount DOUBLE NULL',
    'SELECT ''request_report.discount_amount exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'request_report'
                  AND column_name = 'vat_amount') = 0,
    'ALTER TABLE request_report ADD COLUMN vat_amount DOUBLE NULL',
    'SELECT ''request_report.vat_amount exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'request_report'
                  AND column_name = 'grand_total') = 0,
    'ALTER TABLE request_report ADD COLUMN grand_total DOUBLE NULL',
    'SELECT ''request_report.grand_total exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'request_report'
                  AND column_name = 'sent_at') = 0,
    'ALTER TABLE request_report ADD COLUMN sent_at DATETIME(6) NULL',
    'SELECT ''request_report.sent_at exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'request_report'
                  AND column_name = 'sent_by_id') = 0,
    'ALTER TABLE request_report ADD COLUMN sent_by_id INT NULL',
    'SELECT ''request_report.sent_by_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- مفاتيح أجنبية للأعمدة الجديدة (تُضاف فقط إن لم يوجد أي مفتاح أجنبي على العمود)
SET @sql := IF((SELECT COUNT(*) FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE() AND table_name = 'request_report'
                  AND column_name = 'pricing_cycle_id' AND referenced_table_name IS NOT NULL) = 0,
    'ALTER TABLE request_report ADD CONSTRAINT fk_request_report_pricing_cycle FOREIGN KEY (pricing_cycle_id) REFERENCES pricing_cycle (id)',
    'SELECT ''FK on request_report.pricing_cycle_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE() AND table_name = 'request_report'
                  AND column_name = 'sent_by_id' AND referenced_table_name IS NOT NULL) = 0,
    'ALTER TABLE request_report ADD CONSTRAINT fk_request_report_sent_by FOREIGN KEY (sent_by_id) REFERENCES employee (id)',
    'SELECT ''FK on request_report.sent_by_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- 4) فهرس قطع العمل ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'request_part'
                  AND index_name = 'idx_request_part_request_report') = 0,
    'CREATE INDEX idx_request_part_request_report ON request_part (request_id, report_id)',
    'SELECT ''idx_request_part_request_report exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- تحقق (قراءة فقط) ----------
-- نسخ قطع مكررة سابقة: صفوف مرتبطة بتقارير. لا تُحذف؛ الكود الجديد يتجاهلها في "قطع العمل".
SELECT request_id,
       SUM(report_id IS NULL)     AS working_parts,
       SUM(report_id IS NOT NULL) AS report_snapshot_parts
FROM request_part
GROUP BY request_id
ORDER BY request_id;
