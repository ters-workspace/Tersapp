-- =====================================================================
-- Tears – 01: فهرس عدّ صور الاستلام (اختياري – أداء فقط)
-- إصلاح الاستلام لا يحتاج أي تغيير في المخطط. هذا الفهرس يسرّع الاستعلام:
--   SELECT COUNT(*) FROM request_image WHERE request_id = ? AND uploaded_at_status = 'RECEIVED'
-- إضافي فقط: لا يعدّل ولا يحذف بيانات. آمن للتكرار (لا يُنشأ مرتين).
-- التراجع: 01_receiving_images_index_rollback.sql
-- =====================================================================

SET @idx_exists := (
    SELECT COUNT(*) FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'request_image'
      AND index_name = 'idx_request_image_request_status'
);

SET @sql := IF(@idx_exists = 0,
    'CREATE INDEX idx_request_image_request_status ON request_image (request_id, uploaded_at_status)',
    'SELECT ''idx_request_image_request_status already exists – skipped'' AS info');

PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
