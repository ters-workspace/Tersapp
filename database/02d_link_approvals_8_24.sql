-- =====================================================================
-- Tears – 02d: ربط موافقتين قديمتين بتقريرهما بقرار يدوي معتمد (بيانات؛ COMMIT يدوي)
--
-- لماذا؟ 02c لا يربط إلا بقاعدة حتمية؛ بقيت 10 موافقات report_id = NULL. اثنتان منها لطلبات نشطة،
-- ودليلهما قاطع (اعتمده المالك 2026-12-17):
--   الموافقة 8  → الطلب 7   → التقرير 42 (v6، latest): قطع التقرير 512 × 1.15 = 589 = final_price؛
--                 الدفع النهائي 96 (PAID) في ثانية القرار نفسها؛ 04d3 يعتمد التقرير 42 نسخةً مدفوعة.
--   الموافقة 24 → الطلب 124 → التقرير 64 (v2، latest): 161 × 1.15 = 185 = final_price؛ 04d3 يعتمد التقرير 64.
-- بدون الربط: الانتقال REPORT_WRITING → REPAIRING والدفع النهائي يرميان "لا يوجد سجل موافقة للتقرير"،
-- و isLatestReportApproved يعيد false.
-- الموافقات الثماني الباقية تبقى NULL عمدًا (لا تخمين).
--
-- الشروط (كلها، وإلا لا يتغير شيء): الموافقة موجودة لنفس الطلب و report_id = NULL و approved = 1؛
-- التقرير يخص الطلب نفسه وهو latest؛ لا موافقة أخرى مربوطة بالتقرير (القيد uk_request_approval_report يمنع ذلك أيضًا).
--
-- الترتيب: بعد 02c (وبعد COMMIT له). شغّله في جلسة mysql تفاعلية واحدة.
-- COMMIT معلّق: إن شُغّل الملف كاملًا عبر pipe تنتهي الجلسة ويتراجع InnoDB عن التعديل.
-- التكرار آمن: بعد الربط لا يطابق أي صف الشروط (linked = 0 في الإعادة).
-- التراجع بعد COMMIT: UPDATE request_approval SET report_id = NULL WHERE (id, report_id) IN ((8, 42), (24, 64));
-- =====================================================================

SET NAMES utf8mb4;

DROP TEMPORARY TABLE IF EXISTS tmp_02d_links;
CREATE TEMPORARY TABLE tmp_02d_links (approval_id INT PRIMARY KEY, request_id INT NOT NULL, report_id INT NOT NULL);
INSERT INTO tmp_02d_links VALUES (8, 7, 42), (24, 124, 64);

-- ---------- 1) فحص الشروط (قراءة فقط): المتوقع ok = 1 للسطرين قبل أول تشغيل ----------
SELECT l.approval_id, l.request_id, l.report_id,
       a.request_id AS approval_request, a.report_id AS approval_report_now, HEX(a.approved) AS approved,
       r.request_id AS report_request, HEX(r.latest) AS report_latest,
       (SELECT COUNT(*) FROM request_approval x WHERE x.report_id = l.report_id) AS approvals_on_report,
       (a.request_id = l.request_id AND a.report_id IS NULL AND a.approved = b'1'
        AND r.request_id = l.request_id AND r.latest = b'1'
        AND (SELECT COUNT(*) FROM request_approval x WHERE x.report_id = l.report_id) = 0) AS ok
FROM tmp_02d_links l
LEFT JOIN request_approval a ON a.id = l.approval_id
LEFT JOIN request_report r ON r.id = l.report_id
ORDER BY l.approval_id;

-- ---------- المعاملة ----------
START TRANSACTION;

DROP TEMPORARY TABLE IF EXISTS tmp_02d_ok;
CREATE TEMPORARY TABLE tmp_02d_ok AS
SELECT l.approval_id, l.report_id
FROM tmp_02d_links l
JOIN request_approval a ON a.id = l.approval_id AND a.request_id = l.request_id
                        AND a.report_id IS NULL AND a.approved = b'1'
JOIN request_report r ON r.id = l.report_id AND r.request_id = l.request_id AND r.latest = b'1'
WHERE NOT EXISTS (SELECT 1 FROM request_approval x WHERE x.report_id = l.report_id);

UPDATE request_approval a JOIN tmp_02d_ok o ON o.approval_id = a.id
SET a.report_id = o.report_id
WHERE a.report_id IS NULL;
SELECT ROW_COUNT() AS linked;

-- ---------- مراجعة قبل COMMIT ----------
SELECT a.id AS approval_id, a.request_id, a.report_id, r.request_id AS report_request
FROM request_approval a LEFT JOIN request_report r ON r.id = a.report_id
WHERE a.id IN (8, 24) ORDER BY a.id;
SELECT COUNT(*) AS approvals, SUM(report_id IS NOT NULL) AS linked_total, SUM(report_id IS NULL) AS still_null,
       (SELECT COUNT(*) FROM request_approval a JOIN request_report r ON r.id = a.report_id
        WHERE r.request_id <> a.request_id) AS wrong_request_links
FROM request_approval;
-- المتوقع أول مرة (بيانات 2026-12-17 بعد 02c): linked = 2، الموافقتان على (42) و (64)، still_null = 8، wrong_request_links = 0.
-- إن طابقت النتائج: COMMIT;   وإلا: ROLLBACK;
-- COMMIT;
