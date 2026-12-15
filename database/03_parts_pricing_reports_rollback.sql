-- =====================================================================
-- Tears – تراجع 03
-- مهم: التراجع يعني إرجاع الكود السابق أيضًا؛ الكود الجديد يحتاج هذه الجداول والأعمدة.
--
-- القسم 1 (آمن، لا يحذف بيانات): إزالة القيود والفهارس التي أضافها 03 فقط.
-- القسم 2 (معطّل عمدًا): إزالة الجداول والأعمدة الجديدة يحذف سجل دورات التسعير
--   وسجل تعديل القطع ومبالغ التقارير. لا تفعّله إلا بعد نسخة احتياطية كاملة.
--   ترك الجداول والأعمدة لا يضر الكود القديم (أعمدة NULL وجداول غير مستخدمة).
-- =====================================================================

-- ---------- القسم 1 ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.table_constraints
                WHERE table_schema = DATABASE() AND table_name = 'request_report'
                  AND constraint_name = 'fk_request_report_pricing_cycle') > 0,
    'ALTER TABLE request_report DROP FOREIGN KEY fk_request_report_pricing_cycle',
    'SELECT ''fk_request_report_pricing_cycle not found – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.table_constraints
                WHERE table_schema = DATABASE() AND table_name = 'request_report'
                  AND constraint_name = 'fk_request_report_sent_by') > 0,
    'ALTER TABLE request_report DROP FOREIGN KEY fk_request_report_sent_by',
    'SELECT ''fk_request_report_sent_by not found – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'request_part'
                  AND index_name = 'idx_request_part_request_report') > 0,
    'ALTER TABLE request_part DROP INDEX idx_request_part_request_report',
    'SELECT ''idx_request_part_request_report not found – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- القسم 2 (معطّل) ----------
-- خذ نسخة احتياطية أولًا، مثلًا:
--   CREATE TABLE bak_pricing_cycle       AS SELECT * FROM pricing_cycle;
--   CREATE TABLE bak_request_part_change AS SELECT * FROM request_part_change;
--   CREATE TABLE bak_request_report_03   AS SELECT id, pricing_cycle_id, subtotal, discount_amount,
--                                                  vat_amount, grand_total, sent_at, sent_by_id
--                                           FROM request_report;
-- ثم:
-- ALTER TABLE request_report DROP COLUMN pricing_cycle_id, DROP COLUMN subtotal,
--     DROP COLUMN discount_amount, DROP COLUMN vat_amount, DROP COLUMN grand_total,
--     DROP COLUMN sent_at, DROP COLUMN sent_by_id;
-- DROP TABLE request_part_change;
-- DROP TABLE pricing_cycle;
