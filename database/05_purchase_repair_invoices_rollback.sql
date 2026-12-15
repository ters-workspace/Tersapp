-- =====================================================================
-- Tears – تراجع 05 (الشراء والفواتير ودورات الفحص/الإصلاح وربط التذاكر)
--
-- آمن فقط بعد إرجاع الكود إلى النسخة السابقة لـ 05. الكود الجديد يحتاج هذه الجداول والأعمدة.
-- كل خطوات الحذف معلّقة عمدًا: الجداول الجديدة تحمل سجلات فواتير ودورات لا تُستعاد بعد الحذف.
-- راجع نتائج الفحص أولًا، وخذ نسخة احتياطية، ثم أزل التعليق عمّا تريد فقط.
--
-- أعمدة VARCHAR(32) التي كانت ENUM لا تُعاد إلى ENUM هنا: الكود السابق يعمل معها كما هي،
-- وإعادتها ENUM تفشل أو تُفرغ أي صف يحمل PURCHASING أو تصنيف تذكرة جديد.
-- =====================================================================

SET NAMES utf8mb4;

-- فحص (قراءة فقط): ما الذي سيُفقد؟
SELECT 'inspection_cycle' AS t, COUNT(*) AS n FROM inspection_cycle
UNION ALL SELECT 'purchase_task',   COUNT(*) FROM purchase_task
UNION ALL SELECT 'repair_cycle',    COUNT(*) FROM repair_cycle
UNION ALL SELECT 'request_invoice', COUNT(*) FROM request_invoice;

-- طلبات في الحالة الجديدة (الكود السابق لا يعرفها): تُعالج يدويًا قبل الرجوع
SELECT id, order_number, staff_status, pricing_status
FROM car_service_request WHERE staff_status = 'PURCHASING';

-- تذاكر بتصنيفات جديدة أو مرتبطة بتقرير/قطعة
SELECT id, ticket_number, problem_type, report_id, part_id
FROM ticket
WHERE problem_type IN ('CUSTOMER_REAPPROVAL', 'CUSTOMER_UNREACHABLE', 'STAGE_ROLLBACK', 'PARTS_REPRICING')
   OR report_id IS NOT NULL OR part_id IS NOT NULL;

-- 1) ربط التذاكر بالتقرير/القطعة
-- ALTER TABLE ticket DROP FOREIGN KEY fk_ticket_part;
-- ALTER TABLE ticket DROP FOREIGN KEY fk_ticket_report;
-- ALTER TABLE ticket DROP COLUMN part_id;
-- ALTER TABLE ticket DROP COLUMN report_id;

-- 2) ربط دورة التسعير بدورة الفحص
-- ALTER TABLE pricing_cycle DROP FOREIGN KEY fk_pricing_cycle_inspection_cycle;
-- ALTER TABLE pricing_cycle DROP COLUMN inspection_cycle_id;

-- 3) الجداول الجديدة (بالترتيب بسبب المفاتيح الأجنبية). ملفات الفواتير في private-uploads/ لا تُحذف هنا.
-- DROP TABLE request_invoice;
-- DROP TABLE repair_cycle;
-- DROP TABLE purchase_task;
-- DROP TABLE inspection_cycle;
