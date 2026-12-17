-- =====================================================================
-- Tears – 02b precheck (قراءة فقط): أساس ربط الموافقات القديمة بالتقارير (02c)
-- أعداد ومعرّفات فقط، بلا بيانات عملاء. يعمل قبل 02b وبعده (لا يقرأ report_id).
-- يمكن تشغيله بمستخدم SELECT فقط. احفظ نتيجته قبل 02c.
-- =====================================================================

-- 1) الموافقات حسب عدد تقارير الطلب. "1" يُربط آليًا في 02c (القاعدة أ).
SELECT rc.reports_for_request, COUNT(*) AS approvals
FROM request_approval a
JOIN (SELECT r.id, COUNT(rr.id) AS reports_for_request
      FROM car_service_request r
      LEFT JOIN request_report rr ON rr.request_id = r.id
      GROUP BY r.id) rc ON rc.id = a.request_id
GROUP BY rc.reports_for_request
ORDER BY rc.reports_for_request;

-- 2) للطلبات ذات أكثر من تقرير: عدد التقارير المرسلة والأخيرة (latest = 1 AND sent = 1).
--    "1" يُربط آليًا في 02c (القاعدة ب)؛ غير ذلك يحتاج قرارًا يدويًا.
SELECT lc.latest_sent_reports, COUNT(*) AS approvals
FROM request_approval a
JOIN (SELECT rr.request_id, COUNT(*) AS reports, SUM(rr.latest = b'1' AND rr.sent = b'1') AS latest_sent_reports
      FROM request_report rr GROUP BY rr.request_id) lc ON lc.request_id = a.request_id
WHERE lc.reports > 1
GROUP BY lc.latest_sent_reports
ORDER BY lc.latest_sent_reports;

-- 3) أكثر من موافقة لنفس الطلب (المتوقع 0 قبل 02b بسبب القيد الفريد القديم)
SELECT COUNT(*) AS requests_with_several_approvals
FROM (SELECT request_id FROM request_approval GROUP BY request_id HAVING COUNT(*) > 1) d;

-- 4) دفعات FINAL_PAYMENT القديمة (تبقى report_id = NULL؛ الكيان يسمح بذلك) – للعلم فقط
SELECT type, payment_status, COUNT(*) AS intents
FROM payment_intents
GROUP BY type, payment_status
ORDER BY type, payment_status;
