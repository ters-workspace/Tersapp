-- =====================================================================
-- Tears – 02c: ربط الموافقات القديمة request_approval بتقريرها (بيانات؛ COMMIT يدوي)
--
-- لماذا؟ الكود يقرأ الموافقة بـ findByReport_Id؛ موافقة قديمة report_id = NULL لا تظهر أبدًا
-- (حالة الموافقة/الرفض تختفي من شاشات العميل والموظف).
--
-- القواعد (حتمية، لا تخمين):
--   (أ) للطلب تقرير واحد فقط            → يُربط به.
--   (ب) وإلا: تقرير واحد فقط latest = 1 AND sent = 1 → يُربط به (النظام القديم: موافقة واحدة على التقرير الحالي).
--   غير ذلك يبقى NULL ويُعرض في القسم 4 لقرار يدوي.
-- يُعدَّل فقط report_id حين يكون NULL. لا حذف ولا تعديل لأي عمود آخر.
-- القيد الفريد uk_request_approval_report (02b) يمنع ربط تقرير بموافقتين: أي تعارض يُفشل الأمر.
--
-- الترتيب: بعد 02b وبعد حفظ نتيجة 02b_precheck. شغّله في جلسة mysql تفاعلية واحدة.
-- COMMIT معلّق: إن شُغّل الملف كاملًا عبر pipe تنتهي الجلسة ويتراجع InnoDB عن كل شيء.
-- التكرار آمن: الصفوف المربوطة لا تُمس (report_id IS NULL فقط).
-- التراجع (قبل COMMIT): ROLLBACK. بعد COMMIT: من النسخة الاحتياطية، أو
--   UPDATE request_approval SET report_id = NULL WHERE id IN (<المعرّفات من القسم 3>);
-- =====================================================================

SET NAMES utf8mb4;

-- ---------- 0) فحص البنية: المتوقع report_id موجود وقيد فريد uk_request_approval_report ----------
SELECT column_name, is_nullable FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'request_approval' AND column_name = 'report_id';

-- ---------- 1) معاينة: كم موافقة ستُربط بكل قاعدة ----------
SELECT SUM(x.rule_a) AS by_rule_a_single_report, SUM(x.rule_b) AS by_rule_b_latest_sent,
       SUM(x.rule_a = 0 AND x.rule_b = 0) AS left_for_manual
FROM (SELECT a.id,
             IFNULL(s.reports = 1, 0) AS rule_a,
             IFNULL(s.reports > 1 AND s.latest_sent = 1, 0) AS rule_b
      FROM request_approval a
      LEFT JOIN (SELECT request_id, COUNT(*) AS reports,
                        SUM(latest = b'1' AND sent = b'1') AS latest_sent
                 FROM request_report GROUP BY request_id) s ON s.request_id = a.request_id
      WHERE a.report_id IS NULL) x;

-- ---------- المعاملة ----------
START TRANSACTION;

-- (أ) تقرير واحد للطلب
UPDATE request_approval a
JOIN (SELECT request_id, MIN(id) AS report_id FROM request_report
      GROUP BY request_id HAVING COUNT(*) = 1) r ON r.request_id = a.request_id
SET a.report_id = r.report_id
WHERE a.report_id IS NULL;

-- (ب) تقرير واحد latest + sent
UPDATE request_approval a
JOIN (SELECT request_id, MIN(id) AS report_id FROM request_report
      WHERE latest = b'1' AND sent = b'1'
      GROUP BY request_id HAVING COUNT(*) = 1) r ON r.request_id = a.request_id
SET a.report_id = r.report_id
WHERE a.report_id IS NULL;

-- ---------- مراجعة قبل COMMIT ----------
-- 2) الأعداد بعد الربط
SELECT COUNT(*) AS approvals, SUM(report_id IS NOT NULL) AS linked, SUM(report_id IS NULL) AS still_null
FROM request_approval;

-- 3) كل موافقة مربوطة: التقرير يخص الطلب نفسه (المتوقع 0)
SELECT COUNT(*) AS wrong_request_links
FROM request_approval a JOIN request_report r ON r.id = a.report_id
WHERE r.request_id <> a.request_id;

-- 4) الموافقات المتبقية لقرار يدوي (معرّفات وتواريخ فقط)
SELECT a.id AS approval_id, a.request_id, a.decision_at,
       GROUP_CONCAT(CONCAT(r.id, ':v', IFNULL(r.version, '-'), IF(r.latest = b'1', ':latest', ''),
                           IF(r.sent = b'1', ':sent', '')) ORDER BY r.id) AS reports
FROM request_approval a
LEFT JOIN request_report r ON r.request_id = a.request_id
WHERE a.report_id IS NULL
GROUP BY a.id, a.request_id, a.decision_at
ORDER BY a.request_id;

-- إن طابقت النتائج: COMMIT;   وإلا: ROLLBACK;
-- COMMIT;

-- ---------- اختياري بعد COMMIT وبعد ربط كل الموافقات يدويًا (still_null = 0) ----------
-- يطابق الكيان (nullable = false). لا تنفّذه ما دام أي صف NULL (يفشل الأمر ولا يغيّر شيئًا).
-- ALTER TABLE request_approval MODIFY report_id INT NOT NULL;
