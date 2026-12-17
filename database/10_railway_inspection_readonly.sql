-- =====================================================================
-- Tears – 10: فحص قاعدة Railway الفعلية (قراءة فقط)
--
-- * الأوامر المسموحة في هذا الملف فقط: SELECT و START TRANSACTION READ ONLY و ROLLBACK.
--   المشغّل database/10_run_railway_inspection.ps1 يرفض تشغيل الملف إن وجد غير ذلك
--   (أو INTO / FOR UPDATE / LOCK / SLEEP ...).
-- * طبقات الحماية: مستخدم لا يملك إلا SELECT (يتحقق منه المشغّل عبر SHOW GRANTS)،
--   والجلسة تبدأ بـ SET SESSION TRANSACTION READ ONLY، وكل الفحص داخل
--   START TRANSACTION READ ONLY ينتهي بـ ROLLBACK.
-- * لا يقرأ أي صف من بيانات العملاء أو كلمات المرور أو الرموز: بنية فقط (information_schema)
--   وعدد الصفوف لكل قيمة من قيم pricing_status.
-- * كتل "-- @if-column جدول.عمود" ... "-- @end-if" يحذفها المشغّل إن لم يكن العمود موجودًا،
--   فيستمر الفحص بدل أن يتوقف بخطأ "Table doesn't exist".
-- =====================================================================
SELECT '#READ_ONLY' AS marker, @@session.transaction_read_only AS session_read_only;
START TRANSACTION READ ONLY;

SELECT '#SECTION server' AS s;
SELECT VERSION() AS version, @@sql_mode AS sql_mode,
       @@global.time_zone AS global_tz, @@session.time_zone AS session_tz,
       @@session.transaction_read_only AS session_read_only,
       @@character_set_database AS db_charset, @@collation_database AS db_collation,
       @@lower_case_table_names AS lower_case_table_names;

SELECT '#SECTION tables' AS s;
SELECT table_name, engine, row_format, table_collation
FROM information_schema.tables
WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'
ORDER BY table_name
LIMIT 100000;

SELECT '#SECTION columns' AS s;
SELECT table_name, column_name, column_type, is_nullable,
       IF(column_default IS NULL, 'NO', 'YES') AS has_default, extra
FROM information_schema.columns
WHERE table_schema = DATABASE()
ORDER BY table_name, ordinal_position
LIMIT 100000;

SELECT '#SECTION indexes' AS s;
SELECT table_name, index_name, non_unique,
       GROUP_CONCAT(column_name ORDER BY seq_in_index) AS cols
FROM information_schema.statistics
WHERE table_schema = DATABASE()
GROUP BY table_name, index_name, non_unique
ORDER BY table_name, index_name
LIMIT 100000;

SELECT '#SECTION foreign_keys' AS s;
SELECT k.table_name, k.constraint_name, GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position) AS cols,
       k.referenced_table_name, GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS ref_cols
FROM information_schema.key_column_usage k
WHERE k.table_schema = DATABASE() AND k.referenced_table_name IS NOT NULL
GROUP BY k.table_name, k.constraint_name, k.referenced_table_name
ORDER BY k.table_name, k.constraint_name
LIMIT 100000;

SELECT '#SECTION triggers' AS s;
SELECT trigger_name, event_object_table, action_timing, event_manipulation
FROM information_schema.triggers
WHERE trigger_schema = DATABASE()
ORDER BY event_object_table, trigger_name;

SELECT '#SECTION migration_log' AS s;
SELECT table_name FROM information_schema.tables
WHERE table_schema = DATABASE() AND table_name = 'tears_migration_log';

SELECT '#SECTION precheck09' AS s;
-- 1) الجداول الناقصة
SELECT e.tbl AS missing_table
FROM (
    SELECT 'appointment' AS tbl
    UNION ALL SELECT 'appointment_seq'
    UNION ALL SELECT 'car_brands'
    UNION ALL SELECT 'car_models'
    UNION ALL SELECT 'car_service_request'
    UNION ALL SELECT 'cars'
    UNION ALL SELECT 'chat_message'
    UNION ALL SELECT 'chat_room'
    UNION ALL SELECT 'coupon_balance_transactions'
    UNION ALL SELECT 'coupon_eligible_customers'
    UNION ALL SELECT 'coupon_usages'
    UNION ALL SELECT 'coupon_withdrawal_requests'
    UNION ALL SELECT 'coupons'
    UNION ALL SELECT 'customer_approval'
    UNION ALL SELECT 'customer_approval_seq'
    UNION ALL SELECT 'customers'
    UNION ALL SELECT 'employee'
    UNION ALL SELECT 'inspection_cycle'
    UNION ALL SELECT 'inspection_report'
    UNION ALL SELECT 'inspection_report_seq'
    UNION ALL SELECT 'location'
    UNION ALL SELECT 'message_status'
    UNION ALL SELECT 'notification'
    UNION ALL SELECT 'password_reset_token'
    UNION ALL SELECT 'payment_gateway_setting'
    UNION ALL SELECT 'payment_intent_part'
    UNION ALL SELECT 'payment_intents'
    UNION ALL SELECT 'payment_invoice'
    UNION ALL SELECT 'pricing_cycle'
    UNION ALL SELECT 'pricing_report'
    UNION ALL SELECT 'pricing_report_seq'
    UNION ALL SELECT 'purchase_task'
    UNION ALL SELECT 'refresh_tokens'
    UNION ALL SELECT 'repair_cycle'
    UNION ALL SELECT 'request_approval'
    UNION ALL SELECT 'request_assignment'
    UNION ALL SELECT 'request_assignment_seq'
    UNION ALL SELECT 'request_image'
    UNION ALL SELECT 'request_invoice'
    UNION ALL SELECT 'request_note'
    UNION ALL SELECT 'request_part'
    UNION ALL SELECT 'request_part_change'
    UNION ALL SELECT 'request_part_decision'
    UNION ALL SELECT 'request_report'
    UNION ALL SELECT 'request_review'
    UNION ALL SELECT 'request_status_history'
    UNION ALL SELECT 'request_status_history_seq'
    UNION ALL SELECT 'request_timeline'
    UNION ALL SELECT 'ticket'
    UNION ALL SELECT 'user_device'
    UNION ALL SELECT 'users'
    UNION ALL SELECT 'wallet'
    UNION ALL SELECT 'wallet_transaction'
    UNION ALL SELECT 'warranty_image'
    UNION ALL SELECT 'warranty_request'
    UNION ALL SELECT 'warranty_status_history'
) e
LEFT JOIN information_schema.tables t
       ON t.table_schema = DATABASE() AND CAST(t.table_name AS BINARY) = CAST(e.tbl AS BINARY)
WHERE t.table_name IS NULL
ORDER BY e.tbl;

