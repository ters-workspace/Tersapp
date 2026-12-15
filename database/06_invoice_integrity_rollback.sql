-- =====================================================================
-- Tears – rollback of 06 (request_invoice link integrity), MySQL 5.7.24 compatible
--
-- Removes only the triggers, foreign keys and unique keys that 06 itself created. No row is changed or deleted.
-- Every removal statement is commented out on purpose: review the read-only section first,
-- then uncomment only what 06 created and run the steps IN THIS ORDER:
--   1) triggers       (nothing depends on them)
--   2) composite FKs  (they use the unique keys of step 4)
--   3) FK helper indexes (optional; only after comparing with the schema before 06, see below)
--   4) unique keys    (MySQL refuses to drop them while an FK still uses them)
-- The application works with or without these objects: the same rules are enforced in RepairFlowService.
-- 06 on MySQL 5.7 adds no CHECK constraint, so there is no CHECK to remove.
--
-- What 06 created = what the pre-check of the FIRST 06 run reported as WILL_CREATE. Leave in place:
--   * anything reported there as EXISTS_OK: it existed before 06, even though it has a 06 name;
--   * any FK or unique key reported as EXISTS_EQUIVALENT: 06 did not add its own, and the existing
--     object has another name, so it never appears below; do not drop it;
--   * any trigger whose origin below is "NOT created by 06";
--   * any object whose definition below does not match the 06 definition.
-- If the first-run report is lost, an object with a 06 name and the exact 06 definition was most
-- likely created by 06, but that cannot be proven from the schema alone.
-- Dropping a name that does not exist fails harmlessly (error 1091), and MySQL refuses (error 1553)
-- to drop an index that an FK still needs.
-- =====================================================================

SET NAMES utf8mb4;

-- ---------- read-only: what is present now under the 06 names ----------
-- triggers: drop only rows with origin "created by 06". This uses the same ownership rule as 06 (A5):
--   trg_request_invoice_link_bi = BEFORE INSERT ON request_invoice,
--   trg_request_invoice_link_bu = BEFORE UPDATE ON request_invoice,
--   and the 06 owner marker tears06-owner:request-invoice-link:7c1e9a4b in its body.
-- The marker is a heuristic, not proof of origin; also check marker_also_in (expected '-').
-- A trigger with the right name, table, timing and event that has only the older [tears-06] text
-- (in its error messages) is reported as "older 06 draft?": 06 itself does not recognize it as its own.
-- Drop it only after comparing its body with your history; otherwise treat it as "NOT created by 06".
-- Anything else is "NOT created by 06".
SELECT trigger_name, action_timing, event_manipulation, event_object_table,
       CASE WHEN NOT (event_object_table = 'request_invoice'
                      AND action_timing = 'BEFORE'
                      AND event_manipulation = CASE trigger_name
                                                   WHEN 'trg_request_invoice_link_bi' THEN 'INSERT'
                                                   WHEN 'trg_request_invoice_link_bu' THEN 'UPDATE'
                                               END)
                THEN 'NOT created by 06 - do not drop'
            WHEN action_statement LIKE '%tears06-owner:request-invoice-link:7c1e9a4b%'
                THEN 'created by 06'
            WHEN action_statement LIKE '%[tears-06]%'
                THEN 'older 06 draft? (no owner marker) - review manually before dropping'
            ELSE 'NOT created by 06 - do not drop' END AS origin,
       IFNULL((SELECT GROUP_CONCAT(o.trigger_name ORDER BY o.trigger_name)
               FROM information_schema.triggers o
               WHERE o.trigger_schema = DATABASE()
                 AND o.trigger_name NOT IN ('trg_request_invoice_link_bi', 'trg_request_invoice_link_bu')
                 AND o.action_statement LIKE '%tears06-owner:request-invoice-link:7c1e9a4b%'), '-') AS marker_also_in
FROM information_schema.triggers
WHERE trigger_schema = DATABASE()
  AND trigger_name IN ('trg_request_invoice_link_bi', 'trg_request_invoice_link_bu');

-- composite FKs: drop only rows with matches_06_definition = 'yes' that 06 created (see header)
-- The parent must be in this schema: k.referenced_table_schema = DATABASE() for every column row.
-- This is part of matches_06_definition, not of WHERE, so an FK with a 06 name that points to
-- another schema is still listed (as "NO - not 06") instead of being hidden.
SELECT k.table_name, k.constraint_name,
       MAX(k.referenced_table_schema)                                    AS referenced_schema,
       GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position)            AS columns_,
       MAX(k.referenced_table_name)                                      AS referenced_table,
       GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS referenced_columns,
       MAX(rc.update_rule) AS on_update, MAX(rc.delete_rule) AS on_delete,
       IF(CONCAT(k.table_name, '(', GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position), ')->',
                 MAX(k.referenced_table_name), '(',
                 GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position), ')')
          = CASE k.constraint_name
                WHEN 'fk_invoice_purchase_task_same_request'
                    THEN 'request_invoice(purchase_task_id,request_id)->purchase_task(id,request_id)'
                WHEN 'fk_invoice_repair_cycle_same_request'
                    THEN 'request_invoice(repair_cycle_id,request_id)->repair_cycle(id,request_id)'
                WHEN 'fk_repair_cycle_purchase_task_same_request'
                    THEN 'repair_cycle(purchase_task_id,request_id)->purchase_task(id,request_id)'
            END
          AND MIN(k.referenced_table_schema = DATABASE()) = 1
          AND MAX(rc.update_rule) IN ('RESTRICT', 'NO ACTION') AND MAX(rc.delete_rule) IN ('RESTRICT', 'NO ACTION'),
          'yes', 'NO - not 06, do not drop') AS matches_06_definition
