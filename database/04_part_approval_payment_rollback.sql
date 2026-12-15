-- =====================================================================
-- Tears – تراجع 04
-- مهم: التراجع يعني إرجاع الكود السابق أيضًا؛ الكود الجديد يعتمد على هذه الجداول والأعمدة.
--
-- القسم 1 (آمن، لا يحذف بيانات): إعادة القيد الفريد uk_payment_intent_report_type.
--   سيفشل إن وُجدت أكثر من محاولة FINAL_PAYMENT لنفس التقرير (وهذا متوقع بعد الدفع لكل قطعة).
--   الاستعلام التالي يبيّن التكرارات؛ لا تحذفها (هي سجل دفعات حقيقية). إن وُجدت فاترك القيد بلا إعادة.
-- القسم 2 (معطّل عمدًا): حذف الجداول والأعمدة الجديدة يُفقد سجل قرارات العميل وربط المدفوعات بالقطع.
--   ترك الجداول والأعمدة لا يضر الكود القديم.
-- =====================================================================

-- ---------- القسم 1 ----------
SELECT report_id, type, COUNT(*) AS attempts
FROM payment_intents
WHERE report_id IS NOT NULL
GROUP BY report_id, type
HAVING COUNT(*) > 1;

SET @dups := (SELECT COUNT(*) FROM (SELECT report_id FROM payment_intents
              WHERE report_id IS NOT NULL GROUP BY report_id, type HAVING COUNT(*) > 1) d);
SET @sql := IF(@dups = 0 AND (SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'payment_intents'
                  AND index_name = 'uk_payment_intent_report_type') = 0,
    'ALTER TABLE payment_intents ADD CONSTRAINT uk_payment_intent_report_type UNIQUE (report_id, type)',
    'SELECT ''uk_payment_intent_report_type not restored (exists already or duplicates found)'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- القسم 2 (معطّل) ----------
-- خذ نسخة احتياطية أولًا:
--   CREATE TABLE bak_request_part_decision AS SELECT * FROM request_part_decision;
--   CREATE TABLE bak_payment_intent_part   AS SELECT * FROM payment_intent_part;
-- ثم:
-- DROP TABLE payment_intent_part;
-- DROP TABLE request_part_decision;
-- ALTER TABLE request_part DROP INDEX idx_request_part_source, DROP COLUMN source_part_id;
-- ALTER TABLE request_approval DROP COLUMN modification_requested_at;
-- ALTER TABLE payment_intents DROP INDEX idx_payment_intents_report;  -- فقط بعد إعادة القيد الفريد