-- 2) الأعمدة الناقصة (في الجداول الموجودة)
--    استعلام مستقل لكل جدول (بدل JOIN واحد ضخم مع information_schema كان يتجاوز MAX_JOIN_SIZE):
--    التصفية بـ table_name = '...' تستخدم فهرس قاموس البيانات، والمقارنة بالبايتات تبقي التطابق دقيقًا.
--    لا يُطبع شيء للجدول المكتمل أو غير الموجود (الجدول غير الموجود يظهر في القسم 1).
SELECT 'appointment' AS table_name, e.col AS missing_column
FROM (SELECT 'confirmed' AS col
      UNION ALL SELECT 'date' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'time' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'appointment'
                AND CAST(t.table_name AS BINARY) = CAST('appointment' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'appointment'
                                      AND CAST(c.table_name AS BINARY) = CAST('appointment' AS BINARY))
ORDER BY e.col;
SELECT 'appointment_seq' AS table_name, e.col AS missing_column
FROM (SELECT 'next_val' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'appointment_seq'
                AND CAST(t.table_name AS BINARY) = CAST('appointment_seq' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'appointment_seq'
                                      AND CAST(c.table_name AS BINARY) = CAST('appointment_seq' AS BINARY))
ORDER BY e.col;
SELECT 'car_brands' AS table_name, e.col AS missing_column
FROM (SELECT 'id' AS col
      UNION ALL SELECT 'logo_path' AS col
      UNION ALL SELECT 'name' AS col
      UNION ALL SELECT 'name_ar' AS col
      UNION ALL SELECT 'slug' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'car_brands'
                AND CAST(t.table_name AS BINARY) = CAST('car_brands' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'car_brands'
                                      AND CAST(c.table_name AS BINARY) = CAST('car_brands' AS BINARY))
ORDER BY e.col;
SELECT 'car_models' AS table_name, e.col AS missing_column
FROM (SELECT 'brand_id' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'image_path' AS col
      UNION ALL SELECT 'name' AS col
      UNION ALL SELECT 'name_ar' AS col
      UNION ALL SELECT 'slug' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'car_models'
                AND CAST(t.table_name AS BINARY) = CAST('car_models' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'car_models'
                                      AND CAST(c.table_name AS BINARY) = CAST('car_models' AS BINARY))
ORDER BY e.col;
SELECT 'car_service_request' AS table_name, e.col AS missing_column
FROM (SELECT 'appointment_date' AS col
      UNION ALL SELECT 'appointment_time' AS col
      UNION ALL SELECT 'assigned_pricing_id' AS col
      UNION ALL SELECT 'assigned_support_id' AS col
      UNION ALL SELECT 'assigned_technician_id' AS col
      UNION ALL SELECT 'cancellation_other_reason' AS col
      UNION ALL SELECT 'cancellation_reason' AS col
      UNION ALL SELECT 'car_id' AS col
      UNION ALL SELECT 'coupon_id' AS col
      UNION ALL SELECT 'coupon_valid' AS col
      UNION ALL SELECT 'created_at' AS col
      UNION ALL SELECT 'current_employee_id' AS col
      UNION ALL SELECT 'customer_id' AS col
      UNION ALL SELECT 'customer_selected_delivery' AS col
      UNION ALL SELECT 'customer_status' AS col
      UNION ALL SELECT 'delivered_at' AS col
      UNION ALL SELECT 'delivery_date' AS col
      UNION ALL SELECT 'delivery_location_id' AS col
      UNION ALL SELECT 'delivery_time' AS col
      UNION ALL SELECT 'discount' AS col
      UNION ALL SELECT 'estimated_price' AS col
      UNION ALL SELECT 'final_paid' AS col
      UNION ALL SELECT 'final_price' AS col
      UNION ALL SELECT 'final_transaction_id' AS col
      UNION ALL SELECT 'general_note' AS col
      UNION ALL SELECT 'hydraulic_truck' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'initial_paid' AS col
      UNION ALL SELECT 'initial_payment_amount' AS col
      UNION ALL SELECT 'initial_payment_amount_halalah' AS col
      UNION ALL SELECT 'initial_payment_method' AS col
      UNION ALL SELECT 'initial_payment_status' AS col
      UNION ALL SELECT 'initial_transaction_id' AS col
      UNION ALL SELECT 'inspection_at' AS col
      UNION ALL SELECT 'last_updated' AS col
      UNION ALL SELECT 'location_id' AS col
      UNION ALL SELECT 'next_payment_method' AS col
      UNION ALL SELECT 'next_payment_status' AS col
      UNION ALL SELECT 'order_number' AS col
      UNION ALL SELECT 'original_price' AS col
      UNION ALL SELECT 'parts_registered_at' AS col
      UNION ALL SELECT 'payment_id' AS col
      UNION ALL SELECT 'payment_method' AS col
      UNION ALL SELECT 'payment_status' AS col
      UNION ALL SELECT 'pricing_at' AS col
      UNION ALL SELECT 'pricing_completed_at' AS col
      UNION ALL SELECT 'pricing_message' AS col
      UNION ALL SELECT 'pricing_started_at' AS col
      UNION ALL SELECT 'pricing_status' AS col
      UNION ALL SELECT 'problem_description' AS col
      UNION ALL SELECT 'received_at' AS col
      UNION ALL SELECT 'received_image' AS col
      UNION ALL SELECT 'refund_amount_halalah' AS col
      UNION ALL SELECT 'refund_method' AS col
      UNION ALL SELECT 'refund_status' AS col
      UNION ALL SELECT 'refund_transaction_id' AS col
      UNION ALL SELECT 'refunded' AS col
      UNION ALL SELECT 'refunded_at' AS col
      UNION ALL SELECT 'remaining_amount' AS col
      UNION ALL SELECT 'repair_at' AS col
      UNION ALL SELECT 'report_generated_at' AS col
      UNION ALL SELECT 'report_sent_at' AS col
      UNION ALL SELECT 'report_written_at' AS col
      UNION ALL SELECT 'selected_pricing_id' AS col
      UNION ALL SELECT 'service_option' AS col
      UNION ALL SELECT 'staff_status' AS col
      UNION ALL SELECT 'stage' AS col
      UNION ALL SELECT 'testing_at' AS col
      UNION ALL SELECT 'vat_amount' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'car_service_request'
                AND CAST(t.table_name AS BINARY) = CAST('car_service_request' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request'
                                      AND CAST(c.table_name AS BINARY) = CAST('car_service_request' AS BINARY))
ORDER BY e.col;
SELECT 'cars' AS table_name, e.col AS missing_column
FROM (SELECT 'brand_id' AS col
      UNION ALL SELECT 'car_year' AS col
      UNION ALL SELECT 'customer_id' AS col
      UNION ALL SELECT 'deleted' AS col
      UNION ALL SELECT 'form_image_path' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'mileage' AS col
      UNION ALL SELECT 'model_id' AS col
      UNION ALL SELECT 'plate_number_arabic' AS col
      UNION ALL SELECT 'plate_number_english' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'cars'
                AND CAST(t.table_name AS BINARY) = CAST('cars' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'cars'
                                      AND CAST(c.table_name AS BINARY) = CAST('cars' AS BINARY))
ORDER BY e.col;
SELECT 'chat_message' AS table_name, e.col AS missing_column
FROM (SELECT 'chat_room_id' AS col
      UNION ALL SELECT 'created_at' AS col
      UNION ALL SELECT 'deleted' AS col
      UNION ALL SELECT 'file_name' AS col
      UNION ALL SELECT 'file_size' AS col
      UNION ALL SELECT 'file_url' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'message' AS col
      UNION ALL SELECT 'mine' AS col
      UNION ALL SELECT 'read_status' AS col
      UNION ALL SELECT 'sender_id' AS col
      UNION ALL SELECT 'type' AS col
      UNION ALL SELECT 'voice_duration' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'chat_message'
                AND CAST(t.table_name AS BINARY) = CAST('chat_message' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'chat_message'
                                      AND CAST(c.table_name AS BINARY) = CAST('chat_message' AS BINARY))
ORDER BY e.col;
SELECT 'chat_room' AS table_name, e.col AS missing_column
FROM (SELECT 'created_at' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'read_status' AS col
      UNION ALL SELECT 'status' AS col
      UNION ALL SELECT 'ticket_id' AS col
      UNION ALL SELECT 'user_one_id' AS col
      UNION ALL SELECT 'user_two_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'chat_room'
                AND CAST(t.table_name AS BINARY) = CAST('chat_room' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'chat_room'
                                      AND CAST(c.table_name AS BINARY) = CAST('chat_room' AS BINARY))
ORDER BY e.col;
SELECT 'coupon_balance_transactions' AS table_name, e.col AS missing_column
FROM (SELECT 'amount_halalah' AS col
      UNION ALL SELECT 'balance_kind' AS col
      UNION ALL SELECT 'coupon_id' AS col
      UNION ALL SELECT 'coupon_usage_id' AS col
      UNION ALL SELECT 'created_at' AS col
      UNION ALL SELECT 'customer_id' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'note' AS col
      UNION ALL SELECT 'reference' AS col
      UNION ALL SELECT 'type' AS col
      UNION ALL SELECT 'withdrawal_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'coupon_balance_transactions'
                AND CAST(t.table_name AS BINARY) = CAST('coupon_balance_transactions' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'coupon_balance_transactions'
                                      AND CAST(c.table_name AS BINARY) = CAST('coupon_balance_transactions' AS BINARY))
ORDER BY e.col;
SELECT 'coupon_eligible_customers' AS table_name, e.col AS missing_column
FROM (SELECT 'coupon_id' AS col
      UNION ALL SELECT 'customer_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'coupon_eligible_customers'
                AND CAST(t.table_name AS BINARY) = CAST('coupon_eligible_customers' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'coupon_eligible_customers'
                                      AND CAST(c.table_name AS BINARY) = CAST('coupon_eligible_customers' AS BINARY))
ORDER BY e.col;
SELECT 'coupon_usages' AS table_name, e.col AS missing_column
FROM (SELECT 'coupon_id' AS col
      UNION ALL SELECT 'customer_id' AS col
      UNION ALL SELECT 'discount_amount' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'paid_amount' AS col
      UNION ALL SELECT 'payment_ref' AS col
      UNION ALL SELECT 'payment_stage' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'used_at' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'coupon_usages'
                AND CAST(t.table_name AS BINARY) = CAST('coupon_usages' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'coupon_usages'
                                      AND CAST(c.table_name AS BINARY) = CAST('coupon_usages' AS BINARY))
ORDER BY e.col;
SELECT 'coupon_withdrawal_requests' AS table_name, e.col AS missing_column
FROM (SELECT 'admin_note' AS col
      UNION ALL SELECT 'amount_halalah' AS col
      UNION ALL SELECT 'created_at' AS col
      UNION ALL SELECT 'customer_id' AS col
      UNION ALL SELECT 'customer_note' AS col
      UNION ALL SELECT 'iban' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'payout_reference' AS col
      UNION ALL SELECT 'processed_at' AS col
      UNION ALL SELECT 'processed_by_user_id' AS col
      UNION ALL SELECT 'status' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'coupon_withdrawal_requests'
                AND CAST(t.table_name AS BINARY) = CAST('coupon_withdrawal_requests' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'coupon_withdrawal_requests'
                                      AND CAST(c.table_name AS BINARY) = CAST('coupon_withdrawal_requests' AS BINARY))
ORDER BY e.col;
SELECT 'coupons' AS table_name, e.col AS missing_column
FROM (SELECT 'activation_date' AS col
      UNION ALL SELECT 'active' AS col
      UNION ALL SELECT 'applicable_stage' AS col
      UNION ALL SELECT 'auto_activation_pending' AS col
      UNION ALL SELECT 'code' AS col
      UNION ALL SELECT 'coupon_type' AS col
      UNION ALL SELECT 'created_at' AS col
      UNION ALL SELECT 'customer_type' AS col
      UNION ALL SELECT 'description' AS col
      UNION ALL SELECT 'discount_percentage' AS col
      UNION ALL SELECT 'expiry_date' AS col
      UNION ALL SELECT 'fixed_discount' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'max_discount_amount' AS col
      UNION ALL SELECT 'minimum_order_price' AS col
      UNION ALL SELECT 'one_time_per_user' AS col
      UNION ALL SELECT 'owner_customer_id' AS col
      UNION ALL SELECT 'reward_type' AS col
      UNION ALL SELECT 'reward_value' AS col
      UNION ALL SELECT 'service_option' AS col
      UNION ALL SELECT 'title' AS col
      UNION ALL SELECT 'updated_at' AS col
      UNION ALL SELECT 'usage_limit' AS col
      UNION ALL SELECT 'used_count' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'coupons'
                AND CAST(t.table_name AS BINARY) = CAST('coupons' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'coupons'
                                      AND CAST(c.table_name AS BINARY) = CAST('coupons' AS BINARY))
ORDER BY e.col;
SELECT 'customer_approval' AS table_name, e.col AS missing_column
FROM (SELECT 'approved' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'rejected_parts' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'response_at' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'customer_approval'
                AND CAST(t.table_name AS BINARY) = CAST('customer_approval' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'customer_approval'
                                      AND CAST(c.table_name AS BINARY) = CAST('customer_approval' AS BINARY))
ORDER BY e.col;
SELECT 'customer_approval_seq' AS table_name, e.col AS missing_column
FROM (SELECT 'next_val' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'customer_approval_seq'
                AND CAST(t.table_name AS BINARY) = CAST('customer_approval_seq' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'customer_approval_seq'
                                      AND CAST(c.table_name AS BINARY) = CAST('customer_approval_seq' AS BINARY))
ORDER BY e.col;
SELECT 'customers' AS table_name, e.col AS missing_column
FROM (SELECT 'date_of_birth' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'user_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'customers'
                AND CAST(t.table_name AS BINARY) = CAST('customers' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'customers'
                                      AND CAST(c.table_name AS BINARY) = CAST('customers' AS BINARY))
ORDER BY e.col;
SELECT 'employee' AS table_name, e.col AS missing_column
FROM (SELECT 'city' AS col
      UNION ALL SELECT 'employee_code' AS col
      UNION ALL SELECT 'employee_role' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'job_title' AS col
      UNION ALL SELECT 'must_change_password' AS col
      UNION ALL SELECT 'user_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'employee'
                AND CAST(t.table_name AS BINARY) = CAST('employee' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'employee'
                                      AND CAST(c.table_name AS BINARY) = CAST('employee' AS BINARY))
ORDER BY e.col;
SELECT 'inspection_cycle' AS table_name, e.col AS missing_column
FROM (SELECT 'cycle_number' AS col
      UNION ALL SELECT 'ended_at' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'started_at' AS col
      UNION ALL SELECT 'started_by_employee_id' AS col
      UNION ALL SELECT 'trigger_reason' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'inspection_cycle'
                AND CAST(t.table_name AS BINARY) = CAST('inspection_cycle' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'inspection_cycle'
                                      AND CAST(c.table_name AS BINARY) = CAST('inspection_cycle' AS BINARY))
ORDER BY e.col;
SELECT 'inspection_report' AS table_name, e.col AS missing_column
FROM (SELECT 'created_at' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'image_url' AS col
      UNION ALL SELECT 'problems' AS col
      UNION ALL SELECT 'request_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'inspection_report'
                AND CAST(t.table_name AS BINARY) = CAST('inspection_report' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'inspection_report'
                                      AND CAST(c.table_name AS BINARY) = CAST('inspection_report' AS BINARY))
ORDER BY e.col;
SELECT 'inspection_report_seq' AS table_name, e.col AS missing_column
FROM (SELECT 'next_val' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'inspection_report_seq'
                AND CAST(t.table_name AS BINARY) = CAST('inspection_report_seq' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'inspection_report_seq'
                                      AND CAST(c.table_name AS BINARY) = CAST('inspection_report_seq' AS BINARY))
ORDER BY e.col;
SELECT 'location' AS table_name, e.col AS missing_column
FROM (SELECT 'address' AS col
      UNION ALL SELECT 'city' AS col
      UNION ALL SELECT 'customer_id' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'lat' AS col
      UNION ALL SELECT 'lng' AS col
      UNION ALL SELECT 'title' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'location'
                AND CAST(t.table_name AS BINARY) = CAST('location' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'location'
                                      AND CAST(c.table_name AS BINARY) = CAST('location' AS BINARY))
ORDER BY e.col;
SELECT 'message_status' AS table_name, e.col AS missing_column
FROM (SELECT 'id' AS col
      UNION ALL SELECT 'message_id' AS col
      UNION ALL SELECT 'read_at' AS col
      UNION ALL SELECT 'status' AS col
      UNION ALL SELECT 'user_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'message_status'
                AND CAST(t.table_name AS BINARY) = CAST('message_status' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'message_status'
                                      AND CAST(c.table_name AS BINARY) = CAST('message_status' AS BINARY))
ORDER BY e.col;
SELECT 'notification' AS table_name, e.col AS missing_column
FROM (SELECT 'action_type' AS col
      UNION ALL SELECT 'body' AS col
      UNION ALL SELECT 'body_en' AS col
      UNION ALL SELECT 'category' AS col
      UNION ALL SELECT 'created_at' AS col
      UNION ALL SELECT 'dedup_key' AS col
      UNION ALL SELECT 'entity_id' AS col
      UNION ALL SELECT 'entity_type' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'is_read' AS col
      UNION ALL SELECT 'read_at' AS col
      UNION ALL SELECT 'section' AS col
      UNION ALL SELECT 'template_key' AS col
      UNION ALL SELECT 'title' AS col
      UNION ALL SELECT 'title_en' AS col
      UNION ALL SELECT 'type' AS col
      UNION ALL SELECT 'user_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'notification'
                AND CAST(t.table_name AS BINARY) = CAST('notification' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'notification'
                                      AND CAST(c.table_name AS BINARY) = CAST('notification' AS BINARY))
ORDER BY e.col;
SELECT 'password_reset_token' AS table_name, e.col AS missing_column
FROM (SELECT 'expires_at' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'token' AS col
      UNION ALL SELECT 'used' AS col
      UNION ALL SELECT 'user_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'password_reset_token'
                AND CAST(t.table_name AS BINARY) = CAST('password_reset_token' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'password_reset_token'
                                      AND CAST(c.table_name AS BINARY) = CAST('password_reset_token' AS BINARY))
ORDER BY e.col;
SELECT 'payment_gateway_setting' AS table_name, e.col AS missing_column
FROM (SELECT 'api_key' AS col
      UNION ALL SELECT 'enabled' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'provider' AS col
      UNION ALL SELECT 'secret_key' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'payment_gateway_setting'
                AND CAST(t.table_name AS BINARY) = CAST('payment_gateway_setting' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_gateway_setting'
                                      AND CAST(c.table_name AS BINARY) = CAST('payment_gateway_setting' AS BINARY))
ORDER BY e.col;
SELECT 'payment_intent_part' AS table_name, e.col AS missing_column
FROM (SELECT 'created_at' AS col
      UNION ALL SELECT 'decision_id' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'legacy_source' AS col
      UNION ALL SELECT 'line_amount' AS col
      UNION ALL SELECT 'part_id' AS col
      UNION ALL SELECT 'payment_intent_id' AS col
      UNION ALL SELECT 'pricing_cycle_id' AS col
      UNION ALL SELECT 'report_id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'settled_at' AS col
      UNION ALL SELECT 'settled_part_id' AS col
      UNION ALL SELECT 'source_part_id' AS col
      UNION ALL SELECT 'status' AS col
      UNION ALL SELECT 'wallet_transaction_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'payment_intent_part'
                AND CAST(t.table_name AS BINARY) = CAST('payment_intent_part' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_intent_part'
                                      AND CAST(c.table_name AS BINARY) = CAST('payment_intent_part' AS BINARY))
ORDER BY e.col;
SELECT 'payment_intents' AS table_name, e.col AS missing_column
FROM (SELECT 'appointment_date' AS col
      UNION ALL SELECT 'appointment_time' AS col
      UNION ALL SELECT 'car_id' AS col
      UNION ALL SELECT 'checkout_url' AS col
      UNION ALL SELECT 'coupon_code' AS col
      UNION ALL SELECT 'coupon_valid' AS col
      UNION ALL SELECT 'created_at' AS col
      UNION ALL SELECT 'customer_id' AS col
      UNION ALL SELECT 'discount' AS col
      UNION ALL SELECT 'estimated_price' AS col
      UNION ALL SELECT 'expires_at' AS col
      UNION ALL SELECT 'given_id' AS col
      UNION ALL SELECT 'hydraulic_truck' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'initial_payment_amount' AS col
      UNION ALL SELECT 'initial_payment_amount_halalah' AS col
      UNION ALL SELECT 'initial_payment_method' AS col
      UNION ALL SELECT 'initial_payment_status' AS col
      UNION ALL SELECT 'invoice_id' AS col
      UNION ALL SELECT 'location_id' AS col
      UNION ALL SELECT 'next_payment_method' AS col
      UNION ALL SELECT 'next_payment_status' AS col
      UNION ALL SELECT 'original_price' AS col
      UNION ALL SELECT 'paid_at' AS col
      UNION ALL SELECT 'payment_id' AS col
      UNION ALL SELECT 'payment_method' AS col
      UNION ALL SELECT 'payment_status' AS col
      UNION ALL SELECT 'pricing_message' AS col
      UNION ALL SELECT 'problem_description' AS col
      UNION ALL SELECT 'remaining_amount' AS col
      UNION ALL SELECT 'report_id' AS col
      UNION ALL SELECT 'service_option' AS col
      UNION ALL SELECT 'service_request_id' AS col
      UNION ALL SELECT 'type' AS col
      UNION ALL SELECT 'vat_amount' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'payment_intents'
                AND CAST(t.table_name AS BINARY) = CAST('payment_intents' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_intents'
                                      AND CAST(c.table_name AS BINARY) = CAST('payment_intents' AS BINARY))
ORDER BY e.col;
SELECT 'payment_invoice' AS table_name, e.col AS missing_column
FROM (SELECT 'amount' AS col
      UNION ALL SELECT 'checkout_url' AS col
      UNION ALL SELECT 'created_at' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'payment_id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'status' AS col
      UNION ALL SELECT 'type' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'payment_invoice'
                AND CAST(t.table_name AS BINARY) = CAST('payment_invoice' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_invoice'
                                      AND CAST(c.table_name AS BINARY) = CAST('payment_invoice' AS BINARY))
ORDER BY e.col;
SELECT 'pricing_cycle' AS table_name, e.col AS missing_column
FROM (SELECT 'cycle_number' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'inspection_cycle_id' AS col
      UNION ALL SELECT 'priced_at' AS col
      UNION ALL SELECT 'pricing_employee_id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'sent_at' AS col
      UNION ALL SELECT 'started_at' AS col
      UNION ALL SELECT 'status' AS col
      UNION ALL SELECT 'technician_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'pricing_cycle'
                AND CAST(t.table_name AS BINARY) = CAST('pricing_cycle' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'pricing_cycle'
                                      AND CAST(c.table_name AS BINARY) = CAST('pricing_cycle' AS BINARY))
ORDER BY e.col;
SELECT 'pricing_report' AS table_name, e.col AS missing_column
FROM (SELECT 'id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'sent_at' AS col
      UNION ALL SELECT 'total_labor' AS col
      UNION ALL SELECT 'total_parts' AS col
      UNION ALL SELECT 'total_price' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'pricing_report'
                AND CAST(t.table_name AS BINARY) = CAST('pricing_report' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'pricing_report'
                                      AND CAST(c.table_name AS BINARY) = CAST('pricing_report' AS BINARY))
ORDER BY e.col;
SELECT 'pricing_report_seq' AS table_name, e.col AS missing_column
FROM (SELECT 'next_val' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'pricing_report_seq'
                AND CAST(t.table_name AS BINARY) = CAST('pricing_report_seq' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'pricing_report_seq'
                                      AND CAST(c.table_name AS BINARY) = CAST('pricing_report_seq' AS BINARY))
ORDER BY e.col;
SELECT 'purchase_task' AS table_name, e.col AS missing_column
FROM (SELECT 'completed_at' AS col
      UNION ALL SELECT 'completed_by_employee_id' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'note' AS col
      UNION ALL SELECT 'pricing_cycle_id' AS col
      UNION ALL SELECT 'pricing_employee_id' AS col
      UNION ALL SELECT 'report_id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'sent_at' AS col
      UNION ALL SELECT 'technician_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'purchase_task'
                AND CAST(t.table_name AS BINARY) = CAST('purchase_task' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'purchase_task'
                                      AND CAST(c.table_name AS BINARY) = CAST('purchase_task' AS BINARY))
ORDER BY e.col;
SELECT 'refresh_tokens' AS table_name, e.col AS missing_column
FROM (SELECT 'created_at' AS col
      UNION ALL SELECT 'expires_at' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'revoked' AS col
      UNION ALL SELECT 'token' AS col
      UNION ALL SELECT 'user_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'refresh_tokens'
                AND CAST(t.table_name AS BINARY) = CAST('refresh_tokens' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'refresh_tokens'
                                      AND CAST(c.table_name AS BINARY) = CAST('refresh_tokens' AS BINARY))
ORDER BY e.col;
SELECT 'repair_cycle' AS table_name, e.col AS missing_column
FROM (SELECT 'cycle_number' AS col
      UNION ALL SELECT 'end_reason' AS col
      UNION ALL SELECT 'ended_at' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'purchase_task_id' AS col
      UNION ALL SELECT 'report_id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'started_at' AS col
      UNION ALL SELECT 'technician_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'repair_cycle'
                AND CAST(t.table_name AS BINARY) = CAST('repair_cycle' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'repair_cycle'
                                      AND CAST(c.table_name AS BINARY) = CAST('repair_cycle' AS BINARY))
ORDER BY e.col;
SELECT 'request_approval' AS table_name, e.col AS missing_column
FROM (SELECT 'approved' AS col
      UNION ALL SELECT 'customer_note' AS col
      UNION ALL SELECT 'decision_at' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'modification_requested_at' AS col
      UNION ALL SELECT 'report_id' AS col
      UNION ALL SELECT 'request_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'request_approval'
                AND CAST(t.table_name AS BINARY) = CAST('request_approval' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'request_approval'
                                      AND CAST(c.table_name AS BINARY) = CAST('request_approval' AS BINARY))
ORDER BY e.col;
SELECT 'request_assignment' AS table_name, e.col AS missing_column
FROM (SELECT 'assigned_at' AS col
      UNION ALL SELECT 'employee_id' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'status' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'request_assignment'
                AND CAST(t.table_name AS BINARY) = CAST('request_assignment' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'request_assignment'
                                      AND CAST(c.table_name AS BINARY) = CAST('request_assignment' AS BINARY))
ORDER BY e.col;
SELECT 'request_assignment_seq' AS table_name, e.col AS missing_column
FROM (SELECT 'next_val' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'request_assignment_seq'
                AND CAST(t.table_name AS BINARY) = CAST('request_assignment_seq' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'request_assignment_seq'
                                      AND CAST(c.table_name AS BINARY) = CAST('request_assignment_seq' AS BINARY))
ORDER BY e.col;
SELECT 'request_image' AS table_name, e.col AS missing_column
FROM (SELECT 'id' AS col
      UNION ALL SELECT 'image_url' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'uploaded_at' AS col
      UNION ALL SELECT 'uploaded_at_status' AS col
      UNION ALL SELECT 'visible_to_customer' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'request_image'
                AND CAST(t.table_name AS BINARY) = CAST('request_image' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'request_image'
                                      AND CAST(c.table_name AS BINARY) = CAST('request_image' AS BINARY))
ORDER BY e.col;
SELECT 'request_invoice' AS table_name, e.col AS missing_column
FROM (SELECT 'content_sha256' AS col
      UNION ALL SELECT 'content_type' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'invoice_type' AS col
      UNION ALL SELECT 'note' AS col
      UNION ALL SELECT 'original_name' AS col
      UNION ALL SELECT 'purchase_task_id' AS col
      UNION ALL SELECT 'repair_cycle_id' AS col
      UNION ALL SELECT 'report_id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'size_bytes' AS col
      UNION ALL SELECT 'storage_key' AS col
      UNION ALL SELECT 'uploaded_at' AS col
      UNION ALL SELECT 'uploaded_by_employee_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'request_invoice'
                AND CAST(t.table_name AS BINARY) = CAST('request_invoice' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'request_invoice'
                                      AND CAST(c.table_name AS BINARY) = CAST('request_invoice' AS BINARY))
ORDER BY e.col;
SELECT 'request_note' AS table_name, e.col AS missing_column
FROM (SELECT 'created_at' AS col
      UNION ALL SELECT 'customer_id' AS col
      UNION ALL SELECT 'employee_id' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'note' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'request_status' AS col
      UNION ALL SELECT 'type' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'request_note'
                AND CAST(t.table_name AS BINARY) = CAST('request_note' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'request_note'
                                      AND CAST(c.table_name AS BINARY) = CAST('request_note' AS BINARY))
ORDER BY e.col;
SELECT 'request_part' AS table_name, e.col AS missing_column
FROM (SELECT 'final_price' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'labor_cost' AS col
      UNION ALL SELECT 'name' AS col
      UNION ALL SELECT 'notes' AS col
      UNION ALL SELECT 'priced' AS col
      UNION ALL SELECT 'quantity' AS col
      UNION ALL SELECT 'report_id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'source_part_id' AS col
      UNION ALL SELECT 'type' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'request_part'
                AND CAST(t.table_name AS BINARY) = CAST('request_part' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'request_part'
                                      AND CAST(c.table_name AS BINARY) = CAST('request_part' AS BINARY))
ORDER BY e.col;
SELECT 'request_part_change' AS table_name, e.col AS missing_column
FROM (SELECT 'action' AS col
      UNION ALL SELECT 'changed_at' AS col
      UNION ALL SELECT 'changed_by' AS col
      UNION ALL SELECT 'changed_by_role' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'new_value' AS col
      UNION ALL SELECT 'old_value' AS col
      UNION ALL SELECT 'part_id' AS col
      UNION ALL SELECT 'pricing_cycle_id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'request_status' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'request_part_change'
                AND CAST(t.table_name AS BINARY) = CAST('request_part_change' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'request_part_change'
                                      AND CAST(c.table_name AS BINARY) = CAST('request_part_change' AS BINARY))
ORDER BY e.col;
SELECT 'request_part_decision' AS table_name, e.col AS missing_column
FROM (SELECT 'customer_id' AS col
      UNION ALL SELECT 'decided_at' AS col
      UNION ALL SELECT 'decision' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'note' AS col
      UNION ALL SELECT 'part_id' AS col
      UNION ALL SELECT 'pricing_cycle_id' AS col
      UNION ALL SELECT 'report_id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'source_part_id' AS col
      UNION ALL SELECT 'updated_at' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'request_part_decision'
                AND CAST(t.table_name AS BINARY) = CAST('request_part_decision' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'request_part_decision'
                                      AND CAST(c.table_name AS BINARY) = CAST('request_part_decision' AS BINARY))
ORDER BY e.col;
SELECT 'request_report' AS table_name, e.col AS missing_column
FROM (SELECT 'created_at' AS col
      UNION ALL SELECT 'created_by_id' AS col
      UNION ALL SELECT 'discount_amount' AS col
      UNION ALL SELECT 'grand_total' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'latest' AS col
      UNION ALL SELECT 'pricing_cycle_id' AS col
      UNION ALL SELECT 'report_number' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'sent' AS col
      UNION ALL SELECT 'sent_at' AS col
      UNION ALL SELECT 'sent_by_id' AS col
      UNION ALL SELECT 'subtotal' AS col
      UNION ALL SELECT 'vat_amount' AS col
      UNION ALL SELECT 'version' AS col
      UNION ALL SELECT 'version_type' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'request_report'
                AND CAST(t.table_name AS BINARY) = CAST('request_report' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'request_report'
                                      AND CAST(c.table_name AS BINARY) = CAST('request_report' AS BINARY))
ORDER BY e.col;
SELECT 'request_review' AS table_name, e.col AS missing_column
FROM (SELECT 'comment' AS col
      UNION ALL SELECT 'created_at' AS col
      UNION ALL SELECT 'customer_id' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'rating' AS col
      UNION ALL SELECT 'request_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'request_review'
                AND CAST(t.table_name AS BINARY) = CAST('request_review' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'request_review'
                                      AND CAST(c.table_name AS BINARY) = CAST('request_review' AS BINARY))
ORDER BY e.col;
SELECT 'request_status_history' AS table_name, e.col AS missing_column
FROM (SELECT 'change_reason' AS col
      UNION ALL SELECT 'changed_at' AS col
      UNION ALL SELECT 'changed_by' AS col
      UNION ALL SELECT 'changed_by_role' AS col
      UNION ALL SELECT 'customer_status' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'previous_staff_status' AS col
      UNION ALL SELECT 'pricing_status' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'staff_status' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'request_status_history'
                AND CAST(t.table_name AS BINARY) = CAST('request_status_history' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'request_status_history'
                                      AND CAST(c.table_name AS BINARY) = CAST('request_status_history' AS BINARY))
ORDER BY e.col;
SELECT 'request_status_history_seq' AS table_name, e.col AS missing_column
FROM (SELECT 'next_val' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'request_status_history_seq'
                AND CAST(t.table_name AS BINARY) = CAST('request_status_history_seq' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'request_status_history_seq'
                                      AND CAST(c.table_name AS BINARY) = CAST('request_status_history_seq' AS BINARY))
ORDER BY e.col;
SELECT 'request_timeline' AS table_name, e.col AS missing_column
FROM (SELECT 'created_at' AS col
      UNION ALL SELECT 'description' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'title' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'request_timeline'
                AND CAST(t.table_name AS BINARY) = CAST('request_timeline' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'request_timeline'
                                      AND CAST(c.table_name AS BINARY) = CAST('request_timeline' AS BINARY))
ORDER BY e.col;
SELECT 'ticket' AS table_name, e.col AS missing_column
FROM (SELECT 'accepted_at' AS col
      UNION ALL SELECT 'accepted_by_customer_service' AS col
      UNION ALL SELECT 'assigned_support_id' AS col
      UNION ALL SELECT 'created_at' AS col
      UNION ALL SELECT 'created_by_employee_id' AS col
      UNION ALL SELECT 'customer_id' AS col
      UNION ALL SELECT 'description' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'location_id' AS col
      UNION ALL SELECT 'part_id' AS col
      UNION ALL SELECT 'plate_arabic' AS col
      UNION ALL SELECT 'plate_english' AS col
      UNION ALL SELECT 'priority' AS col
      UNION ALL SELECT 'problem_type' AS col
      UNION ALL SELECT 'report_id' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'service_option' AS col
      UNION ALL SELECT 'solved_at' AS col
      UNION ALL SELECT 'status' AS col
      UNION ALL SELECT 'ticket_number' AS col
      UNION ALL SELECT 'updated_at' AS col
      UNION ALL SELECT 'warranty_request_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'ticket'
                AND CAST(t.table_name AS BINARY) = CAST('ticket' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'ticket'
                                      AND CAST(c.table_name AS BINARY) = CAST('ticket' AS BINARY))
ORDER BY e.col;
SELECT 'user_device' AS table_name, e.col AS missing_column
FROM (SELECT 'active' AS col
      UNION ALL SELECT 'created_at' AS col
      UNION ALL SELECT 'device_type' AS col
      UNION ALL SELECT 'fcm_token' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'last_seen' AS col
      UNION ALL SELECT 'updated_at' AS col
      UNION ALL SELECT 'user_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'user_device'
                AND CAST(t.table_name AS BINARY) = CAST('user_device' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'user_device'
                                      AND CAST(c.table_name AS BINARY) = CAST('user_device' AS BINARY))
ORDER BY e.col;
SELECT 'users' AS table_name, e.col AS missing_column
FROM (SELECT 'created_at' AS col
      UNION ALL SELECT 'email' AS col
      UNION ALL SELECT 'full_name' AS col
      UNION ALL SELECT 'full_name_ar' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'notifications_enabled' AS col
      UNION ALL SELECT 'password' AS col
      UNION ALL SELECT 'pending_phone_number' AS col
      UNION ALL SELECT 'phone_number' AS col
      UNION ALL SELECT 'role' AS col
      UNION ALL SELECT 'status' AS col
      UNION ALL SELECT 'test_pricing_id' AS col
      UNION ALL SELECT 'test_technician_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'users'
                AND CAST(t.table_name AS BINARY) = CAST('users' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'users'
                                      AND CAST(c.table_name AS BINARY) = CAST('users' AS BINARY))
ORDER BY e.col;
SELECT 'wallet' AS table_name, e.col AS missing_column
FROM (SELECT 'balance' AS col
      UNION ALL SELECT 'created_at' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'user_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'wallet'
                AND CAST(t.table_name AS BINARY) = CAST('wallet' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'wallet'
                                      AND CAST(c.table_name AS BINARY) = CAST('wallet' AS BINARY))
ORDER BY e.col;
SELECT 'wallet_transaction' AS table_name, e.col AS missing_column
FROM (SELECT 'amount' AS col
      UNION ALL SELECT 'created_at' AS col
      UNION ALL SELECT 'description' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'payment_method' AS col
      UNION ALL SELECT 'reference_number' AS col
      UNION ALL SELECT 'type' AS col
      UNION ALL SELECT 'wallet_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'wallet_transaction'
                AND CAST(t.table_name AS BINARY) = CAST('wallet_transaction' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'wallet_transaction'
                                      AND CAST(c.table_name AS BINARY) = CAST('wallet_transaction' AS BINARY))
ORDER BY e.col;
SELECT 'warranty_image' AS table_name, e.col AS missing_column
FROM (SELECT 'id' AS col
      UNION ALL SELECT 'image_url' AS col
      UNION ALL SELECT 'type' AS col
      UNION ALL SELECT 'warranty_request_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'warranty_image'
                AND CAST(t.table_name AS BINARY) = CAST('warranty_image' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'warranty_image'
                                      AND CAST(c.table_name AS BINARY) = CAST('warranty_image' AS BINARY))
ORDER BY e.col;
SELECT 'warranty_request' AS table_name, e.col AS missing_column
FROM (SELECT 'approved_at' AS col
      UNION ALL SELECT 'approved_by_id' AS col
      UNION ALL SELECT 'assigned_technician_id' AS col
      UNION ALL SELECT 'created_at' AS col
      UNION ALL SELECT 'customer_id' AS col
      UNION ALL SELECT 'customer_status' AS col
      UNION ALL SELECT 'delivered_at' AS col
      UNION ALL SELECT 'delivery_date' AS col
      UNION ALL SELECT 'delivery_location_id' AS col
      UNION ALL SELECT 'delivery_time' AS col
      UNION ALL SELECT 'description' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'receiving_date' AS col
      UNION ALL SELECT 'receiving_location_id' AS col
      UNION ALL SELECT 'receiving_time' AS col
      UNION ALL SELECT 'reject_reason' AS col
      UNION ALL SELECT 'repair_completed_at' AS col
      UNION ALL SELECT 'repair_started_at' AS col
      UNION ALL SELECT 'request_id' AS col
      UNION ALL SELECT 'status' AS col
      UNION ALL SELECT 'ticket_id' AS col
      UNION ALL SELECT 'updated_at' AS col
      UNION ALL SELECT 'vehicle_received' AS col
      UNION ALL SELECT 'warranty_eligibility' AS col
      UNION ALL SELECT 'warranty_reason' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'warranty_request'
                AND CAST(t.table_name AS BINARY) = CAST('warranty_request' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'warranty_request'
                                      AND CAST(c.table_name AS BINARY) = CAST('warranty_request' AS BINARY))
ORDER BY e.col;
SELECT 'warranty_status_history' AS table_name, e.col AS missing_column
FROM (SELECT 'changed_at' AS col
      UNION ALL SELECT 'changed_by_employee_id' AS col
      UNION ALL SELECT 'customer_status' AS col
      UNION ALL SELECT 'employee_status' AS col
      UNION ALL SELECT 'id' AS col
      UNION ALL SELECT 'warranty_request_id' AS col) e
WHERE EXISTS (SELECT 1 FROM information_schema.tables t
              WHERE t.table_schema = DATABASE() AND t.table_name = 'warranty_status_history'
                AND CAST(t.table_name AS BINARY) = CAST('warranty_status_history' AS BINARY))
  AND CAST(e.col AS BINARY) NOT IN (SELECT CAST(c.column_name AS BINARY) FROM information_schema.columns c
                                    WHERE c.table_schema = DATABASE() AND c.table_name = 'warranty_status_history'
                                      AND CAST(c.table_name AS BINARY) = CAST('warranty_status_history' AS BINARY))
ORDER BY e.col;

-- 3) أعمدة الـ Enum (EnumType.STRING) التي لا تقبل كل قيم الكود
--    استعلام مستقل لكل عمود: صف واحد من information_schema.columns مع قائمة قيم Java لذلك العمود فقط.
--    لا يُطبع شيء إن كان العمود يقبل كل القيم أو كان غير موجود (العمود غير الموجود يظهر في القسم 2).
-- مطابقة دقيقة وحساسة لحالة الأحرف: column_type = enum('A','B') يتحول إلى ,'A','B',
-- ويُبحث عن ,'VALUE', كاملًا (لا تطابق جزئي مثل 'PRICE' داخل 'PRICED')، بمقارنة بايتات.
-- قيمة بحالة أحرف مختلفة في القاعدة (مثل 'new') تظهر هنا: MySQL يقبل 'NEW' لكنه يعيدها 'new'
-- فيفشل Enum.valueOf في Java عند القراءة.
SELECT 'car_service_request' AS table_name, 'customer_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'CANCELED' AS val
      UNION ALL SELECT 'CAR_INSPECTION' AS val
      UNION ALL SELECT 'CAR_RECEIVED' AS val
      UNION ALL SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'PAYMENT_PENDING' AS val
      UNION ALL SELECT 'READY_FOR_DELIVERY' AS val
      UNION ALL SELECT 'REQUEST_CREATED' AS val
      UNION ALL SELECT 'UNDER_REPAIR' AS val
      UNION ALL SELECT 'WAITING_APPROVAL' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request' AND c.column_name = 'customer_status'
  AND CAST(c.table_name AS BINARY) = CAST('car_service_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('customer_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'car_service_request' AS table_name, 'initial_payment_method' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'APPLE_PAY' AS val
      UNION ALL SELECT 'BASITAH' AS val
      UNION ALL SELECT 'COUPON' AS val
      UNION ALL SELECT 'MADA' AS val
      UNION ALL SELECT 'TABBY' AS val
      UNION ALL SELECT 'TAMARA' AS val
      UNION ALL SELECT 'VISA' AS val
      UNION ALL SELECT 'WALLET' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request' AND c.column_name = 'initial_payment_method'
  AND CAST(c.table_name AS BINARY) = CAST('car_service_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('initial_payment_method' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'car_service_request' AS table_name, 'initial_payment_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'EXPIRED' AS val
      UNION ALL SELECT 'FAILED' AS val
      UNION ALL SELECT 'INITIATED' AS val
      UNION ALL SELECT 'PAID' AS val
      UNION ALL SELECT 'PENDING' AS val
      UNION ALL SELECT 'REFUNDED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request' AND c.column_name = 'initial_payment_status'
  AND CAST(c.table_name AS BINARY) = CAST('car_service_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('initial_payment_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'car_service_request' AS table_name, 'next_payment_method' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'APPLE_PAY' AS val
      UNION ALL SELECT 'BASITAH' AS val
      UNION ALL SELECT 'COUPON' AS val
      UNION ALL SELECT 'MADA' AS val
      UNION ALL SELECT 'TABBY' AS val
      UNION ALL SELECT 'TAMARA' AS val
      UNION ALL SELECT 'VISA' AS val
      UNION ALL SELECT 'WALLET' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request' AND c.column_name = 'next_payment_method'
  AND CAST(c.table_name AS BINARY) = CAST('car_service_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('next_payment_method' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'car_service_request' AS table_name, 'next_payment_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'EXPIRED' AS val
      UNION ALL SELECT 'FAILED' AS val
      UNION ALL SELECT 'INITIATED' AS val
      UNION ALL SELECT 'PAID' AS val
      UNION ALL SELECT 'PENDING' AS val
      UNION ALL SELECT 'REFUNDED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request' AND c.column_name = 'next_payment_status'
  AND CAST(c.table_name AS BINARY) = CAST('car_service_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('next_payment_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'car_service_request' AS table_name, 'payment_method' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'APPLE_PAY' AS val
      UNION ALL SELECT 'BASITAH' AS val
      UNION ALL SELECT 'COUPON' AS val
      UNION ALL SELECT 'MADA' AS val
      UNION ALL SELECT 'TABBY' AS val
      UNION ALL SELECT 'TAMARA' AS val
      UNION ALL SELECT 'VISA' AS val
      UNION ALL SELECT 'WALLET' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request' AND c.column_name = 'payment_method'
  AND CAST(c.table_name AS BINARY) = CAST('car_service_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('payment_method' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'car_service_request' AS table_name, 'payment_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'EXPIRED' AS val
      UNION ALL SELECT 'FAILED' AS val
      UNION ALL SELECT 'INITIATED' AS val
      UNION ALL SELECT 'PAID' AS val
      UNION ALL SELECT 'PENDING' AS val
      UNION ALL SELECT 'REFUNDED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request' AND c.column_name = 'payment_status'
  AND CAST(c.table_name AS BINARY) = CAST('car_service_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('payment_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'car_service_request' AS table_name, 'pricing_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DUNE' AS val
      UNION ALL SELECT 'NEW' AS val
      UNION ALL SELECT 'PRICED' AS val
      UNION ALL SELECT 'PRICING' AS val
      UNION ALL SELECT 'PURCHASING' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request' AND c.column_name = 'pricing_status'
  AND CAST(c.table_name AS BINARY) = CAST('car_service_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('pricing_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'car_service_request' AS table_name, 'refund_method' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ORIGINAL_PAYMENT_METHOD' AS val
      UNION ALL SELECT 'WALLET' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request' AND c.column_name = 'refund_method'
  AND CAST(c.table_name AS BINARY) = CAST('car_service_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('refund_method' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'car_service_request' AS table_name, 'refund_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'FAILED' AS val
      UNION ALL SELECT 'NOT_REFUNDED' AS val
      UNION ALL SELECT 'PROCESSING' AS val
      UNION ALL SELECT 'REFUNDED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request' AND c.column_name = 'refund_status'
  AND CAST(c.table_name AS BINARY) = CAST('car_service_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('refund_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'car_service_request' AS table_name, 'service_option' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ALL' AS val
      UNION ALL SELECT 'BODY_PAINT' AS val
      UNION ALL SELECT 'ELECTRONIC_CHECK' AS val
      UNION ALL SELECT 'FULL_MAINTENANCE' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request' AND c.column_name = 'service_option'
  AND CAST(c.table_name AS BINARY) = CAST('car_service_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('service_option' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'car_service_request' AS table_name, 'staff_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'DELIVERY_IN_PROGRESS' AS val
      UNION ALL SELECT 'INSPECTION_IN_PROGRESS' AS val
      UNION ALL SELECT 'NEW' AS val
      UNION ALL SELECT 'PARTS_REGISTERING' AS val
      UNION ALL SELECT 'PRICING' AS val
      UNION ALL SELECT 'PURCHASING' AS val
      UNION ALL SELECT 'RECEIVED' AS val
      UNION ALL SELECT 'REPAIRING' AS val
      UNION ALL SELECT 'REPORT_WRITING' AS val
      UNION ALL SELECT 'TESTING' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request' AND c.column_name = 'staff_status'
  AND CAST(c.table_name AS BINARY) = CAST('car_service_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('staff_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'car_service_request' AS table_name, 'stage' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ASSIGNED' AS val
      UNION ALL SELECT 'CANCELLED' AS val
      UNION ALL SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'INSPECTION_IN_PROGRESS' AS val
      UNION ALL SELECT 'NEW_REQUEST' AS val
      UNION ALL SELECT 'PARTS_REGISTERING' AS val
      UNION ALL SELECT 'PRICING' AS val
      UNION ALL SELECT 'READY' AS val
      UNION ALL SELECT 'RECEIVED' AS val
      UNION ALL SELECT 'REPAIRING' AS val
      UNION ALL SELECT 'REPORT_WRITING' AS val
      UNION ALL SELECT 'TESTING' AS val
      UNION ALL SELECT 'WAITING_APPROVAL' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request' AND c.column_name = 'stage'
  AND CAST(c.table_name AS BINARY) = CAST('car_service_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('stage' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'chat_message' AS table_name, 'read_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'READ' AS val
      UNION ALL SELECT 'SENT' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'chat_message' AND c.column_name = 'read_status'
  AND CAST(c.table_name AS BINARY) = CAST('chat_message' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('read_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'chat_message' AS table_name, 'type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'FILE' AS val
      UNION ALL SELECT 'IMAGE' AS val
      UNION ALL SELECT 'SYSTEM' AS val
      UNION ALL SELECT 'TEXT' AS val
      UNION ALL SELECT 'VOICE' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'chat_message' AND c.column_name = 'type'
  AND CAST(c.table_name AS BINARY) = CAST('chat_message' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'chat_room' AS table_name, 'read_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'READ' AS val
      UNION ALL SELECT 'SENT' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'chat_room' AND c.column_name = 'read_status'
  AND CAST(c.table_name AS BINARY) = CAST('chat_room' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('read_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'chat_room' AS table_name, 'status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'CLOSED' AS val
      UNION ALL SELECT 'OPEN' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'chat_room' AND c.column_name = 'status'
  AND CAST(c.table_name AS BINARY) = CAST('chat_room' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'coupon_balance_transactions' AS table_name, 'balance_kind' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'FRIENDS_FAMILY' AS val
      UNION ALL SELECT 'GENERAL' AS val
      UNION ALL SELECT 'MARKETING' AS val
      UNION ALL SELECT 'PERSONAL' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'coupon_balance_transactions' AND c.column_name = 'balance_kind'
  AND CAST(c.table_name AS BINARY) = CAST('coupon_balance_transactions' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('balance_kind' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'coupon_balance_transactions' AS table_name, 'type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'EARNED' AS val
      UNION ALL SELECT 'TRANSFERRED_TO_WALLET' AS val
      UNION ALL SELECT 'WITHDRAWAL_REQUESTED' AS val
      UNION ALL SELECT 'WITHDRAWAL_RETURNED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'coupon_balance_transactions' AND c.column_name = 'type'
  AND CAST(c.table_name AS BINARY) = CAST('coupon_balance_transactions' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'coupon_usages' AS table_name, 'payment_stage' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'BOTH' AS val
      UNION ALL SELECT 'REPORT' AS val
      UNION ALL SELECT 'SERVICE' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'coupon_usages' AND c.column_name = 'payment_stage'
  AND CAST(c.table_name AS BINARY) = CAST('coupon_usages' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('payment_stage' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'coupon_withdrawal_requests' AS table_name, 'status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'PAID' AS val
      UNION ALL SELECT 'PENDING' AS val
      UNION ALL SELECT 'REJECTED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'coupon_withdrawal_requests' AND c.column_name = 'status'
  AND CAST(c.table_name AS BINARY) = CAST('coupon_withdrawal_requests' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'coupons' AS table_name, 'applicable_stage' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'BOTH' AS val
      UNION ALL SELECT 'REPORT' AS val
      UNION ALL SELECT 'SERVICE' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'coupons' AND c.column_name = 'applicable_stage'
  AND CAST(c.table_name AS BINARY) = CAST('coupons' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('applicable_stage' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'coupons' AS table_name, 'coupon_type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'FRIENDS_FAMILY' AS val
      UNION ALL SELECT 'GENERAL' AS val
      UNION ALL SELECT 'MARKETING' AS val
      UNION ALL SELECT 'PERSONAL' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'coupons' AND c.column_name = 'coupon_type'
  AND CAST(c.table_name AS BINARY) = CAST('coupons' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('coupon_type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'coupons' AS table_name, 'customer_type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ALL_CUSTOMERS' AS val
      UNION ALL SELECT 'EXISTING_CUSTOMERS' AS val
      UNION ALL SELECT 'NEW_CUSTOMERS' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'coupons' AND c.column_name = 'customer_type'
  AND CAST(c.table_name AS BINARY) = CAST('coupons' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('customer_type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'coupons' AS table_name, 'reward_type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'FIXED' AS val
      UNION ALL SELECT 'PERCENTAGE' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'coupons' AND c.column_name = 'reward_type'
  AND CAST(c.table_name AS BINARY) = CAST('coupons' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('reward_type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'coupons' AS table_name, 'service_option' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ALL' AS val
      UNION ALL SELECT 'BODY_PAINT' AS val
      UNION ALL SELECT 'ELECTRONIC_CHECK' AS val
      UNION ALL SELECT 'FULL_MAINTENANCE' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'coupons' AND c.column_name = 'service_option'
  AND CAST(c.table_name AS BINARY) = CAST('coupons' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('service_option' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'employee' AS table_name, 'city' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'JEDDAH' AS val
      UNION ALL SELECT 'MAKKAH' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'employee' AND c.column_name = 'city'
  AND CAST(c.table_name AS BINARY) = CAST('employee' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('city' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'employee' AS table_name, 'employee_role' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ADMIN' AS val
      UNION ALL SELECT 'PRICING' AS val
      UNION ALL SELECT 'SUPPORT' AS val
      UNION ALL SELECT 'TECHNICIAN' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'employee' AND c.column_name = 'employee_role'
  AND CAST(c.table_name AS BINARY) = CAST('employee' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('employee_role' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'employee' AS table_name, 'job_title' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ADMIN' AS val
      UNION ALL SELECT 'CUSTOMER_SERVICE' AS val
      UNION ALL SELECT 'PRICING' AS val
      UNION ALL SELECT 'TECHNICIAN' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'employee' AND c.column_name = 'job_title'
  AND CAST(c.table_name AS BINARY) = CAST('employee' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('job_title' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'inspection_cycle' AS table_name, 'trigger_reason' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'INITIAL' AS val
      UNION ALL SELECT 'TEST_FAILED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'inspection_cycle' AND c.column_name = 'trigger_reason'
  AND CAST(c.table_name AS BINARY) = CAST('inspection_cycle' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('trigger_reason' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'message_status' AS table_name, 'status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'READ' AS val
      UNION ALL SELECT 'SENT' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'message_status' AND c.column_name = 'status'
  AND CAST(c.table_name AS BINARY) = CAST('message_status' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'notification' AS table_name, 'action_type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'NONE' AS val
      UNION ALL SELECT 'OPEN_APP_LINK' AS val
      UNION ALL SELECT 'OPEN_ENTITY' AS val
      UNION ALL SELECT 'OPEN_SECTION' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'notification' AND c.column_name = 'action_type'
  AND CAST(c.table_name AS BINARY) = CAST('notification' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('action_type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'notification' AS table_name, 'category' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ACCOUNT' AS val
      UNION ALL SELECT 'APPOINTMENT' AS val
      UNION ALL SELECT 'CHAT' AS val
      UNION ALL SELECT 'COUPON' AS val
      UNION ALL SELECT 'PAYMENT' AS val
      UNION ALL SELECT 'QUOTATION' AS val
      UNION ALL SELECT 'REQUEST' AS val
      UNION ALL SELECT 'SERVICE' AS val
      UNION ALL SELECT 'SUPPORT' AS val
      UNION ALL SELECT 'SYSTEM' AS val
      UNION ALL SELECT 'WARRANTY' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'notification' AND c.column_name = 'category'
  AND CAST(c.table_name AS BINARY) = CAST('notification' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('category' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'notification' AS table_name, 'entity_type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'APPOINTMENT' AS val
      UNION ALL SELECT 'CHAT' AS val
      UNION ALL SELECT 'COUPON' AS val
      UNION ALL SELECT 'PAYMENT' AS val
      UNION ALL SELECT 'QUOTATION' AS val
      UNION ALL SELECT 'REQUEST' AS val
      UNION ALL SELECT 'REQUEST_REPORT' AS val
      UNION ALL SELECT 'SERVICE' AS val
      UNION ALL SELECT 'SUPPORT_TICKET' AS val
      UNION ALL SELECT 'WARRANTY' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'notification' AND c.column_name = 'entity_type'
  AND CAST(c.table_name AS BINARY) = CAST('notification' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('entity_type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'notification' AS table_name, 'section' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'CHAT' AS val
      UNION ALL SELECT 'COUPONS' AS val
      UNION ALL SELECT 'HOME' AS val
      UNION ALL SELECT 'NOTIFICATIONS' AS val
      UNION ALL SELECT 'PROFILE' AS val
      UNION ALL SELECT 'REQUESTS' AS val
      UNION ALL SELECT 'SUPPORT' AS val
      UNION ALL SELECT 'WARRANTY' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'notification' AND c.column_name = 'section'
  AND CAST(c.table_name AS BINARY) = CAST('notification' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('section' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'notification' AS table_name, 'type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ACCOUNT_UPDATED' AS val
      UNION ALL SELECT 'APPOINTMENT_CANCELLED' AS val
      UNION ALL SELECT 'APPOINTMENT_CONFIRMED' AS val
      UNION ALL SELECT 'APPOINTMENT_RESCHEDULED' AS val
      UNION ALL SELECT 'CAR_ADDED' AS val
      UNION ALL SELECT 'CAR_RESEIVE_ATTACHED' AS val
      UNION ALL SELECT 'CHAT_MESSAGE_RECEIVED' AS val
      UNION ALL SELECT 'COUPON_APPLIED' AS val
      UNION ALL SELECT 'COUPON_AVAILABLE' AS val
      UNION ALL SELECT 'COUPON_EXPIRING' AS val
      UNION ALL SELECT 'PAYMENT_FAILED' AS val
      UNION ALL SELECT 'PAYMENT_REQUIRED' AS val
      UNION ALL SELECT 'PAYMENT_SUCCEEDED' AS val
      UNION ALL SELECT 'QUOTATION_CREATED' AS val
      UNION ALL SELECT 'QUOTATION_SENT' AS val
      UNION ALL SELECT 'QUOTATION_UPDATED' AS val
      UNION ALL SELECT 'REFUND_COMPLETED' AS val
      UNION ALL SELECT 'REPORT_ATTACHED' AS val
      UNION ALL SELECT 'REQUEST_ASSIGNED' AS val
      UNION ALL SELECT 'REQUEST_CANCELLED' AS val
      UNION ALL SELECT 'REQUEST_CREATED' AS val
      UNION ALL SELECT 'REQUEST_DELIVERED' AS val
      UNION ALL SELECT 'REQUEST_STATUS_CHANGED' AS val
      UNION ALL SELECT 'SERVICE_COMPLETED' AS val
      UNION ALL SELECT 'SERVICE_STARTED' AS val
      UNION ALL SELECT 'SUPPORT_TICKET_ACCEPTED' AS val
      UNION ALL SELECT 'SUPPORT_TICKET_CREATED' AS val
      UNION ALL SELECT 'SUPPORT_TICKET_SOLVED' AS val
      UNION ALL SELECT 'SYSTEM_ANNOUNCEMENT' AS val
      UNION ALL SELECT 'WARRANTY_APPROVED' AS val
      UNION ALL SELECT 'WARRANTY_CREATED' AS val
      UNION ALL SELECT 'WARRANTY_RECEIVED' AS val
      UNION ALL SELECT 'WARRANTY_RECEIVING_CONFIRMED' AS val
      UNION ALL SELECT 'WARRANTY_REJECTED' AS val
      UNION ALL SELECT 'WARRANTY_STATUS_UPDATED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'notification' AND c.column_name = 'type'
  AND CAST(c.table_name AS BINARY) = CAST('notification' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'payment_intent_part' AS table_name, 'legacy_source' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'LEGACY_INTENT' AS val
      UNION ALL SELECT 'LEGACY_WALLET' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_intent_part' AND c.column_name = 'legacy_source'
  AND CAST(c.table_name AS BINARY) = CAST('payment_intent_part' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('legacy_source' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'payment_intent_part' AS table_name, 'status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DUPLICATE' AS val
      UNION ALL SELECT 'EXPIRED' AS val
      UNION ALL SELECT 'FAILED' AS val
      UNION ALL SELECT 'PAID' AS val
      UNION ALL SELECT 'PENDING' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_intent_part' AND c.column_name = 'status'
  AND CAST(c.table_name AS BINARY) = CAST('payment_intent_part' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'payment_intents' AS table_name, 'initial_payment_method' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'APPLE_PAY' AS val
      UNION ALL SELECT 'BASITAH' AS val
      UNION ALL SELECT 'COUPON' AS val
      UNION ALL SELECT 'MADA' AS val
      UNION ALL SELECT 'TABBY' AS val
      UNION ALL SELECT 'TAMARA' AS val
      UNION ALL SELECT 'VISA' AS val
      UNION ALL SELECT 'WALLET' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_intents' AND c.column_name = 'initial_payment_method'
  AND CAST(c.table_name AS BINARY) = CAST('payment_intents' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('initial_payment_method' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'payment_intents' AS table_name, 'initial_payment_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'EXPIRED' AS val
      UNION ALL SELECT 'FAILED' AS val
      UNION ALL SELECT 'INITIATED' AS val
      UNION ALL SELECT 'PAID' AS val
      UNION ALL SELECT 'PENDING' AS val
      UNION ALL SELECT 'REFUNDED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_intents' AND c.column_name = 'initial_payment_status'
  AND CAST(c.table_name AS BINARY) = CAST('payment_intents' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('initial_payment_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'payment_intents' AS table_name, 'next_payment_method' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'APPLE_PAY' AS val
      UNION ALL SELECT 'BASITAH' AS val
      UNION ALL SELECT 'COUPON' AS val
      UNION ALL SELECT 'MADA' AS val
      UNION ALL SELECT 'TABBY' AS val
      UNION ALL SELECT 'TAMARA' AS val
      UNION ALL SELECT 'VISA' AS val
      UNION ALL SELECT 'WALLET' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_intents' AND c.column_name = 'next_payment_method'
  AND CAST(c.table_name AS BINARY) = CAST('payment_intents' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('next_payment_method' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'payment_intents' AS table_name, 'next_payment_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'EXPIRED' AS val
      UNION ALL SELECT 'FAILED' AS val
      UNION ALL SELECT 'INITIATED' AS val
      UNION ALL SELECT 'PAID' AS val
      UNION ALL SELECT 'PENDING' AS val
      UNION ALL SELECT 'REFUNDED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_intents' AND c.column_name = 'next_payment_status'
  AND CAST(c.table_name AS BINARY) = CAST('payment_intents' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('next_payment_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'payment_intents' AS table_name, 'payment_method' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'APPLE_PAY' AS val
      UNION ALL SELECT 'BASITAH' AS val
      UNION ALL SELECT 'COUPON' AS val
      UNION ALL SELECT 'MADA' AS val
      UNION ALL SELECT 'TABBY' AS val
      UNION ALL SELECT 'TAMARA' AS val
      UNION ALL SELECT 'VISA' AS val
      UNION ALL SELECT 'WALLET' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_intents' AND c.column_name = 'payment_method'
  AND CAST(c.table_name AS BINARY) = CAST('payment_intents' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('payment_method' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'payment_intents' AS table_name, 'payment_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'EXPIRED' AS val
      UNION ALL SELECT 'FAILED' AS val
      UNION ALL SELECT 'INITIATED' AS val
      UNION ALL SELECT 'PAID' AS val
      UNION ALL SELECT 'PENDING' AS val
      UNION ALL SELECT 'REFUNDED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_intents' AND c.column_name = 'payment_status'
  AND CAST(c.table_name AS BINARY) = CAST('payment_intents' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('payment_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'payment_intents' AS table_name, 'service_option' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ALL' AS val
      UNION ALL SELECT 'BODY_PAINT' AS val
      UNION ALL SELECT 'ELECTRONIC_CHECK' AS val
      UNION ALL SELECT 'FULL_MAINTENANCE' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_intents' AND c.column_name = 'service_option'
  AND CAST(c.table_name AS BINARY) = CAST('payment_intents' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('service_option' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'payment_intents' AS table_name, 'type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'FINAL_PAYMENT' AS val
      UNION ALL SELECT 'REQUEST' AS val
      UNION ALL SELECT 'WALLET_TOPUP' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_intents' AND c.column_name = 'type'
  AND CAST(c.table_name AS BINARY) = CAST('payment_intents' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'payment_invoice' AS table_name, 'status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'EXPIRED' AS val
      UNION ALL SELECT 'FAILED' AS val
      UNION ALL SELECT 'INITIATED' AS val
      UNION ALL SELECT 'PAID' AS val
      UNION ALL SELECT 'PENDING' AS val
      UNION ALL SELECT 'REFUNDED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_invoice' AND c.column_name = 'status'
  AND CAST(c.table_name AS BINARY) = CAST('payment_invoice' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'pricing_cycle' AS table_name, 'status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'IN_PROGRESS' AS val
      UNION ALL SELECT 'PRICED' AS val
      UNION ALL SELECT 'SENT' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'pricing_cycle' AND c.column_name = 'status'
  AND CAST(c.table_name AS BINARY) = CAST('pricing_cycle' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'repair_cycle' AS table_name, 'end_reason' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'MOVED_TO_TESTING' AS val
      UNION ALL SELECT 'NEW_PARTS' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'repair_cycle' AND c.column_name = 'end_reason'
  AND CAST(c.table_name AS BINARY) = CAST('repair_cycle' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('end_reason' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'request_assignment' AS table_name, 'status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ACTIVE' AS val
      UNION ALL SELECT 'CANCELLED' AS val
      UNION ALL SELECT 'COMPLETED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'request_assignment' AND c.column_name = 'status'
  AND CAST(c.table_name AS BINARY) = CAST('request_assignment' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'request_image' AS table_name, 'uploaded_at_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'DELIVERY_IN_PROGRESS' AS val
      UNION ALL SELECT 'INSPECTION_IN_PROGRESS' AS val
      UNION ALL SELECT 'NEW' AS val
      UNION ALL SELECT 'PARTS_REGISTERING' AS val
      UNION ALL SELECT 'PRICING' AS val
      UNION ALL SELECT 'PURCHASING' AS val
      UNION ALL SELECT 'RECEIVED' AS val
      UNION ALL SELECT 'REPAIRING' AS val
      UNION ALL SELECT 'REPORT_WRITING' AS val
      UNION ALL SELECT 'TESTING' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'request_image' AND c.column_name = 'uploaded_at_status'
  AND CAST(c.table_name AS BINARY) = CAST('request_image' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('uploaded_at_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'request_invoice' AS table_name, 'invoice_type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'PURCHASE' AS val
      UNION ALL SELECT 'REPAIR' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'request_invoice' AND c.column_name = 'invoice_type'
  AND CAST(c.table_name AS BINARY) = CAST('request_invoice' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('invoice_type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'request_note' AS table_name, 'request_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'DELIVERY_IN_PROGRESS' AS val
      UNION ALL SELECT 'INSPECTION_IN_PROGRESS' AS val
      UNION ALL SELECT 'NEW' AS val
      UNION ALL SELECT 'PARTS_REGISTERING' AS val
      UNION ALL SELECT 'PRICING' AS val
      UNION ALL SELECT 'PURCHASING' AS val
      UNION ALL SELECT 'RECEIVED' AS val
      UNION ALL SELECT 'REPAIRING' AS val
      UNION ALL SELECT 'REPORT_WRITING' AS val
      UNION ALL SELECT 'TESTING' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'request_note' AND c.column_name = 'request_status'
  AND CAST(c.table_name AS BINARY) = CAST('request_note' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('request_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'request_note' AS table_name, 'type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ADMIN' AS val
      UNION ALL SELECT 'CUSTOMER' AS val
      UNION ALL SELECT 'EMPLOYEE' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'request_note' AND c.column_name = 'type'
  AND CAST(c.table_name AS BINARY) = CAST('request_note' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'request_part_change' AS table_name, 'action' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ADDED' AS val
      UNION ALL SELECT 'APPROVED' AS val
      UNION ALL SELECT 'DELETED' AS val
      UNION ALL SELECT 'PAID' AS val
      UNION ALL SELECT 'PRICED' AS val
      UNION ALL SELECT 'REJECTED' AS val
      UNION ALL SELECT 'UPDATED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'request_part_change' AND c.column_name = 'action'
  AND CAST(c.table_name AS BINARY) = CAST('request_part_change' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('action' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'request_part_change' AS table_name, 'request_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'DELIVERY_IN_PROGRESS' AS val
      UNION ALL SELECT 'INSPECTION_IN_PROGRESS' AS val
      UNION ALL SELECT 'NEW' AS val
      UNION ALL SELECT 'PARTS_REGISTERING' AS val
      UNION ALL SELECT 'PRICING' AS val
      UNION ALL SELECT 'PURCHASING' AS val
      UNION ALL SELECT 'RECEIVED' AS val
      UNION ALL SELECT 'REPAIRING' AS val
      UNION ALL SELECT 'REPORT_WRITING' AS val
      UNION ALL SELECT 'TESTING' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'request_part_change' AND c.column_name = 'request_status'
  AND CAST(c.table_name AS BINARY) = CAST('request_part_change' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('request_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'request_part_decision' AS table_name, 'decision' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'APPROVED' AS val
      UNION ALL SELECT 'REJECTED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'request_part_decision' AND c.column_name = 'decision'
  AND CAST(c.table_name AS BINARY) = CAST('request_part_decision' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('decision' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'request_report' AS table_name, 'version_type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'CUSTOMER_MODIFICATION' AS val
      UNION ALL SELECT 'PRICING' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'request_report' AND c.column_name = 'version_type'
  AND CAST(c.table_name AS BINARY) = CAST('request_report' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('version_type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'request_status_history' AS table_name, 'customer_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'CANCELED' AS val
      UNION ALL SELECT 'CAR_INSPECTION' AS val
      UNION ALL SELECT 'CAR_RECEIVED' AS val
      UNION ALL SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'PAYMENT_PENDING' AS val
      UNION ALL SELECT 'READY_FOR_DELIVERY' AS val
      UNION ALL SELECT 'REQUEST_CREATED' AS val
      UNION ALL SELECT 'UNDER_REPAIR' AS val
      UNION ALL SELECT 'WAITING_APPROVAL' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'request_status_history' AND c.column_name = 'customer_status'
  AND CAST(c.table_name AS BINARY) = CAST('request_status_history' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('customer_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'request_status_history' AS table_name, 'previous_staff_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'DELIVERY_IN_PROGRESS' AS val
      UNION ALL SELECT 'INSPECTION_IN_PROGRESS' AS val
      UNION ALL SELECT 'NEW' AS val
      UNION ALL SELECT 'PARTS_REGISTERING' AS val
      UNION ALL SELECT 'PRICING' AS val
      UNION ALL SELECT 'PURCHASING' AS val
      UNION ALL SELECT 'RECEIVED' AS val
      UNION ALL SELECT 'REPAIRING' AS val
      UNION ALL SELECT 'REPORT_WRITING' AS val
      UNION ALL SELECT 'TESTING' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'request_status_history' AND c.column_name = 'previous_staff_status'
  AND CAST(c.table_name AS BINARY) = CAST('request_status_history' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('previous_staff_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'request_status_history' AS table_name, 'pricing_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DUNE' AS val
      UNION ALL SELECT 'NEW' AS val
      UNION ALL SELECT 'PRICED' AS val
      UNION ALL SELECT 'PRICING' AS val
      UNION ALL SELECT 'PURCHASING' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'request_status_history' AND c.column_name = 'pricing_status'
  AND CAST(c.table_name AS BINARY) = CAST('request_status_history' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('pricing_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'request_status_history' AS table_name, 'staff_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'DELIVERY_IN_PROGRESS' AS val
      UNION ALL SELECT 'INSPECTION_IN_PROGRESS' AS val
      UNION ALL SELECT 'NEW' AS val
      UNION ALL SELECT 'PARTS_REGISTERING' AS val
      UNION ALL SELECT 'PRICING' AS val
      UNION ALL SELECT 'PURCHASING' AS val
      UNION ALL SELECT 'RECEIVED' AS val
      UNION ALL SELECT 'REPAIRING' AS val
      UNION ALL SELECT 'REPORT_WRITING' AS val
      UNION ALL SELECT 'TESTING' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'request_status_history' AND c.column_name = 'staff_status'
  AND CAST(c.table_name AS BINARY) = CAST('request_status_history' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('staff_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'ticket' AS table_name, 'priority' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'IMPORTANT' AS val
      UNION ALL SELECT 'NOT_URGENT' AS val
      UNION ALL SELECT 'URGENT' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'ticket' AND c.column_name = 'priority'
  AND CAST(c.table_name AS BINARY) = CAST('ticket' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('priority' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'ticket' AS table_name, 'problem_type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'AC_COOLING' AS val
      UNION ALL SELECT 'BODY_DAMAGE' AS val
      UNION ALL SELECT 'CUSTOMER_REAPPROVAL' AS val
      UNION ALL SELECT 'CUSTOMER_UNREACHABLE' AS val
      UNION ALL SELECT 'ELECTRICAL' AS val
      UNION ALL SELECT 'MECHANICAL' AS val
      UNION ALL SELECT 'OTHER' AS val
      UNION ALL SELECT 'PARTS_REPRICING' AS val
      UNION ALL SELECT 'PERIODIC_MAINTENANCE' AS val
      UNION ALL SELECT 'STAGE_ROLLBACK' AS val
      UNION ALL SELECT 'TIRES_BRAKES' AS val
      UNION ALL SELECT 'UNCLEAR_DIAGNOSIS' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'ticket' AND c.column_name = 'problem_type'
  AND CAST(c.table_name AS BINARY) = CAST('ticket' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('problem_type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'ticket' AS table_name, 'service_option' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ALL' AS val
      UNION ALL SELECT 'BODY_PAINT' AS val
      UNION ALL SELECT 'ELECTRONIC_CHECK' AS val
      UNION ALL SELECT 'FULL_MAINTENANCE' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'ticket' AND c.column_name = 'service_option'
  AND CAST(c.table_name AS BINARY) = CAST('ticket' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('service_option' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'ticket' AS table_name, 'status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ACTIVE' AS val
      UNION ALL SELECT 'IN_PROGRESS' AS val
      UNION ALL SELECT 'SOLVED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'ticket' AND c.column_name = 'status'
  AND CAST(c.table_name AS BINARY) = CAST('ticket' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'users' AS table_name, 'role' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ADMIN' AS val
      UNION ALL SELECT 'CUSTOMER' AS val
      UNION ALL SELECT 'EMPLOYEE' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'users' AND c.column_name = 'role'
  AND CAST(c.table_name AS BINARY) = CAST('users' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('role' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'users' AS table_name, 'status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ACTIVE' AS val
      UNION ALL SELECT 'INACTIVE' AS val
      UNION ALL SELECT 'PENDING_VERIFICATION' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'users' AND c.column_name = 'status'
  AND CAST(c.table_name AS BINARY) = CAST('users' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'wallet_transaction' AS table_name, 'payment_method' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'APPLE_PAY' AS val
      UNION ALL SELECT 'BASITAH' AS val
      UNION ALL SELECT 'COUPON' AS val
      UNION ALL SELECT 'MADA' AS val
      UNION ALL SELECT 'TABBY' AS val
      UNION ALL SELECT 'TAMARA' AS val
      UNION ALL SELECT 'VISA' AS val
      UNION ALL SELECT 'WALLET' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'wallet_transaction' AND c.column_name = 'payment_method'
  AND CAST(c.table_name AS BINARY) = CAST('wallet_transaction' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('payment_method' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'wallet_transaction' AS table_name, 'type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DEPOSIT' AS val
      UNION ALL SELECT 'PAYMENT' AS val
      UNION ALL SELECT 'REFUND' AS val
      UNION ALL SELECT 'WITHDRAW' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'wallet_transaction' AND c.column_name = 'type'
  AND CAST(c.table_name AS BINARY) = CAST('wallet_transaction' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'warranty_image' AS table_name, 'type' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'CAR_RECEIVED' AS val
      UNION ALL SELECT 'CUSTOMER_PROBLEM' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'warranty_image' AND c.column_name = 'type'
  AND CAST(c.table_name AS BINARY) = CAST('warranty_image' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('type' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'warranty_request' AS table_name, 'customer_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'REJECTED' AS val
      UNION ALL SELECT 'SUBMITTED' AS val
      UNION ALL SELECT 'UNDER_REVIEW' AS val
      UNION ALL SELECT 'VEHICLE_READY' AS val
      UNION ALL SELECT 'VEHICLE_RECEIVED' AS val
      UNION ALL SELECT 'WAITING_FOR_PICKUP_INFO' AS val
      UNION ALL SELECT 'WARRANTY_APPROVED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'warranty_request' AND c.column_name = 'customer_status'
  AND CAST(c.table_name AS BINARY) = CAST('warranty_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('customer_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'warranty_request' AS table_name, 'status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'APPROVED' AS val
      UNION ALL SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'DELIVERY_IN_PROGRESS' AS val
      UNION ALL SELECT 'INSPECTION' AS val
      UNION ALL SELECT 'PENDING_REVIEW' AS val
      UNION ALL SELECT 'RECEIVED' AS val
      UNION ALL SELECT 'REJECTED' AS val
      UNION ALL SELECT 'REPAIRING' AS val
      UNION ALL SELECT 'REQUEST_SENT' AS val
      UNION ALL SELECT 'TESTING' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'warranty_request' AND c.column_name = 'status'
  AND CAST(c.table_name AS BINARY) = CAST('warranty_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'warranty_request' AS table_name, 'warranty_eligibility' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'COVERED' AS val
      UNION ALL SELECT 'NOT_COVERED' AS val
      UNION ALL SELECT 'PENDING_REVIEW' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'warranty_request' AND c.column_name = 'warranty_eligibility'
  AND CAST(c.table_name AS BINARY) = CAST('warranty_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('warranty_eligibility' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'warranty_request' AS table_name, 'warranty_reason' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'ELECTRONIC_INSPECTION_SERVICE' AS val
      UNION ALL SELECT 'OTHER_RELATED_TO_PREVIOUS_REPAIR' AS val
      UNION ALL SELECT 'PREVIOUS_PROBLEM_RETURNED' AS val
      UNION ALL SELECT 'REPAIRED_PART_PROBLEM' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'warranty_request' AND c.column_name = 'warranty_reason'
  AND CAST(c.table_name AS BINARY) = CAST('warranty_request' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('warranty_reason' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'warranty_status_history' AS table_name, 'customer_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'REJECTED' AS val
      UNION ALL SELECT 'SUBMITTED' AS val
      UNION ALL SELECT 'UNDER_REVIEW' AS val
      UNION ALL SELECT 'VEHICLE_READY' AS val
      UNION ALL SELECT 'VEHICLE_RECEIVED' AS val
      UNION ALL SELECT 'WAITING_FOR_PICKUP_INFO' AS val
      UNION ALL SELECT 'WARRANTY_APPROVED' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'warranty_status_history' AND c.column_name = 'customer_status'
  AND CAST(c.table_name AS BINARY) = CAST('warranty_status_history' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('customer_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;
SELECT 'warranty_status_history' AS table_name, 'employee_status' AS column_name, c.column_type AS current_type,
       GROUP_CONCAT(e.val ORDER BY e.val SEPARATOR ',') AS values_rejected_by_db
FROM information_schema.columns c
CROSS JOIN (SELECT 'APPROVED' AS val
      UNION ALL SELECT 'DELIVERED' AS val
      UNION ALL SELECT 'DELIVERY_IN_PROGRESS' AS val
      UNION ALL SELECT 'INSPECTION' AS val
      UNION ALL SELECT 'PENDING_REVIEW' AS val
      UNION ALL SELECT 'RECEIVED' AS val
      UNION ALL SELECT 'REJECTED' AS val
      UNION ALL SELECT 'REPAIRING' AS val
      UNION ALL SELECT 'REQUEST_SENT' AS val
      UNION ALL SELECT 'TESTING' AS val) e
WHERE c.table_schema = DATABASE() AND c.table_name = 'warranty_status_history' AND c.column_name = 'employee_status'
  AND CAST(c.table_name AS BINARY) = CAST('warranty_status_history' AS BINARY)
  AND CAST(c.column_name AS BINARY) = CAST('employee_status' AS BINARY)
  AND ((c.data_type = 'enum'
        AND LOCATE(CAST(CONCAT(',''', e.val, ''',') AS BINARY),
                   CAST(CONCAT(',', SUBSTRING(c.column_type, 6, CHAR_LENGTH(c.column_type) - 6), ',') AS BINARY)) = 0)
       OR (c.data_type IN ('varchar', 'char') AND c.character_maximum_length < CHAR_LENGTH(e.val))
       OR c.data_type NOT IN ('enum', 'varchar', 'char', 'text', 'tinytext', 'mediumtext', 'longtext'))
GROUP BY c.column_type;

-- 4) قيم pricing_status المخزنة فعلًا (أعداد فقط) ومطابقتها الدقيقة لقيم Java:
--    NEW, PRICING, PRICED, PURCHASING, DUNE. أي قيمة أخرى (أو بحالة أحرف مختلفة) تكسر القراءة.
SELECT '#SECTION pricing_status_values' AS s;
--    التجميع على CAST(... AS BINARY) نفسه (حساس لحالة الأحرف: NEW و new مجموعتان منفصلتان)،
--    وعبارة SELECT الداخلية لا تحتوي إلا تعبير التجميع و COUNT(*)، فتتوافق مع ONLY_FULL_GROUP_BY.
-- @if-column request_status_history.pricing_status
SELECT 'request_status_history' AS table_name,
       LEFT(CONVERT(v.val USING utf8mb4), 64) AS pricing_status, v.cnt,
       CASE WHEN v.val IS NULL THEN 'NULL'
            WHEN v.val IN (CAST('NEW' AS BINARY), CAST('PRICING' AS BINARY), CAST('PRICED' AS BINARY),
                           CAST('PURCHASING' AS BINARY), CAST('DUNE' AS BINARY)) THEN 'OK'
            ELSE 'NOT_IN_JAVA_ENUM' END AS java_match
FROM (SELECT CAST(pricing_status AS BINARY) AS val, COUNT(*) AS cnt
      FROM request_status_history
      GROUP BY CAST(pricing_status AS BINARY)) v
ORDER BY v.val;
-- @end-if
-- @if-column car_service_request.pricing_status
SELECT 'car_service_request' AS table_name,
       LEFT(CONVERT(v.val USING utf8mb4), 64) AS pricing_status, v.cnt,
       CASE WHEN v.val IS NULL THEN 'NULL'
            WHEN v.val IN (CAST('NEW' AS BINARY), CAST('PRICING' AS BINARY), CAST('PRICED' AS BINARY),
                           CAST('PURCHASING' AS BINARY), CAST('DUNE' AS BINARY)) THEN 'OK'
            ELSE 'NOT_IN_JAVA_ENUM' END AS java_match
FROM (SELECT CAST(pricing_status AS BINARY) AS val, COUNT(*) AS cnt
      FROM car_service_request
      GROUP BY CAST(pricing_status AS BINARY)) v
ORDER BY v.val;
-- @end-if

ROLLBACK;
SELECT '#SECTION end' AS s;
