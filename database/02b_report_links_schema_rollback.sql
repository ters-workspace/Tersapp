-- =====================================================================
-- Tears – 02b rollback: يعيد القيد الفريد على request_approval(request_id) فقط إن أمكن دون حذف بيانات.
--
-- لا يحذف الأعمدة ولا المفاتيح الجديدة تلقائيًا (حذف عمود report_id يُفقد ربط الموافقات بعد 02c).
-- إعادة الفريد القديم تفشل إن وُجدت أكثر من موافقة لنفس الطلب (الكود الجديد ينشئها): يُتخطى حينها.
-- الأوامر الهدّامة في الأسفل معلّقة؛ لا تُنفَّذ إلا بعد نسخة احتياطية وقرار صريح.
-- =====================================================================

SET NAMES utf8mb4;

SET @dups := (SELECT COUNT(*) FROM (SELECT request_id FROM request_approval GROUP BY request_id HAVING COUNT(*) > 1) d);
SET @has_uk := (SELECT COUNT(*) FROM (
        SELECT index_name FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND table_name = 'request_approval' AND non_unique = 0
        GROUP BY index_name
        HAVING COUNT(*) = 1 AND MAX(column_name) = 'request_id') u);
SET @sql := CASE
    WHEN @has_uk > 0 THEN 'SELECT ''unique key on request_approval.request_id exists – skipped'' AS info'
    WHEN @dups > 0 THEN 'SELECT ''request_approval has several approvals per request – unique key NOT restored'' AS warning'
    ELSE 'ALTER TABLE `request_approval` ADD CONSTRAINT uk_request_approval_request UNIQUE (request_id)' END;
SELECT @sql AS rollback_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- يدوي فقط (هدّام: يفقد ربط الموافقات بالتقارير) ----------
-- ALTER TABLE request_approval DROP FOREIGN KEY fk_request_approval_report;
-- ALTER TABLE request_approval DROP INDEX uk_request_approval_report;
-- ALTER TABLE request_approval DROP COLUMN report_id;
-- ALTER TABLE payment_intents  DROP FOREIGN KEY fk_payment_intents_report;
-- ALTER TABLE payment_intents  DROP INDEX idx_payment_intents_report;   -- بعد إزالة المفتاح الأجنبي
-- ALTER TABLE payment_intents  DROP COLUMN report_id;
