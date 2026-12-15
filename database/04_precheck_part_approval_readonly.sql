-- =====================================================================
-- Tears – 04 (فحص قبل التطبيق، قراءة فقط – لا يغيّر أي شيء)
-- شغّله قبل 04_part_approval_payment.sql وراجع النتائج.
-- =====================================================================

-- 1) أنواع المفاتيح التي ستشير إليها الجداول الجديدة (يجب أن تكون INT)
SELECT table_name, column_name, column_type
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND column_name = 'id'
  AND table_name IN ('car_service_request', 'request_report', 'request_part',
                     'pricing_cycle', 'customers', 'payment_intents')
ORDER BY table_name;

-- 2) الفهارس الحالية على payment_intents (يجب أن يظهر uk_payment_intent_report_type)
SELECT index_name, non_unique,
       GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns_in_index
FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name = 'payment_intents'
GROUP BY index_name, non_unique
ORDER BY index_name;

-- 3) المفاتيح الأجنبية على payment_intents.report_id (تحتاج فهرسًا بديلًا قبل إزالة القيد الفريد)
SELECT constraint_name, column_name, referenced_table_name
FROM information_schema.key_column_usage
WHERE table_schema = DATABASE() AND table_name = 'payment_intents'
  AND referenced_table_name IS NOT NULL;

-- 4) هل أنشأ Hibernate (ddl-auto) أيًا من الجداول/الأعمدة الجديدة مسبقًا؟
SELECT table_name FROM information_schema.tables
WHERE table_schema = DATABASE()
  AND table_name IN ('request_part_decision', 'payment_intent_part');

SELECT table_name, column_name, column_type FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND ((table_name = 'request_part' AND column_name = 'source_part_id')
    OR (table_name = 'request_approval' AND column_name = 'modification_requested_at'));

-- 5) نوع عمود action في request_part_change (يجب VARCHAR(16) لقبول APPROVED/REJECTED/PAID)
SELECT column_name, column_type FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'request_part_change' AND column_name = 'action';

-- 6) محاولات دفع نهائية قائمة/غير مكتملة الآن (ستُكمل بالمسار القديم: دفع كامل للتقرير)
SELECT p.id, p.report_id, p.payment_status, p.expires_at, p.invoice_id, p.given_id,
       p.initial_payment_amount
FROM payment_intents p
WHERE p.type = 'FINAL_PAYMENT' AND p.payment_status IN ('INITIATED', 'PENDING')
ORDER BY p.id;

-- 7) طلبات دُفع تقريرها كاملًا (المسار القديم). عند إضافة قطع أثناء الإصلاح تُسجَّل قطعها
--    الحالية مدفوعةً تلقائيًا من الكود (backfill) بنفس محاولة الدفع القديمة.
SELECT r.id, r.order_number, r.staff_status, r.final_paid,
       (SELECT COUNT(*) FROM payment_intents p
         WHERE p.report_id = rr.id AND p.type = 'FINAL_PAYMENT' AND p.payment_status = 'PAID') AS paid_intents
FROM car_service_request r
JOIN request_report rr ON rr.request_id = r.id AND rr.latest = 1
WHERE r.final_paid = 1
ORDER BY r.id;

-- 8) طلبات مدفوعة نهائيًا بلا أي محاولة FINAL_PAYMENT مدفوعة مرتبطة بآخر تقرير
--    (لن يستطيع الكود ترحيلها تلقائيًا؛ إضافة قطع جديدة لها ستُرفض حتى تراجعها الإدارة)
SELECT r.id, r.order_number, r.staff_status
FROM car_service_request r
JOIN request_report rr ON rr.request_id = r.id AND rr.latest = 1
WHERE r.final_paid = 1
  AND NOT EXISTS (SELECT 1 FROM payment_intents p
                  WHERE p.report_id = rr.id AND p.type = 'FINAL_PAYMENT' AND p.payment_status = 'PAID');

-- 9) تقارير مرسلة بانتظار قرار العميل الآن (صفوف قطعها بلا source_part_id: نسخ قديمة)
SELECT rr.id AS report_id, rr.request_id, rr.version, rr.pricing_cycle_id,
       COUNT(p.id) AS report_parts
FROM request_report rr
JOIN request_approval a ON a.report_id = rr.id AND a.approved IS NULL
LEFT JOIN request_part p ON p.report_id = rr.id
WHERE rr.latest = 1
GROUP BY rr.id, rr.request_id, rr.version, rr.pricing_cycle_id
ORDER BY rr.request_id;
