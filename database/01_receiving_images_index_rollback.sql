-- =====================================================================
-- Tears – تراجع 01: يزيل الفهرس الذي أنشأه 01 فقط.
-- إزالة فهرس لا تحذف أي بيانات. آمن للتكرار.
-- =====================================================================

SET @idx_exists := (
    SELECT COUNT(*) FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'request_image'
      AND index_name = 'idx_request_image_request_status'
);

SET @sql := IF(@idx_exists > 0,
    'ALTER TABLE request_image DROP INDEX idx_request_image_request_status',
    'SELECT ''idx_request_image_request_status not found – nothing to roll back'' AS info');

PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
