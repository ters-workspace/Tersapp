-- =====================================================================
-- Tears – 00: فحص المخطط والبيانات (قراءة فقط – لا يغيّر أي شيء)
-- شغّله أولًا على قاعدة tears_local وأرسل النتائج قبل تطبيق 01 و 02.
-- أسماء الجداول مأخوذة من الكيانات مع SpringPhysicalNamingStrategy الافتراضية.
-- =====================================================================

-- 1) أعمدة الجداول المعنية بدورة الاستلام والحالات
SELECT table_name, column_name, column_type, is_nullable, column_default
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name IN ('request_image', 'car_service_request', 'request_status_history',
                     'request_note', 'request_approval', 'payment_intents')
ORDER BY table_name, ordinal_position;

-- 2) الفهارس والقيود الفريدة الحالية
SELECT table_name, index_name, non_unique,
       GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns_in_index
FROM information_schema.statistics
WHERE table_schema = DATABASE()
  AND table_name IN ('request_image', 'request_approval', 'payment_intents')
GROUP BY table_name, index_name, non_unique
ORDER BY table_name, index_name;

-- 3) أعمدة الحالات المخزّنة كـ ENUM أصلي في MySQL
--    (Hibernate 6 ينشئ enum(...) ولا يعدّلها عند إضافة قيم جديدة للـ Java enum)
SELECT table_name, column_name, column_type
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND data_type = 'enum'
  AND table_name IN ('request_image', 'car_service_request', 'request_status_history', 'request_note')
ORDER BY table_name, column_name;

-- 4) عدد صور الاستلام المحفوظة لكل طلب ما زال في مرحلة الاستلام
SELECT r.id, r.order_number, r.staff_status,
       COUNT(i.id) AS saved_receiving_images
FROM car_service_request r
LEFT JOIN request_image i
       ON i.request_id = r.id AND i.uploaded_at_status = 'RECEIVED'
WHERE r.staff_status IN ('NEW', 'RECEIVED')
GROUP BY r.id, r.order_number, r.staff_status
ORDER BY r.staff_status, r.id;

-- 5) طلبات قديمة في RECEIVED بأقل من 5 صور (لن تستطيع بدء الفحص حتى تُستكمل الصور)
SELECT r.id, r.order_number, COUNT(i.id) AS saved_receiving_images
FROM car_service_request r
LEFT JOIN request_image i
       ON i.request_id = r.id AND i.uploaded_at_status = 'RECEIVED'
WHERE r.staff_status = 'RECEIVED'
GROUP BY r.id, r.order_number
HAVING COUNT(i.id) < 5;

-- 6) طلبات NEW لديها 5 صور أو أكثر بالفعل (يمكن إكمالها عبر receive/complete)
SELECT r.id, r.order_number, COUNT(i.id) AS saved_receiving_images
FROM car_service_request r
JOIN request_image i
  ON i.request_id = r.id AND i.uploaded_at_status = 'RECEIVED'
WHERE r.staff_status = 'NEW'
GROUP BY r.id, r.order_number
HAVING COUNT(i.id) >= 5;

-- 7) صور بدون ملف (لا يجب أن تُحتسب؛ المتوقع 0)
SELECT COUNT(*) AS images_without_url
FROM request_image
WHERE image_url IS NULL OR image_url = '';
