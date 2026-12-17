-- =====================================================================
-- Tears – 09b precheck (قراءة فقط): عدد القيم المكررة لكل قيد فريد في 09b. أعداد فقط، بلا قيم.
-- المتوقع 0 لكل سطر؛ غير ذلك يتخطى 09b ذلك القيد.
-- =====================================================================
SELECT 'cars.plate_number_arabic' AS column_name, COUNT(*) AS duplicated_values
FROM (SELECT plate_number_arabic FROM cars WHERE plate_number_arabic IS NOT NULL GROUP BY plate_number_arabic HAVING COUNT(*) > 1) d
UNION ALL
SELECT 'chat_room.ticket_id', COUNT(*)
FROM (SELECT ticket_id FROM chat_room WHERE ticket_id IS NOT NULL GROUP BY ticket_id HAVING COUNT(*) > 1) d
UNION ALL
SELECT 'payment_intents.given_id', COUNT(*)
FROM (SELECT given_id FROM payment_intents WHERE given_id IS NOT NULL GROUP BY given_id HAVING COUNT(*) > 1) d
UNION ALL
SELECT 'ticket.warranty_request_id', COUNT(*)
FROM (SELECT warranty_request_id FROM ticket WHERE warranty_request_id IS NOT NULL GROUP BY warranty_request_id HAVING COUNT(*) > 1) d
UNION ALL
SELECT 'user_device.fcm_token', COUNT(*)
FROM (SELECT fcm_token FROM user_device WHERE fcm_token IS NOT NULL GROUP BY fcm_token HAVING COUNT(*) > 1) d
UNION ALL
SELECT 'users.pending_phone_number', COUNT(*)
FROM (SELECT pending_phone_number FROM users WHERE pending_phone_number IS NOT NULL GROUP BY pending_phone_number HAVING COUNT(*) > 1) d;