FROM information_schema.key_column_usage k
JOIN information_schema.referential_constraints rc
  ON rc.constraint_schema = k.constraint_schema AND rc.constraint_name = k.constraint_name
 AND rc.table_name = k.table_name
WHERE k.table_schema = DATABASE()
  AND k.constraint_name IN ('fk_invoice_purchase_task_same_request', 'fk_invoice_repair_cycle_same_request',
                            'fk_repair_cycle_purchase_task_same_request')
GROUP BY k.table_name, k.constraint_name
ORDER BY k.table_name, k.constraint_name;

-- unique keys: drop only rows with matches_06_definition = 'yes' that 06 created (see header)
-- Same full definition as 06 (A3): UNIQUE, BTREE, columns exactly id,request_id, no prefix length.
-- An equivalent unique index under another name (EXISTS_EQUIVALENT in 06) is never listed here.
SELECT table_name, index_name, MAX(non_unique) AS non_unique, MAX(index_type) AS index_type,
       GROUP_CONCAT(CONCAT(column_name, IFNULL(CONCAT('(', sub_part, ')'), ''))
                    ORDER BY seq_in_index) AS columns_,
       IF(MAX(non_unique) = 0 AND LOWER(GROUP_CONCAT(column_name ORDER BY seq_in_index)) = 'id,request_id'
          AND MAX(sub_part) IS NULL
          AND MIN(index_type) = 'BTREE' AND MAX(index_type) = 'BTREE'
          AND ((table_name = 'purchase_task' AND index_name = 'uk_purchase_task_id_request')
            OR (table_name = 'repair_cycle'  AND index_name = 'uk_repair_cycle_id_request')),
          'yes', 'NO - not 06, do not drop') AS matches_06_definition
FROM information_schema.statistics
WHERE table_schema = DATABASE()
  AND index_name IN ('uk_purchase_task_id_request', 'uk_repair_cycle_id_request')
GROUP BY table_name, index_name;

-- helper indexes: when 06 adds a composite FK and no usable index exists, MySQL creates an index
-- with the same name as the FK. A row here does NOT by itself prove that 06 created that index:
-- an index with this name and these columns may have existed before 06 (created by hand, by a tool,
-- or by Hibernate). Drop one only after comparing with the state of the database BEFORE 06 was applied
-- (a schema dump or SHOW CREATE TABLE from the backup taken before 06; the 06 pre-check report does not
-- list indexes, so it cannot answer this), and only if
-- the index was absent then and its columns_ equal the FK columns
-- (purchase_task_id,request_id or repair_cycle_id,request_id). When in doubt, keep it: it is harmless.
SELECT table_name, index_name, GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns_
FROM information_schema.statistics
WHERE table_schema = DATABASE()
  AND index_name IN ('fk_invoice_purchase_task_same_request', 'fk_invoice_repair_cycle_same_request',
                     'fk_repair_cycle_purchase_task_same_request')
GROUP BY table_name, index_name;

-- ---------- 1) triggers (only if origin above says "created by 06") ----------
-- DROP TRIGGER IF EXISTS trg_request_invoice_link_bu;
-- DROP TRIGGER IF EXISTS trg_request_invoice_link_bi;

-- ---------- 2) composite foreign keys (only those 06 created, see header) ----------
-- ALTER TABLE request_invoice DROP FOREIGN KEY fk_invoice_purchase_task_same_request;
-- ALTER TABLE request_invoice DROP FOREIGN KEY fk_invoice_repair_cycle_same_request;
-- ALTER TABLE repair_cycle    DROP FOREIGN KEY fk_repair_cycle_purchase_task_same_request;

-- ---------- 3) optional: helper indexes left behind by step 2 (only those proven absent before 06, see above) ----------
-- Harmless if kept. MySQL refuses (error 1553) if an FK from 05 still needs one of them.
-- ALTER TABLE request_invoice DROP INDEX fk_invoice_purchase_task_same_request;
-- ALTER TABLE request_invoice DROP INDEX fk_invoice_repair_cycle_same_request;
-- ALTER TABLE repair_cycle    DROP INDEX fk_repair_cycle_purchase_task_same_request;

-- ---------- 4) unique keys (after step 2 only; only those 06 created, see header) ----------
-- ALTER TABLE purchase_task DROP INDEX uk_purchase_task_id_request;
-- ALTER TABLE repair_cycle  DROP INDEX uk_repair_cycle_id_request;

-- ---------- read-only: confirm removal (expect no rows for what you removed) ----------
-- SELECT trigger_name FROM information_schema.triggers
-- WHERE trigger_schema = DATABASE()
--   AND trigger_name IN ('trg_request_invoice_link_bi', 'trg_request_invoice_link_bu');
-- SELECT table_name, constraint_name FROM information_schema.table_constraints
-- WHERE table_schema = DATABASE()
--   AND constraint_name IN ('fk_invoice_purchase_task_same_request', 'fk_invoice_repair_cycle_same_request',
--                           'fk_repair_cycle_purchase_task_same_request',
--                           'uk_purchase_task_id_request', 'uk_repair_cycle_id_request');
