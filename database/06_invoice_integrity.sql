-- =====================================================================
-- Tears – 06: request_invoice link integrity (MySQL 5.7.24 compatible)
--
-- Adds database-level validation only. No existing row is changed or deleted.
--   1) UNIQUE (id, request_id) on purchase_task and repair_cycle.
--      id is already the primary key; these keys exist only as targets for the composite FKs.
--   2) Composite foreign keys (same request):
--        request_invoice(purchase_task_id, request_id) -> purchase_task(id, request_id)
--        request_invoice(repair_cycle_id,  request_id) -> repair_cycle(id, request_id)
--        repair_cycle(purchase_task_id,    request_id) -> purchase_task(id, request_id)
--      A NULL purchase_task_id / repair_cycle_id is not checked, so the other invoice type is unaffected.
--   3) BEFORE INSERT and BEFORE UPDATE triggers on request_invoice
--      (MySQL 5.7 parses CHECK constraints but never enforces them):
--        PURCHASE -> purchase_task_id NOT NULL and repair_cycle_id NULL
--        REPAIR   -> repair_cycle_id NOT NULL and purchase_task_id NULL
--        any other invoice_type (including NULL or a different letter case) is rejected.
--
-- Requirements: 05 applied. Run as a script that STOPS ON THE FIRST ERROR
-- (mysql client default; MySQL Workbench with "Continue on SQL script error" turned off).
-- Do not run with --force: every guard in this script relies on stopping at an error.
-- The client must support DELIMITER (mysql client, MySQL Workbench).
-- Stop the application while this runs: ALTER TABLE rebuilds the table and blocks writes on it,
-- and a row written between the pre-check and the ALTER could make the ALTER fail.
--
-- Safe to re-run, also after a partial failure: every step re-checks the live schema.
--   * a unique key is skipped only when an index with its full definition exists (UNIQUE, BTREE, columns
--     exactly id,request_id, no prefix length): under the 06 name (EXISTS_OK) or under another name
--     (EXISTS_EQUIVALENT, then no second index is added); never for its name alone;
--   * a composite FK is not added when an identical FK (same child table, columns in order, parent
--     table and columns in the same schema, RESTRICT / NO ACTION rules) exists under another name,
--     and the script stops if an FK on the same columns and parent has other ON UPDATE / ON DELETE rules;
--   * triggers: a missing trigger is created; one recognized as this script's own and identical to this
--     version is left unchanged; one recognized as its own with an older body is replaced; any other
--     trigger is never touched. "Recognized as its own" is a HEURISTIC, not proof of origin: it relies on
--     a project-specific owner marker in the trigger body (see A5).
-- MySQL 5.7 cannot run CREATE / DROP TRIGGER conditionally, so the triggers are handled last (PART D),
-- and the script may end ON PURPOSE with ERROR 1146 on a table name that never exists. The name says why:
--   tears06_DONE_*     SUCCESS, intended end: nothing (more) to change on the triggers; PART A to PART C
--                      have run. Example:
--                      ERROR 1146: Table '<schema>.tears06_DONE_triggers_up_to_date_nothing_changed' doesn't exist
--   tears06_STOPPED_*  stopped for safety: a CONFLICT or a MANUAL STEP is needed. The stop itself changed
--                      nothing; read the name and the pre-check / *_decision rows printed before it.
-- Any other error is a real failure and must be investigated.
-- Anything that exists with a conflicting definition, and any existing row that breaks the rules
-- (including a link to a missing parent row), stops the script in PART A, before the first change.
-- Keep the pre-check report of the FIRST run: rows marked EXISTS_OK / EXISTS_EQUIVALENT there were not
-- created by 06, and the rollback must leave them in place.
-- Functional test (after this script): 06_invoice_integrity_verify.sql – run statement by statement.
-- Rollback: 06_invoice_integrity_rollback.sql
-- =====================================================================

SET NAMES utf8mb4;

-- =====================================================================
-- PART A – PRE-CHECK (read-only; results go to a session-only temporary table)
-- =====================================================================
DROP TEMPORARY TABLE IF EXISTS tears06_precheck;
CREATE TEMPORARY TABLE tears06_precheck (
    seq        INT          NOT NULL AUTO_INCREMENT,
    check_name VARCHAR(160) NOT NULL,
    status     VARCHAR(24)  NOT NULL,   -- OK | WILL_CREATE | EXISTS_OK | EXISTS_EQUIVALENT | UP_TO_DATE | WILL_REPLACE | INFO | CONFLICT
    detail     VARCHAR(1000) NULL,
    PRIMARY KEY (seq)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'mysql version', 'INFO', VERSION();

-- ---------- A0) foreign_key_checks must be ON (session and global) ----------
-- With foreign_key_checks = 0, ALTER TABLE ... ADD FOREIGN KEY does not validate the existing rows and
-- no FK is enforced in that session; GLOBAL = 0 makes every new session (the application) skip FK checks.
INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'foreign_key_checks = 1 (session and global)',
       IF(@@SESSION.foreign_key_checks = 1 AND @@GLOBAL.foreign_key_checks = 1, 'OK', 'CONFLICT'),
       CONCAT('session=', @@SESSION.foreign_key_checks, ', global=', @@GLOBAL.foreign_key_checks);

-- ---------- A1) tables exist and use InnoDB (required for FKs) ----------
INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'table purchase_task',
       CASE WHEN MAX(engine) = 'InnoDB' THEN 'OK' ELSE 'CONFLICT' END,
       IFNULL(CONCAT('engine=', MAX(engine)), 'missing: apply 05 first')
FROM information_schema.tables
WHERE table_schema = DATABASE() AND table_name = 'purchase_task';

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'table repair_cycle',
       CASE WHEN MAX(engine) = 'InnoDB' THEN 'OK' ELSE 'CONFLICT' END,
       IFNULL(CONCAT('engine=', MAX(engine)), 'missing: apply 05 first')
FROM information_schema.tables
WHERE table_schema = DATABASE() AND table_name = 'repair_cycle';

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'table request_invoice',
       CASE WHEN MAX(engine) = 'InnoDB' THEN 'OK' ELSE 'CONFLICT' END,
       IFNULL(CONCAT('engine=', MAX(engine)), 'missing: apply 05 first')
FROM information_schema.tables
WHERE table_schema = DATABASE() AND table_name = 'request_invoice';

-- ---------- A2) both sides of each composite FK: same column type, character set and collation ----------
-- column_type must be identical, and so must character_set_name and collation_name (<=> so that two NULLs,
-- as on INT columns, count as equal). MySQL refuses an FK between text columns whose character set or
-- collation differ; checking it here stops the script before the first change instead of in the ALTER.
INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'type request_invoice.purchase_task_id = purchase_task.id',
       CASE WHEN c.column_type IS NOT NULL AND c.column_type = p.column_type
             AND c.character_set_name <=> p.character_set_name
             AND c.collation_name <=> p.collation_name THEN 'OK' ELSE 'CONFLICT' END,
       CONCAT(IFNULL(c.column_type, 'missing'), ' ', IFNULL(c.character_set_name, '-'), '/', IFNULL(c.collation_name, '-'),
              ' vs ', IFNULL(p.column_type, 'missing'), ' ', IFNULL(p.character_set_name, '-'), '/', IFNULL(p.collation_name, '-'))
FROM (SELECT 1 AS one) x
LEFT JOIN information_schema.columns c
       ON c.table_schema = DATABASE() AND c.table_name = 'request_invoice' AND c.column_name = 'purchase_task_id'
LEFT JOIN information_schema.columns p
       ON p.table_schema = DATABASE() AND p.table_name = 'purchase_task' AND p.column_name = 'id';

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'type request_invoice.request_id = purchase_task.request_id',
       CASE WHEN c.column_type IS NOT NULL AND c.column_type = p.column_type
             AND c.character_set_name <=> p.character_set_name
             AND c.collation_name <=> p.collation_name THEN 'OK' ELSE 'CONFLICT' END,
       CONCAT(IFNULL(c.column_type, 'missing'), ' ', IFNULL(c.character_set_name, '-'), '/', IFNULL(c.collation_name, '-'),
              ' vs ', IFNULL(p.column_type, 'missing'), ' ', IFNULL(p.character_set_name, '-'), '/', IFNULL(p.collation_name, '-'))
FROM (SELECT 1 AS one) x
LEFT JOIN information_schema.columns c
       ON c.table_schema = DATABASE() AND c.table_name = 'request_invoice' AND c.column_name = 'request_id'
LEFT JOIN information_schema.columns p
       ON p.table_schema = DATABASE() AND p.table_name = 'purchase_task' AND p.column_name = 'request_id';

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'type request_invoice.repair_cycle_id = repair_cycle.id',
       CASE WHEN c.column_type IS NOT NULL AND c.column_type = p.column_type
             AND c.character_set_name <=> p.character_set_name
             AND c.collation_name <=> p.collation_name THEN 'OK' ELSE 'CONFLICT' END,
       CONCAT(IFNULL(c.column_type, 'missing'), ' ', IFNULL(c.character_set_name, '-'), '/', IFNULL(c.collation_name, '-'),
              ' vs ', IFNULL(p.column_type, 'missing'), ' ', IFNULL(p.character_set_name, '-'), '/', IFNULL(p.collation_name, '-'))
FROM (SELECT 1 AS one) x
LEFT JOIN information_schema.columns c
       ON c.table_schema = DATABASE() AND c.table_name = 'request_invoice' AND c.column_name = 'repair_cycle_id'
LEFT JOIN information_schema.columns p
       ON p.table_schema = DATABASE() AND p.table_name = 'repair_cycle' AND p.column_name = 'id';

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'type request_invoice.request_id = repair_cycle.request_id',
       CASE WHEN c.column_type IS NOT NULL AND c.column_type = p.column_type
             AND c.character_set_name <=> p.character_set_name
             AND c.collation_name <=> p.collation_name THEN 'OK' ELSE 'CONFLICT' END,
       CONCAT(IFNULL(c.column_type, 'missing'), ' ', IFNULL(c.character_set_name, '-'), '/', IFNULL(c.collation_name, '-'),
              ' vs ', IFNULL(p.column_type, 'missing'), ' ', IFNULL(p.character_set_name, '-'), '/', IFNULL(p.collation_name, '-'))
FROM (SELECT 1 AS one) x
LEFT JOIN information_schema.columns c
       ON c.table_schema = DATABASE() AND c.table_name = 'request_invoice' AND c.column_name = 'request_id'
LEFT JOIN information_schema.columns p
       ON p.table_schema = DATABASE() AND p.table_name = 'repair_cycle' AND p.column_name = 'request_id';

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'type repair_cycle.purchase_task_id = purchase_task.id',
       CASE WHEN c.column_type IS NOT NULL AND c.column_type = p.column_type
             AND c.character_set_name <=> p.character_set_name
             AND c.collation_name <=> p.collation_name THEN 'OK' ELSE 'CONFLICT' END,
       CONCAT(IFNULL(c.column_type, 'missing'), ' ', IFNULL(c.character_set_name, '-'), '/', IFNULL(c.collation_name, '-'),
              ' vs ', IFNULL(p.column_type, 'missing'), ' ', IFNULL(p.character_set_name, '-'), '/', IFNULL(p.collation_name, '-'))
FROM (SELECT 1 AS one) x
LEFT JOIN information_schema.columns c
       ON c.table_schema = DATABASE() AND c.table_name = 'repair_cycle' AND c.column_name = 'purchase_task_id'
LEFT JOIN information_schema.columns p
       ON p.table_schema = DATABASE() AND p.table_name = 'purchase_task' AND p.column_name = 'id';

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'type repair_cycle.request_id = purchase_task.request_id',
       CASE WHEN c.column_type IS NOT NULL AND c.column_type = p.column_type
             AND c.character_set_name <=> p.character_set_name
             AND c.collation_name <=> p.collation_name THEN 'OK' ELSE 'CONFLICT' END,
       CONCAT(IFNULL(c.column_type, 'missing'), ' ', IFNULL(c.character_set_name, '-'), '/', IFNULL(c.collation_name, '-'),
              ' vs ', IFNULL(p.column_type, 'missing'), ' ', IFNULL(p.character_set_name, '-'), '/', IFNULL(p.collation_name, '-'))
FROM (SELECT 1 AS one) x
LEFT JOIN information_schema.columns c
       ON c.table_schema = DATABASE() AND c.table_name = 'repair_cycle' AND c.column_name = 'request_id'
LEFT JOIN information_schema.columns p
       ON p.table_schema = DATABASE() AND p.table_name = 'purchase_task' AND p.column_name = 'request_id';

-- the triggers read this column: it must be exactly varchar(16) NOT NULL, as in 05
-- (an ENUM or another type would change values before the trigger sees them)
INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'column request_invoice.invoice_type varchar(16) NOT NULL',
       CASE WHEN COUNT(*) = 1
             AND LOWER(MAX(column_type)) = 'varchar(16)'
             AND MAX(is_nullable) = 'NO' THEN 'OK'
            ELSE 'CONFLICT' END,
       IF(COUNT(*) = 0, 'missing',
          CONCAT('found ', MAX(column_type), ', is_nullable=', MAX(is_nullable)))
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'request_invoice' AND column_name = 'invoice_type';

-- request_id must exist and be NOT NULL on all three tables (as in 05): the composite FKs compare it,
-- and a NULL request_id would let a row skip the same-request check entirely
INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'column request_invoice.request_id NOT NULL',
       CASE WHEN COUNT(*) = 1 AND MAX(is_nullable) = 'NO' THEN 'OK' ELSE 'CONFLICT' END,
       IF(COUNT(*) = 0, 'missing',
          CONCAT('found ', MAX(column_type), ', is_nullable=', MAX(is_nullable)))
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'request_invoice' AND column_name = 'request_id';

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'column purchase_task.request_id NOT NULL',
       CASE WHEN COUNT(*) = 1 AND MAX(is_nullable) = 'NO' THEN 'OK' ELSE 'CONFLICT' END,
       IF(COUNT(*) = 0, 'missing',
          CONCAT('found ', MAX(column_type), ', is_nullable=', MAX(is_nullable)))
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'purchase_task' AND column_name = 'request_id';

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'column repair_cycle.request_id NOT NULL',
       CASE WHEN COUNT(*) = 1 AND MAX(is_nullable) = 'NO' THEN 'OK' ELSE 'CONFLICT' END,
       IF(COUNT(*) = 0, 'missing',
          CONCAT('found ', MAX(column_type), ', is_nullable=', MAX(is_nullable)))
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'repair_cycle' AND column_name = 'request_id';

-- ---------- A3) unique keys (id, request_id): by name, then by full definition ----------
-- Every index of the table is read from information_schema.statistics and compared on its FULL
-- definition, not on its name: "exact" = UNIQUE (non_unique = 0), columns exactly id,request_id in this
-- order, no prefix length (sub_part IS NULL), index type BTREE.
--   no index with the 06 name, none exact            -> WILL_CREATE
--   no index with the 06 name, another one is exact  -> EXISTS_EQUIVALENT (nothing is added; the FKs use it)
--   the 06 name exists and is exact                  -> EXISTS_OK
--   the 06 name exists with another definition       -> CONFLICT
-- A unique index on other columns (e.g. request_id,id), a non-unique index, or one with a prefix length
-- is never treated as equivalent.
INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'unique purchase_task.uk_purchase_task_id_request (id,request_id)',
       CASE WHEN g.named = 0 AND g.eq IS NULL THEN 'WILL_CREATE'
            WHEN g.named = 0                  THEN 'EXISTS_EQUIVALENT'
            WHEN g.named_ok = 1               THEN 'EXISTS_OK'
            ELSE 'CONFLICT' END,
       CASE WHEN g.named = 0 AND g.eq IS NULL THEN 'not present, and no equivalent unique index - will be created'
            WHEN g.named = 0 THEN CONCAT('not created: equivalent unique index already present under another name: ',
                                         g.eq, ' (keep it; the rollback must not drop it)')
            WHEN g.named_ok = 1 THEN CONCAT('present with the 06 definition',
                                            IFNULL(CONCAT('; equivalent index also present: ', g.eq), ''))
            ELSE CONCAT('found under the 06 name: ', g.named_def,
                        ' - expected UNIQUE BTREE (id,request_id) on full columns') END
FROM (SELECT COUNT(CASE WHEN i.index_name = 'uk_purchase_task_id_request' THEN 1 END) AS named,
             MAX(CASE WHEN i.index_name = 'uk_purchase_task_id_request' THEN i.exact END) AS named_ok,
             MAX(CASE WHEN i.index_name = 'uk_purchase_task_id_request' THEN i.def END) AS named_def,
             GROUP_CONCAT(CASE WHEN i.index_name <> 'uk_purchase_task_id_request' AND i.exact = 1
                               THEN i.index_name END ORDER BY i.index_name) AS eq
      FROM (SELECT index_name,
                   (MAX(non_unique) = 0
                    AND LOWER(GROUP_CONCAT(column_name ORDER BY seq_in_index)) = 'id,request_id'
                    AND MAX(sub_part) IS NULL
                    AND MIN(index_type) = 'BTREE' AND MAX(index_type) = 'BTREE') AS exact,
                   CONCAT(IF(MAX(non_unique) = 0, 'UNIQUE ', 'NON-UNIQUE '), MAX(index_type), ' (',
                          GROUP_CONCAT(CONCAT(column_name, IFNULL(CONCAT('(', sub_part, ')'), ''))
                                       ORDER BY seq_in_index), ')') AS def
            FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'purchase_task'
            GROUP BY index_name) i) g;

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'unique repair_cycle.uk_repair_cycle_id_request (id,request_id)',
       CASE WHEN g.named = 0 AND g.eq IS NULL THEN 'WILL_CREATE'
            WHEN g.named = 0                  THEN 'EXISTS_EQUIVALENT'
            WHEN g.named_ok = 1               THEN 'EXISTS_OK'
            ELSE 'CONFLICT' END,
       CASE WHEN g.named = 0 AND g.eq IS NULL THEN 'not present, and no equivalent unique index - will be created'
            WHEN g.named = 0 THEN CONCAT('not created: equivalent unique index already present under another name: ',
                                         g.eq, ' (keep it; the rollback must not drop it)')
            WHEN g.named_ok = 1 THEN CONCAT('present with the 06 definition',
                                            IFNULL(CONCAT('; equivalent index also present: ', g.eq), ''))
            ELSE CONCAT('found under the 06 name: ', g.named_def,
                        ' - expected UNIQUE BTREE (id,request_id) on full columns') END
FROM (SELECT COUNT(CASE WHEN i.index_name = 'uk_repair_cycle_id_request' THEN 1 END) AS named,
             MAX(CASE WHEN i.index_name = 'uk_repair_cycle_id_request' THEN i.exact END) AS named_ok,
             MAX(CASE WHEN i.index_name = 'uk_repair_cycle_id_request' THEN i.def END) AS named_def,
             GROUP_CONCAT(CASE WHEN i.index_name <> 'uk_repair_cycle_id_request' AND i.exact = 1
                               THEN i.index_name END ORDER BY i.index_name) AS eq
      FROM (SELECT index_name,
                   (MAX(non_unique) = 0
                    AND LOWER(GROUP_CONCAT(column_name ORDER BY seq_in_index)) = 'id,request_id'
                    AND MAX(sub_part) IS NULL
                    AND MIN(index_type) = 'BTREE' AND MAX(index_type) = 'BTREE') AS exact,
                   CONCAT(IF(MAX(non_unique) = 0, 'UNIQUE ', 'NON-UNIQUE '), MAX(index_type), ' (',
                          GROUP_CONCAT(CONCAT(column_name, IFNULL(CONCAT('(', sub_part, ')'), ''))
                                       ORDER BY seq_in_index), ')') AS def
            FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'repair_cycle'
            GROUP BY index_name) i) g;

-- ---------- A4) composite FKs: name, child table, full definition, and identical FKs under other names ----------
-- An FK "matches" only when ALL of these hold, checked on the whole constraint (never row by row):
--   child table in this schema; exactly two columns, in this order; every column row points to the
--   expected parent table in this same schema; parent columns id,request_id in this order;
--   ON UPDATE and ON DELETE both RESTRICT or NO ACTION.
--   A partial FK (one column), a 3-column FK, another column order, another parent or another schema
--   never matches.
-- Status per protection:
--   EXISTS_OK          the 06 name is used by exactly one constraint in the schema, and it is a matching FK.
--   EXISTS_EQUIVALENT  the 06 name is free and a matching FK exists under another name: not added again.
--   WILL_CREATE        the 06 name is free and no matching FK exists.
--   CONFLICT           the 06 name is used by anything that is not a matching FK (other definition,
--                      other table, other rules, a UNIQUE key, or more than one constraint).
-- A second row is CONFLICT when an FK with the same columns and parent exists under another name with
-- CASCADE / SET NULL / SET DEFAULT rules: not the same protection, resolve it manually.

-- request_invoice(purchase_task_id, request_id) -> purchase_task(id, request_id)
SET @tears06_inv_task_named := (
    SELECT COUNT(*) FROM information_schema.table_constraints
    WHERE table_schema = DATABASE() AND constraint_name = 'fk_invoice_purchase_task_same_request');
SET @tears06_inv_task_match := (
    SELECT GROUP_CONCAT(f.constraint_name ORDER BY f.constraint_name)
    FROM (SELECT k.constraint_name,
                 COUNT(*)                                                           AS col_count,
                 GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position)            AS cols,
                 GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS ref_cols,
                 MIN(k.referenced_table_schema) AS ref_schema_min, MAX(k.referenced_table_schema) AS ref_schema_max,
                 MIN(k.referenced_table_name)   AS ref_table_min,  MAX(k.referenced_table_name)   AS ref_table_max,
                 MAX(rc.update_rule) AS upd, MAX(rc.delete_rule) AS del
          FROM information_schema.key_column_usage k
          JOIN information_schema.referential_constraints rc
            ON rc.constraint_schema = k.constraint_schema
           AND rc.constraint_name = k.constraint_name
           AND rc.table_name = k.table_name
          WHERE k.table_schema = DATABASE() AND k.constraint_schema = DATABASE()
            AND k.table_name = 'request_invoice'
          GROUP BY k.constraint_name) f
    WHERE f.col_count = 2
      AND f.cols = 'purchase_task_id,request_id' AND f.ref_cols = 'id,request_id'
      AND f.ref_schema_min = DATABASE() AND f.ref_schema_max = DATABASE()
      AND f.ref_table_min = 'purchase_task' AND f.ref_table_max = 'purchase_task'
      AND f.upd IN ('RESTRICT', 'NO ACTION') AND f.del IN ('RESTRICT', 'NO ACTION'));
SET @tears06_inv_task_otherrules := (
    SELECT GROUP_CONCAT(CONCAT(f.constraint_name, ' (on update ', f.upd, ', on delete ', f.del, ')')
                        ORDER BY f.constraint_name)
    FROM (SELECT k.constraint_name,
                 COUNT(*)                                                           AS col_count,
                 GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position)            AS cols,
                 GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS ref_cols,
                 MIN(k.referenced_table_schema) AS ref_schema_min, MAX(k.referenced_table_schema) AS ref_schema_max,
                 MIN(k.referenced_table_name)   AS ref_table_min,  MAX(k.referenced_table_name)   AS ref_table_max,
                 MAX(rc.update_rule) AS upd, MAX(rc.delete_rule) AS del
          FROM information_schema.key_column_usage k
          JOIN information_schema.referential_constraints rc
            ON rc.constraint_schema = k.constraint_schema
           AND rc.constraint_name = k.constraint_name
           AND rc.table_name = k.table_name
          WHERE k.table_schema = DATABASE() AND k.constraint_schema = DATABASE()
            AND k.table_name = 'request_invoice'
          GROUP BY k.constraint_name) f
    WHERE f.constraint_name <> 'fk_invoice_purchase_task_same_request'
      AND f.col_count = 2
      AND f.cols = 'purchase_task_id,request_id' AND f.ref_cols = 'id,request_id'
      AND f.ref_schema_min = DATABASE() AND f.ref_schema_max = DATABASE()
      AND f.ref_table_min = 'purchase_task' AND f.ref_table_max = 'purchase_task'
      AND NOT (f.upd IN ('RESTRICT', 'NO ACTION') AND f.del IN ('RESTRICT', 'NO ACTION')));

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'fk request_invoice.fk_invoice_purchase_task_same_request',
       CASE WHEN @tears06_inv_task_named = 0 AND @tears06_inv_task_match IS NULL THEN 'WILL_CREATE'
            WHEN @tears06_inv_task_named = 0 THEN 'EXISTS_EQUIVALENT'
            WHEN @tears06_inv_task_named = 1
             AND FIND_IN_SET('fk_invoice_purchase_task_same_request', @tears06_inv_task_match) > 0 THEN 'EXISTS_OK'
            ELSE 'CONFLICT' END,
       CASE WHEN @tears06_inv_task_named = 0 AND @tears06_inv_task_match IS NULL THEN 'not present'
            WHEN @tears06_inv_task_named = 0 THEN
                 CONCAT('not present; identical FK already exists as ', @tears06_inv_task_match,
                        ' - will not be added again')
            ELSE CONCAT_WS('; ',
                 CONCAT('constraints with this name: ',
                        (SELECT GROUP_CONCAT(CONCAT(table_name, ':', constraint_type) ORDER BY table_name)
                         FROM information_schema.table_constraints
                         WHERE table_schema = DATABASE()
                           AND constraint_name = 'fk_invoice_purchase_task_same_request')),
                 CONCAT('definition: ',
                        (SELECT GROUP_CONCAT(d.def SEPARATOR ' | ')
                         FROM (SELECT CONCAT(table_name, '(', GROUP_CONCAT(column_name ORDER BY ordinal_position),
                                             ') -> ', IFNULL(MAX(referenced_table_name), '-'), '(',
                                             IFNULL(GROUP_CONCAT(referenced_column_name ORDER BY ordinal_position), '-'),
                                             ')') AS def
                               FROM information_schema.key_column_usage
                               WHERE table_schema = DATABASE()
                                 AND constraint_name = 'fk_invoice_purchase_task_same_request'
                               GROUP BY table_name) d)),
                 CONCAT('rules: ',
                        (SELECT GROUP_CONCAT(CONCAT(table_name, ' on update ', update_rule, ', on delete ', delete_rule))
                         FROM information_schema.referential_constraints
                         WHERE constraint_schema = DATABASE()
                           AND constraint_name = 'fk_invoice_purchase_task_same_request')),
                 CONCAT('matching FKs on request_invoice: ', IFNULL(@tears06_inv_task_match, 'none'))) END;

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'fk rules: other FK on request_invoice(purchase_task_id,request_id) -> purchase_task(id,request_id)',
       IF(@tears06_inv_task_otherrules IS NULL, 'OK', 'CONFLICT'),
       IFNULL(CONCAT('found with other ON UPDATE / ON DELETE rules: ', @tears06_inv_task_otherrules), 'none');

-- request_invoice(repair_cycle_id, request_id) -> repair_cycle(id, request_id)
SET @tears06_inv_cycle_named := (
    SELECT COUNT(*) FROM information_schema.table_constraints
    WHERE table_schema = DATABASE() AND constraint_name = 'fk_invoice_repair_cycle_same_request');
SET @tears06_inv_cycle_match := (
    SELECT GROUP_CONCAT(f.constraint_name ORDER BY f.constraint_name)
    FROM (SELECT k.constraint_name,
                 COUNT(*)                                                           AS col_count,
                 GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position)            AS cols,
                 GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS ref_cols,
                 MIN(k.referenced_table_schema) AS ref_schema_min, MAX(k.referenced_table_schema) AS ref_schema_max,
                 MIN(k.referenced_table_name)   AS ref_table_min,  MAX(k.referenced_table_name)   AS ref_table_max,
                 MAX(rc.update_rule) AS upd, MAX(rc.delete_rule) AS del
          FROM information_schema.key_column_usage k
          JOIN information_schema.referential_constraints rc
            ON rc.constraint_schema = k.constraint_schema
           AND rc.constraint_name = k.constraint_name
           AND rc.table_name = k.table_name
          WHERE k.table_schema = DATABASE() AND k.constraint_schema = DATABASE()
            AND k.table_name = 'request_invoice'
          GROUP BY k.constraint_name) f
    WHERE f.col_count = 2
      AND f.cols = 'repair_cycle_id,request_id' AND f.ref_cols = 'id,request_id'
      AND f.ref_schema_min = DATABASE() AND f.ref_schema_max = DATABASE()
      AND f.ref_table_min = 'repair_cycle' AND f.ref_table_max = 'repair_cycle'
      AND f.upd IN ('RESTRICT', 'NO ACTION') AND f.del IN ('RESTRICT', 'NO ACTION'));
SET @tears06_inv_cycle_otherrules := (
    SELECT GROUP_CONCAT(CONCAT(f.constraint_name, ' (on update ', f.upd, ', on delete ', f.del, ')')
                        ORDER BY f.constraint_name)
    FROM (SELECT k.constraint_name,
                 COUNT(*)                                                           AS col_count,
                 GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position)            AS cols,
                 GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS ref_cols,
                 MIN(k.referenced_table_schema) AS ref_schema_min, MAX(k.referenced_table_schema) AS ref_schema_max,
                 MIN(k.referenced_table_name)   AS ref_table_min,  MAX(k.referenced_table_name)   AS ref_table_max,
                 MAX(rc.update_rule) AS upd, MAX(rc.delete_rule) AS del
          FROM information_schema.key_column_usage k
          JOIN information_schema.referential_constraints rc
            ON rc.constraint_schema = k.constraint_schema
           AND rc.constraint_name = k.constraint_name
           AND rc.table_name = k.table_name
          WHERE k.table_schema = DATABASE() AND k.constraint_schema = DATABASE()
            AND k.table_name = 'request_invoice'
          GROUP BY k.constraint_name) f
    WHERE f.constraint_name <> 'fk_invoice_repair_cycle_same_request'
      AND f.col_count = 2
      AND f.cols = 'repair_cycle_id,request_id' AND f.ref_cols = 'id,request_id'
      AND f.ref_schema_min = DATABASE() AND f.ref_schema_max = DATABASE()
      AND f.ref_table_min = 'repair_cycle' AND f.ref_table_max = 'repair_cycle'
      AND NOT (f.upd IN ('RESTRICT', 'NO ACTION') AND f.del IN ('RESTRICT', 'NO ACTION')));

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'fk request_invoice.fk_invoice_repair_cycle_same_request',
       CASE WHEN @tears06_inv_cycle_named = 0 AND @tears06_inv_cycle_match IS NULL THEN 'WILL_CREATE'
            WHEN @tears06_inv_cycle_named = 0 THEN 'EXISTS_EQUIVALENT'
            WHEN @tears06_inv_cycle_named = 1
             AND FIND_IN_SET('fk_invoice_repair_cycle_same_request', @tears06_inv_cycle_match) > 0 THEN 'EXISTS_OK'
            ELSE 'CONFLICT' END,
       CASE WHEN @tears06_inv_cycle_named = 0 AND @tears06_inv_cycle_match IS NULL THEN 'not present'
            WHEN @tears06_inv_cycle_named = 0 THEN
                 CONCAT('not present; identical FK already exists as ', @tears06_inv_cycle_match,
                        ' - will not be added again')
            ELSE CONCAT_WS('; ',
                 CONCAT('constraints with this name: ',
                        (SELECT GROUP_CONCAT(CONCAT(table_name, ':', constraint_type) ORDER BY table_name)
                         FROM information_schema.table_constraints
                         WHERE table_schema = DATABASE()
                           AND constraint_name = 'fk_invoice_repair_cycle_same_request')),
                 CONCAT('definition: ',
                        (SELECT GROUP_CONCAT(d.def SEPARATOR ' | ')
                         FROM (SELECT CONCAT(table_name, '(', GROUP_CONCAT(column_name ORDER BY ordinal_position),
                                             ') -> ', IFNULL(MAX(referenced_table_name), '-'), '(',
                                             IFNULL(GROUP_CONCAT(referenced_column_name ORDER BY ordinal_position), '-'),
                                             ')') AS def
                               FROM information_schema.key_column_usage
                               WHERE table_schema = DATABASE()
                                 AND constraint_name = 'fk_invoice_repair_cycle_same_request'
                               GROUP BY table_name) d)),
                 CONCAT('rules: ',
                        (SELECT GROUP_CONCAT(CONCAT(table_name, ' on update ', update_rule, ', on delete ', delete_rule))
                         FROM information_schema.referential_constraints
                         WHERE constraint_schema = DATABASE()
                           AND constraint_name = 'fk_invoice_repair_cycle_same_request')),
                 CONCAT('matching FKs on request_invoice: ', IFNULL(@tears06_inv_cycle_match, 'none'))) END;

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'fk rules: other FK on request_invoice(repair_cycle_id,request_id) -> repair_cycle(id,request_id)',
       IF(@tears06_inv_cycle_otherrules IS NULL, 'OK', 'CONFLICT'),
       IFNULL(CONCAT('found with other ON UPDATE / ON DELETE rules: ', @tears06_inv_cycle_otherrules), 'none');

-- repair_cycle(purchase_task_id, request_id) -> purchase_task(id, request_id)
SET @tears06_cycle_task_named := (
    SELECT COUNT(*) FROM information_schema.table_constraints
    WHERE table_schema = DATABASE() AND constraint_name = 'fk_repair_cycle_purchase_task_same_request');
SET @tears06_cycle_task_match := (
    SELECT GROUP_CONCAT(f.constraint_name ORDER BY f.constraint_name)
    FROM (SELECT k.constraint_name,
                 COUNT(*)                                                           AS col_count,
                 GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position)            AS cols,
                 GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS ref_cols,
                 MIN(k.referenced_table_schema) AS ref_schema_min, MAX(k.referenced_table_schema) AS ref_schema_max,
                 MIN(k.referenced_table_name)   AS ref_table_min,  MAX(k.referenced_table_name)   AS ref_table_max,
                 MAX(rc.update_rule) AS upd, MAX(rc.delete_rule) AS del
          FROM information_schema.key_column_usage k
          JOIN information_schema.referential_constraints rc
            ON rc.constraint_schema = k.constraint_schema
           AND rc.constraint_name = k.constraint_name
           AND rc.table_name = k.table_name
          WHERE k.table_schema = DATABASE() AND k.constraint_schema = DATABASE()
            AND k.table_name = 'repair_cycle'
          GROUP BY k.constraint_name) f
    WHERE f.col_count = 2
      AND f.cols = 'purchase_task_id,request_id' AND f.ref_cols = 'id,request_id'
      AND f.ref_schema_min = DATABASE() AND f.ref_schema_max = DATABASE()
      AND f.ref_table_min = 'purchase_task' AND f.ref_table_max = 'purchase_task'
      AND f.upd IN ('RESTRICT', 'NO ACTION') AND f.del IN ('RESTRICT', 'NO ACTION'));
SET @tears06_cycle_task_otherrules := (
    SELECT GROUP_CONCAT(CONCAT(f.constraint_name, ' (on update ', f.upd, ', on delete ', f.del, ')')
                        ORDER BY f.constraint_name)
    FROM (SELECT k.constraint_name,
                 COUNT(*)                                                           AS col_count,
                 GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position)            AS cols,
                 GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS ref_cols,
                 MIN(k.referenced_table_schema) AS ref_schema_min, MAX(k.referenced_table_schema) AS ref_schema_max,
                 MIN(k.referenced_table_name)   AS ref_table_min,  MAX(k.referenced_table_name)   AS ref_table_max,
                 MAX(rc.update_rule) AS upd, MAX(rc.delete_rule) AS del
          FROM information_schema.key_column_usage k
          JOIN information_schema.referential_constraints rc
            ON rc.constraint_schema = k.constraint_schema
           AND rc.constraint_name = k.constraint_name
           AND rc.table_name = k.table_name
          WHERE k.table_schema = DATABASE() AND k.constraint_schema = DATABASE()
            AND k.table_name = 'repair_cycle'
          GROUP BY k.constraint_name) f
    WHERE f.constraint_name <> 'fk_repair_cycle_purchase_task_same_request'
      AND f.col_count = 2
      AND f.cols = 'purchase_task_id,request_id' AND f.ref_cols = 'id,request_id'
      AND f.ref_schema_min = DATABASE() AND f.ref_schema_max = DATABASE()
      AND f.ref_table_min = 'purchase_task' AND f.ref_table_max = 'purchase_task'
      AND NOT (f.upd IN ('RESTRICT', 'NO ACTION') AND f.del IN ('RESTRICT', 'NO ACTION')));

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'fk repair_cycle.fk_repair_cycle_purchase_task_same_request',
       CASE WHEN @tears06_cycle_task_named = 0 AND @tears06_cycle_task_match IS NULL THEN 'WILL_CREATE'
            WHEN @tears06_cycle_task_named = 0 THEN 'EXISTS_EQUIVALENT'
            WHEN @tears06_cycle_task_named = 1
             AND FIND_IN_SET('fk_repair_cycle_purchase_task_same_request', @tears06_cycle_task_match) > 0 THEN 'EXISTS_OK'
            ELSE 'CONFLICT' END,
       CASE WHEN @tears06_cycle_task_named = 0 AND @tears06_cycle_task_match IS NULL THEN 'not present'
            WHEN @tears06_cycle_task_named = 0 THEN
                 CONCAT('not present; identical FK already exists as ', @tears06_cycle_task_match,
                        ' - will not be added again')
            ELSE CONCAT_WS('; ',
                 CONCAT('constraints with this name: ',
                        (SELECT GROUP_CONCAT(CONCAT(table_name, ':', constraint_type) ORDER BY table_name)
                         FROM information_schema.table_constraints
                         WHERE table_schema = DATABASE()
                           AND constraint_name = 'fk_repair_cycle_purchase_task_same_request')),
                 CONCAT('definition: ',
                        (SELECT GROUP_CONCAT(d.def SEPARATOR ' | ')
                         FROM (SELECT CONCAT(table_name, '(', GROUP_CONCAT(column_name ORDER BY ordinal_position),
                                             ') -> ', IFNULL(MAX(referenced_table_name), '-'), '(',
                                             IFNULL(GROUP_CONCAT(referenced_column_name ORDER BY ordinal_position), '-'),
                                             ')') AS def
                               FROM information_schema.key_column_usage
                               WHERE table_schema = DATABASE()
                                 AND constraint_name = 'fk_repair_cycle_purchase_task_same_request'
                               GROUP BY table_name) d)),
                 CONCAT('rules: ',
                        (SELECT GROUP_CONCAT(CONCAT(table_name, ' on update ', update_rule, ', on delete ', delete_rule))
                         FROM information_schema.referential_constraints
                         WHERE constraint_schema = DATABASE()
                           AND constraint_name = 'fk_repair_cycle_purchase_task_same_request')),
                 CONCAT('matching FKs on repair_cycle: ', IFNULL(@tears06_cycle_task_match, 'none'))) END;

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'fk rules: other FK on repair_cycle(purchase_task_id,request_id) -> purchase_task(id,request_id)',
       IF(@tears06_cycle_task_otherrules IS NULL, 'OK', 'CONFLICT'),
       IFNULL(CONCAT('found with other ON UPDATE / ON DELETE rules: ', @tears06_cycle_task_otherrules), 'none');

-- ---------- A5) triggers: absent, current, outdated, or not recognized as this script's ----------
-- Trigger state, decided per trigger name (read again in D0 / D2 right before any trigger DDL, and in D3):
--   ABSENT          no trigger with this name                                   -> will be created
--   CURRENT         recognized as 06's (see below) and its body is identical to the body in PART D,
--                   compared byte for byte after removing spaces, tabs and line breaks -> left unchanged
--   OWNED_OUTDATED  recognized as 06's but its body differs                     -> will be replaced
--   FOREIGN         anything else under this name                               -> never dropped or replaced
-- Ownership is a HEURISTIC, not proof: a trigger counts as "this script's own" when it has the expected
-- name, table (request_invoice), timing (BEFORE) and event, AND its body contains the owner marker
--   tears06-owner:request-invoice-link:7c1e9a4b
-- (declared as an unused local variable, because comments are stripped by the client). The marker is
-- unique to this project, and the pre-check stops if it appears in any other trigger; still, anyone who
-- copies the marker into another trigger with the same name would make that trigger look like 06's and
-- it could be replaced automatically. The older marker [tears-06] (in the error messages) is NOT accepted
-- as ownership: a trigger with only that marker is treated as not 06's and is never dropped.
-- The expected body below must stay identical to the two CREATE TRIGGER bodies in PART D.
SET @tears06_owner_marker := 'tears06-owner:request-invoice-link:7c1e9a4b';
SET @tears06_trg_body := CONCAT(
    'BEGIN',
    'DECLAREtears06_owner_markerVARCHAR(64)DEFAULT''tears06-owner:request-invoice-link:7c1e9a4b'';',
    'IFBINARYNEW.invoice_type=''PURCHASE''THEN',
    'IFNEW.purchase_task_idISNULLORNEW.repair_cycle_idISNOTNULLTHEN',
    'SIGNALSQLSTATE''45000''',
    'SETMESSAGE_TEXT=''[tears-06]PURCHASEinvoicerequirespurchase_task_idandnorepair_cycle_id'';',
    'ENDIF;',
    'ELSEIFBINARYNEW.invoice_type=''REPAIR''THEN',
    'IFNEW.repair_cycle_idISNULLORNEW.purchase_task_idISNOTNULLTHEN',
    'SIGNALSQLSTATE''45000''',
    'SETMESSAGE_TEXT=''[tears-06]REPAIRinvoicerequiresrepair_cycle_idandnopurchase_task_id'';',
    'ENDIF;',
    'ELSE',
    'SIGNALSQLSTATE''45000''',
    'SETMESSAGE_TEXT=''[tears-06]unsupportedinvoice_type(allowed:PURCHASE,REPAIR)'';',
    'ENDIF;',
    'END');
SET @tears06_bi_state := (
    SELECT CASE
        WHEN COUNT(*) = 0 THEN 'ABSENT'
        WHEN MAX(event_object_table) = 'request_invoice' AND MAX(action_timing) = 'BEFORE'
         AND MAX(event_manipulation) = 'INSERT'
         AND MAX(action_statement) LIKE CONCAT('%', @tears06_owner_marker, '%') THEN
             IF(BINARY REPLACE(REPLACE(REPLACE(REPLACE(MAX(action_statement), ' ', ''), CHAR(9), ''), CHAR(10), ''), CHAR(13), '')
                = BINARY @tears06_trg_body, 'CURRENT', 'OWNED_OUTDATED')
        ELSE 'FOREIGN' END
    FROM information_schema.triggers
    WHERE trigger_schema = DATABASE() AND trigger_name = 'trg_request_invoice_link_bi');
SET @tears06_bu_state := (
    SELECT CASE
        WHEN COUNT(*) = 0 THEN 'ABSENT'
        WHEN MAX(event_object_table) = 'request_invoice' AND MAX(action_timing) = 'BEFORE'
         AND MAX(event_manipulation) = 'UPDATE'
         AND MAX(action_statement) LIKE CONCAT('%', @tears06_owner_marker, '%') THEN
             IF(BINARY REPLACE(REPLACE(REPLACE(REPLACE(MAX(action_statement), ' ', ''), CHAR(9), ''), CHAR(10), ''), CHAR(13), '')
                = BINARY @tears06_trg_body, 'CURRENT', 'OWNED_OUTDATED')
        ELSE 'FOREIGN' END
    FROM information_schema.triggers
    WHERE trigger_schema = DATABASE() AND trigger_name = 'trg_request_invoice_link_bu');
-- the owner marker must not appear in any other trigger of this schema, otherwise it proves nothing
SET @tears06_marker_elsewhere := (
    SELECT GROUP_CONCAT(trigger_name ORDER BY trigger_name)
    FROM information_schema.triggers
    WHERE trigger_schema = DATABASE()
      AND trigger_name NOT IN ('trg_request_invoice_link_bi', 'trg_request_invoice_link_bu')
      AND action_statement LIKE CONCAT('%', @tears06_owner_marker, '%'));

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'trigger trg_request_invoice_link_bi (BEFORE INSERT ON request_invoice)',
       CASE @tears06_bi_state
            WHEN 'ABSENT'         THEN 'WILL_CREATE'
            WHEN 'CURRENT'        THEN 'UP_TO_DATE'
            WHEN 'OWNED_OUTDATED' THEN 'WILL_REPLACE'
            ELSE 'CONFLICT' END,
       CASE @tears06_bi_state
            WHEN 'ABSENT'         THEN 'not present - will be created'
            WHEN 'CURRENT'        THEN 'has the 06 owner marker and is identical to this version - left unchanged'
            WHEN 'OWNED_OUTDATED' THEN 'has the 06 owner marker but its body differs from this version - will be replaced'
            ELSE CONCAT('found ',
                        (SELECT CONCAT(action_timing, ' ', event_manipulation, ' ON ', event_object_table)
                         FROM information_schema.triggers
                         WHERE trigger_schema = DATABASE() AND trigger_name = 'trg_request_invoice_link_bi'),
                        ' without the 06 owner marker (or on another table / timing / event) - not recognized',
                        ' as 06''s; it will not be dropped or replaced. Check it and remove or rename it manually.') END;

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'trigger trg_request_invoice_link_bu (BEFORE UPDATE ON request_invoice)',
       CASE @tears06_bu_state
            WHEN 'ABSENT'         THEN 'WILL_CREATE'
            WHEN 'CURRENT'        THEN 'UP_TO_DATE'
            WHEN 'OWNED_OUTDATED' THEN 'WILL_REPLACE'
            ELSE 'CONFLICT' END,
       CASE @tears06_bu_state
            WHEN 'ABSENT'         THEN 'not present - will be created'
            WHEN 'CURRENT'        THEN 'has the 06 owner marker and is identical to this version - left unchanged'
            WHEN 'OWNED_OUTDATED' THEN 'has the 06 owner marker but its body differs from this version - will be replaced'
            ELSE CONCAT('found ',
                        (SELECT CONCAT(action_timing, ' ', event_manipulation, ' ON ', event_object_table)
                         FROM information_schema.triggers
                         WHERE trigger_schema = DATABASE() AND trigger_name = 'trg_request_invoice_link_bu'),
                        ' without the 06 owner marker (or on another table / timing / event) - not recognized',
                        ' as 06''s; it will not be dropped or replaced. Check it and remove or rename it manually.') END;

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'trigger owner marker is used only by the two 06 triggers',
       IF(@tears06_marker_elsewhere IS NULL, 'OK', 'CONFLICT'),
       IFNULL(CONCAT('marker also found in: ', @tears06_marker_elsewhere,
                     ' - ownership can no longer be told apart; resolve manually'), 'not used elsewhere');

-- PART D handles bi first, then bu (CREATE TRIGGER cannot be skipped conditionally, only stopped before).
-- It can leave bi unchanged only when bu also needs nothing, so "bi current, bu missing or outdated"
-- (e.g. a run that stopped between the two CREATE TRIGGER statements) cannot be completed automatically
-- without dropping a correct bi. It is a CONFLICT: run the MANUAL block at the end of this file, then re-run.
INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'trigger pair: work order bi -> bu',
       IF(@tears06_bi_state = 'CURRENT' AND @tears06_bu_state IN ('ABSENT', 'OWNED_OUTDATED'), 'CONFLICT', 'OK'),
       IF(@tears06_bi_state = 'CURRENT' AND @tears06_bu_state IN ('ABSENT', 'OWNED_OUTDATED'),
          'MANUAL STEP NEEDED: trg_request_invoice_link_bi is current but trg_request_invoice_link_bu must be created or replaced; run the MANUAL block for bu at the end of this file, then run this script again',
          CONCAT('bi=', @tears06_bi_state, ', bu=', @tears06_bu_state));

-- other triggers on request_invoice are kept as they are (5.7 allows several per timing/event); reported only
INSERT INTO tears06_precheck (check_name, status, detail)
SELECT CONCAT('other trigger ', trigger_name), 'INFO',
       CONCAT(action_timing, ' ', event_manipulation, ' ON request_invoice (kept unchanged)')
FROM information_schema.triggers
WHERE trigger_schema = DATABASE() AND event_object_table = 'request_invoice'
  AND trigger_name NOT IN ('trg_request_invoice_link_bi', 'trg_request_invoice_link_bu');

-- ---------- A6) existing rows must already satisfy the new rules ----------
-- (triggers do not check rows that already exist, and an FK cannot be added over violating rows)
-- LEFT JOIN: a link whose parent row is missing is reported as well as a parent of another request.
INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'data: invoice_type is supported and matches its link column',
       IF(COUNT(*) = 0, 'OK', 'CONFLICT'),
       CONCAT(COUNT(*), ' violating row(s); invoice ids: ',
              IFNULL(SUBSTRING(GROUP_CONCAT(id ORDER BY id), 1, 400), '-'))
FROM request_invoice
WHERE invoice_type IS NULL
   OR NOT ((BINARY invoice_type = 'PURCHASE' AND purchase_task_id IS NOT NULL AND repair_cycle_id IS NULL)
        OR (BINARY invoice_type = 'REPAIR'   AND repair_cycle_id IS NOT NULL AND purchase_task_id IS NULL));

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'data: invoice.purchase_task_id -> existing purchase task of the same request',
       IF(COUNT(*) = 0, 'OK', 'CONFLICT'),
       CONCAT(COUNT(*), ' violating row(s): ',
              IFNULL(SUM(t.id IS NULL), 0), ' with missing purchase task, ',
              IFNULL(SUM(t.id IS NOT NULL), 0), ' with a purchase task of another request; invoice ids: ',
              IFNULL(SUBSTRING(GROUP_CONCAT(i.id ORDER BY i.id), 1, 400), '-'))
FROM request_invoice i
LEFT JOIN purchase_task t ON t.id = i.purchase_task_id
WHERE i.purchase_task_id IS NOT NULL
  AND (t.id IS NULL OR NOT (t.request_id <=> i.request_id));

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'data: invoice.repair_cycle_id -> existing repair cycle of the same request',
       IF(COUNT(*) = 0, 'OK', 'CONFLICT'),
       CONCAT(COUNT(*), ' violating row(s): ',
              IFNULL(SUM(c.id IS NULL), 0), ' with missing repair cycle, ',
              IFNULL(SUM(c.id IS NOT NULL), 0), ' with a repair cycle of another request; invoice ids: ',
              IFNULL(SUBSTRING(GROUP_CONCAT(i.id ORDER BY i.id), 1, 400), '-'))
FROM request_invoice i
LEFT JOIN repair_cycle c ON c.id = i.repair_cycle_id
WHERE i.repair_cycle_id IS NOT NULL
  AND (c.id IS NULL OR NOT (c.request_id <=> i.request_id));

INSERT INTO tears06_precheck (check_name, status, detail)
SELECT 'data: repair_cycle.purchase_task_id -> existing purchase task of the same request',
       IF(COUNT(*) = 0, 'OK', 'CONFLICT'),
       CONCAT(COUNT(*), ' violating row(s): ',
              IFNULL(SUM(t.id IS NULL), 0), ' with missing purchase task, ',
              IFNULL(SUM(t.id IS NOT NULL), 0), ' with a purchase task of another request; repair_cycle ids: ',
              IFNULL(SUBSTRING(GROUP_CONCAT(c.id ORDER BY c.id), 1, 400), '-'))
FROM repair_cycle c
LEFT JOIN purchase_task t ON t.id = c.purchase_task_id
WHERE c.purchase_task_id IS NOT NULL
  AND (t.id IS NULL OR NOT (t.request_id <=> c.request_id));

-- ---------- pre-check report ----------
SELECT seq, status, check_name, detail FROM tears06_precheck ORDER BY seq;

-- ---------- guard: stop here, before any change, if anything conflicts ----------
-- On conflict the PREPARE below fails with:
--   ERROR 1146: Table '<schema>.tears06_STOPPED_conflicts_found_see_precheck_report' doesn't exist
-- Nothing has been changed at that point. Fix the CONFLICT rows above, then run the script again.
SET @tears06_conflicts := (SELECT COUNT(*) FROM tears06_precheck WHERE status = 'CONFLICT');
SELECT @tears06_conflicts AS conflicts_found;
SET @sql := IF(@tears06_conflicts = 0,
    'DO 0',
    'SELECT 1 FROM tears06_STOPPED_conflicts_found_see_precheck_report');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- =====================================================================
-- PART B – APPLY
-- Every step below re-reads the live schema. It adds only what is missing, skips what already has the
-- expected definition, and stops (ERROR 1146 on a tears06_STOPPED_* name) if a definition no longer
-- matches what the pre-check approved, e.g. because the schema was changed while this script ran.
-- =====================================================================

-- ---------- B1) UNIQUE (id, request_id) – FK targets ----------
-- Same full-definition test as A3, read again here: add the key only when neither the 06 name nor an
-- equivalent unique index exists; skip when either exists with the exact definition; stop
-- (ERROR 1146 on tears06_STOPPED_uk_*_changed) when the 06 name now has another definition.
SET @sql := (SELECT CASE
        WHEN g.named = 0 AND g.eq IS NULL THEN
            'ALTER TABLE purchase_task ADD CONSTRAINT uk_purchase_task_id_request UNIQUE (id, request_id)'
        WHEN g.named = 0   THEN 'DO 0'
        WHEN g.named_ok = 1 THEN 'DO 0'
        ELSE 'SELECT 1 FROM tears06_STOPPED_uk_purchase_task_changed' END
    FROM (SELECT COUNT(CASE WHEN i.index_name = 'uk_purchase_task_id_request' THEN 1 END) AS named,
                 MAX(CASE WHEN i.index_name = 'uk_purchase_task_id_request' THEN i.exact END) AS named_ok,
                 MAX(CASE WHEN i.index_name = 'uk_purchase_task_id_request' THEN i.def END) AS named_def,
                 GROUP_CONCAT(CASE WHEN i.index_name <> 'uk_purchase_task_id_request' AND i.exact = 1
                                   THEN i.index_name END ORDER BY i.index_name) AS eq
          FROM (SELECT index_name,
                       (MAX(non_unique) = 0
                        AND LOWER(GROUP_CONCAT(column_name ORDER BY seq_in_index)) = 'id,request_id'
                        AND MAX(sub_part) IS NULL
                        AND MIN(index_type) = 'BTREE' AND MAX(index_type) = 'BTREE') AS exact,
                       CONCAT(IF(MAX(non_unique) = 0, 'UNIQUE ', 'NON-UNIQUE '), MAX(index_type), ' (',
                              GROUP_CONCAT(CONCAT(column_name, IFNULL(CONCAT('(', sub_part, ')'), ''))
                                           ORDER BY seq_in_index), ')') AS def
                FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'purchase_task'
                GROUP BY index_name) i) g);
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT CASE
        WHEN g.named = 0 AND g.eq IS NULL THEN
            'ALTER TABLE repair_cycle ADD CONSTRAINT uk_repair_cycle_id_request UNIQUE (id, request_id)'
        WHEN g.named = 0   THEN 'DO 0'
        WHEN g.named_ok = 1 THEN 'DO 0'
        ELSE 'SELECT 1 FROM tears06_STOPPED_uk_repair_cycle_changed' END
    FROM (SELECT COUNT(CASE WHEN i.index_name = 'uk_repair_cycle_id_request' THEN 1 END) AS named,
                 MAX(CASE WHEN i.index_name = 'uk_repair_cycle_id_request' THEN i.exact END) AS named_ok,
                 MAX(CASE WHEN i.index_name = 'uk_repair_cycle_id_request' THEN i.def END) AS named_def,
                 GROUP_CONCAT(CASE WHEN i.index_name <> 'uk_repair_cycle_id_request' AND i.exact = 1
                                   THEN i.index_name END ORDER BY i.index_name) AS eq
          FROM (SELECT index_name,
                       (MAX(non_unique) = 0
                        AND LOWER(GROUP_CONCAT(column_name ORDER BY seq_in_index)) = 'id,request_id'
                        AND MAX(sub_part) IS NULL
                        AND MIN(index_type) = 'BTREE' AND MAX(index_type) = 'BTREE') AS exact,
                       CONCAT(IF(MAX(non_unique) = 0, 'UNIQUE ', 'NON-UNIQUE '), MAX(index_type), ' (',
                              GROUP_CONCAT(CONCAT(column_name, IFNULL(CONCAT('(', sub_part, ')'), ''))
                                           ORDER BY seq_in_index), ')') AS def
                FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'repair_cycle'
                GROUP BY index_name) i) g);
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- B2) composite FKs (same request) ----------
-- The same checks as A4 run again here, right before each ALTER TABLE, in this order:
--   1) otherrules: an FK on the same columns and parent under another name with CASCADE / SET NULL /
--      SET DEFAULT rules -> stop; a RESTRICT FK is never added beside it;
--   2) the 06 name is free and no fully matching FK exists -> ADD the FK;
--   3) the 06 name is free and a fully matching FK exists under another name -> skip (no duplicate);
--   4) the 06 name is used by exactly one constraint and it is a fully matching FK -> skip;
--   5) anything else (the name used by another definition, table or constraint type) -> stop.
-- An FK is never skipped for its name alone.

-- request_invoice(purchase_task_id, request_id) -> purchase_task(id, request_id)
SET @tears06_inv_task_named := (
    SELECT COUNT(*) FROM information_schema.table_constraints
    WHERE table_schema = DATABASE() AND constraint_name = 'fk_invoice_purchase_task_same_request');
SET @tears06_inv_task_match := (
    SELECT GROUP_CONCAT(f.constraint_name ORDER BY f.constraint_name)
    FROM (SELECT k.constraint_name,
                 COUNT(*)                                                           AS col_count,
                 GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position)            AS cols,
                 GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS ref_cols,
                 MIN(k.referenced_table_schema) AS ref_schema_min, MAX(k.referenced_table_schema) AS ref_schema_max,
                 MIN(k.referenced_table_name)   AS ref_table_min,  MAX(k.referenced_table_name)   AS ref_table_max,
                 MAX(rc.update_rule) AS upd, MAX(rc.delete_rule) AS del
          FROM information_schema.key_column_usage k
          JOIN information_schema.referential_constraints rc
            ON rc.constraint_schema = k.constraint_schema
           AND rc.constraint_name = k.constraint_name
           AND rc.table_name = k.table_name
          WHERE k.table_schema = DATABASE() AND k.constraint_schema = DATABASE()
            AND k.table_name = 'request_invoice'
          GROUP BY k.constraint_name) f
    WHERE f.col_count = 2
      AND f.cols = 'purchase_task_id,request_id' AND f.ref_cols = 'id,request_id'
      AND f.ref_schema_min = DATABASE() AND f.ref_schema_max = DATABASE()
      AND f.ref_table_min = 'purchase_task' AND f.ref_table_max = 'purchase_task'
      AND f.upd IN ('RESTRICT', 'NO ACTION') AND f.del IN ('RESTRICT', 'NO ACTION'));
SET @tears06_inv_task_otherrules := (
    SELECT GROUP_CONCAT(CONCAT(f.constraint_name, ' (on update ', f.upd, ', on delete ', f.del, ')')
                        ORDER BY f.constraint_name)
    FROM (SELECT k.constraint_name,
                 COUNT(*)                                                           AS col_count,
                 GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position)            AS cols,
                 GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS ref_cols,
                 MIN(k.referenced_table_schema) AS ref_schema_min, MAX(k.referenced_table_schema) AS ref_schema_max,
                 MIN(k.referenced_table_name)   AS ref_table_min,  MAX(k.referenced_table_name)   AS ref_table_max,
                 MAX(rc.update_rule) AS upd, MAX(rc.delete_rule) AS del
          FROM information_schema.key_column_usage k
          JOIN information_schema.referential_constraints rc
            ON rc.constraint_schema = k.constraint_schema
           AND rc.constraint_name = k.constraint_name
           AND rc.table_name = k.table_name
          WHERE k.table_schema = DATABASE() AND k.constraint_schema = DATABASE()
            AND k.table_name = 'request_invoice'
          GROUP BY k.constraint_name) f
    WHERE f.constraint_name <> 'fk_invoice_purchase_task_same_request'
      AND f.col_count = 2
      AND f.cols = 'purchase_task_id,request_id' AND f.ref_cols = 'id,request_id'
      AND f.ref_schema_min = DATABASE() AND f.ref_schema_max = DATABASE()
      AND f.ref_table_min = 'purchase_task' AND f.ref_table_max = 'purchase_task'
      AND NOT (f.upd IN ('RESTRICT', 'NO ACTION') AND f.del IN ('RESTRICT', 'NO ACTION')));
SET @sql := CASE
    WHEN @tears06_inv_task_otherrules IS NOT NULL THEN 'SELECT 1 FROM tears06_STOPPED_inv_task_fk_other_rules'
    WHEN @tears06_inv_task_named = 0 AND @tears06_inv_task_match IS NULL THEN
        'ALTER TABLE request_invoice ADD CONSTRAINT fk_invoice_purchase_task_same_request
             FOREIGN KEY (purchase_task_id, request_id) REFERENCES purchase_task (id, request_id)'
    WHEN @tears06_inv_task_named = 0 THEN 'DO 0'
    WHEN @tears06_inv_task_named = 1
     AND FIND_IN_SET('fk_invoice_purchase_task_same_request', @tears06_inv_task_match) > 0 THEN 'DO 0'
    ELSE 'SELECT 1 FROM tears06_STOPPED_fk_inv_task_changed' END;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- request_invoice(repair_cycle_id, request_id) -> repair_cycle(id, request_id)
SET @tears06_inv_cycle_named := (
    SELECT COUNT(*) FROM information_schema.table_constraints
    WHERE table_schema = DATABASE() AND constraint_name = 'fk_invoice_repair_cycle_same_request');
SET @tears06_inv_cycle_match := (
    SELECT GROUP_CONCAT(f.constraint_name ORDER BY f.constraint_name)
    FROM (SELECT k.constraint_name,
                 COUNT(*)                                                           AS col_count,
                 GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position)            AS cols,
                 GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS ref_cols,
                 MIN(k.referenced_table_schema) AS ref_schema_min, MAX(k.referenced_table_schema) AS ref_schema_max,
                 MIN(k.referenced_table_name)   AS ref_table_min,  MAX(k.referenced_table_name)   AS ref_table_max,
                 MAX(rc.update_rule) AS upd, MAX(rc.delete_rule) AS del
          FROM information_schema.key_column_usage k
          JOIN information_schema.referential_constraints rc
            ON rc.constraint_schema = k.constraint_schema
           AND rc.constraint_name = k.constraint_name
           AND rc.table_name = k.table_name
          WHERE k.table_schema = DATABASE() AND k.constraint_schema = DATABASE()
            AND k.table_name = 'request_invoice'
          GROUP BY k.constraint_name) f
    WHERE f.col_count = 2
      AND f.cols = 'repair_cycle_id,request_id' AND f.ref_cols = 'id,request_id'
      AND f.ref_schema_min = DATABASE() AND f.ref_schema_max = DATABASE()
      AND f.ref_table_min = 'repair_cycle' AND f.ref_table_max = 'repair_cycle'
      AND f.upd IN ('RESTRICT', 'NO ACTION') AND f.del IN ('RESTRICT', 'NO ACTION'));
SET @tears06_inv_cycle_otherrules := (
    SELECT GROUP_CONCAT(CONCAT(f.constraint_name, ' (on update ', f.upd, ', on delete ', f.del, ')')
                        ORDER BY f.constraint_name)
    FROM (SELECT k.constraint_name,
                 COUNT(*)                                                           AS col_count,
                 GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position)            AS cols,
                 GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS ref_cols,
                 MIN(k.referenced_table_schema) AS ref_schema_min, MAX(k.referenced_table_schema) AS ref_schema_max,
                 MIN(k.referenced_table_name)   AS ref_table_min,  MAX(k.referenced_table_name)   AS ref_table_max,
                 MAX(rc.update_rule) AS upd, MAX(rc.delete_rule) AS del
          FROM information_schema.key_column_usage k
          JOIN information_schema.referential_constraints rc
            ON rc.constraint_schema = k.constraint_schema
           AND rc.constraint_name = k.constraint_name
           AND rc.table_name = k.table_name
          WHERE k.table_schema = DATABASE() AND k.constraint_schema = DATABASE()
            AND k.table_name = 'request_invoice'
          GROUP BY k.constraint_name) f
    WHERE f.constraint_name <> 'fk_invoice_repair_cycle_same_request'
      AND f.col_count = 2
      AND f.cols = 'repair_cycle_id,request_id' AND f.ref_cols = 'id,request_id'
      AND f.ref_schema_min = DATABASE() AND f.ref_schema_max = DATABASE()
      AND f.ref_table_min = 'repair_cycle' AND f.ref_table_max = 'repair_cycle'
      AND NOT (f.upd IN ('RESTRICT', 'NO ACTION') AND f.del IN ('RESTRICT', 'NO ACTION')));
SET @sql := CASE
    WHEN @tears06_inv_cycle_otherrules IS NOT NULL THEN 'SELECT 1 FROM tears06_STOPPED_inv_cycle_fk_other_rules'
    WHEN @tears06_inv_cycle_named = 0 AND @tears06_inv_cycle_match IS NULL THEN
        'ALTER TABLE request_invoice ADD CONSTRAINT fk_invoice_repair_cycle_same_request
             FOREIGN KEY (repair_cycle_id, request_id) REFERENCES repair_cycle (id, request_id)'
    WHEN @tears06_inv_cycle_named = 0 THEN 'DO 0'
    WHEN @tears06_inv_cycle_named = 1
     AND FIND_IN_SET('fk_invoice_repair_cycle_same_request', @tears06_inv_cycle_match) > 0 THEN 'DO 0'
    ELSE 'SELECT 1 FROM tears06_STOPPED_fk_inv_cycle_changed' END;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- repair_cycle(purchase_task_id, request_id) -> purchase_task(id, request_id)
SET @tears06_cycle_task_named := (
    SELECT COUNT(*) FROM information_schema.table_constraints
    WHERE table_schema = DATABASE() AND constraint_name = 'fk_repair_cycle_purchase_task_same_request');
SET @tears06_cycle_task_match := (
    SELECT GROUP_CONCAT(f.constraint_name ORDER BY f.constraint_name)
    FROM (SELECT k.constraint_name,
                 COUNT(*)                                                           AS col_count,
                 GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position)            AS cols,
                 GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS ref_cols,
                 MIN(k.referenced_table_schema) AS ref_schema_min, MAX(k.referenced_table_schema) AS ref_schema_max,
                 MIN(k.referenced_table_name)   AS ref_table_min,  MAX(k.referenced_table_name)   AS ref_table_max,
                 MAX(rc.update_rule) AS upd, MAX(rc.delete_rule) AS del
          FROM information_schema.key_column_usage k
          JOIN information_schema.referential_constraints rc
            ON rc.constraint_schema = k.constraint_schema
           AND rc.constraint_name = k.constraint_name
           AND rc.table_name = k.table_name
          WHERE k.table_schema = DATABASE() AND k.constraint_schema = DATABASE()
            AND k.table_name = 'repair_cycle'
          GROUP BY k.constraint_name) f
    WHERE f.col_count = 2
      AND f.cols = 'purchase_task_id,request_id' AND f.ref_cols = 'id,request_id'
      AND f.ref_schema_min = DATABASE() AND f.ref_schema_max = DATABASE()
      AND f.ref_table_min = 'purchase_task' AND f.ref_table_max = 'purchase_task'
      AND f.upd IN ('RESTRICT', 'NO ACTION') AND f.del IN ('RESTRICT', 'NO ACTION'));
SET @tears06_cycle_task_otherrules := (
    SELECT GROUP_CONCAT(CONCAT(f.constraint_name, ' (on update ', f.upd, ', on delete ', f.del, ')')
                        ORDER BY f.constraint_name)
    FROM (SELECT k.constraint_name,
                 COUNT(*)                                                           AS col_count,
                 GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position)            AS cols,
                 GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS ref_cols,
                 MIN(k.referenced_table_schema) AS ref_schema_min, MAX(k.referenced_table_schema) AS ref_schema_max,
                 MIN(k.referenced_table_name)   AS ref_table_min,  MAX(k.referenced_table_name)   AS ref_table_max,
                 MAX(rc.update_rule) AS upd, MAX(rc.delete_rule) AS del
          FROM information_schema.key_column_usage k
          JOIN information_schema.referential_constraints rc
            ON rc.constraint_schema = k.constraint_schema
           AND rc.constraint_name = k.constraint_name
           AND rc.table_name = k.table_name
          WHERE k.table_schema = DATABASE() AND k.constraint_schema = DATABASE()
            AND k.table_name = 'repair_cycle'
          GROUP BY k.constraint_name) f
    WHERE f.constraint_name <> 'fk_repair_cycle_purchase_task_same_request'
      AND f.col_count = 2
      AND f.cols = 'purchase_task_id,request_id' AND f.ref_cols = 'id,request_id'
      AND f.ref_schema_min = DATABASE() AND f.ref_schema_max = DATABASE()
      AND f.ref_table_min = 'purchase_task' AND f.ref_table_max = 'purchase_task'
      AND NOT (f.upd IN ('RESTRICT', 'NO ACTION') AND f.del IN ('RESTRICT', 'NO ACTION')));
SET @sql := CASE
    WHEN @tears06_cycle_task_otherrules IS NOT NULL THEN 'SELECT 1 FROM tears06_STOPPED_cycle_task_fk_other_rules'
    WHEN @tears06_cycle_task_named = 0 AND @tears06_cycle_task_match IS NULL THEN
        'ALTER TABLE repair_cycle ADD CONSTRAINT fk_repair_cycle_purchase_task_same_request
             FOREIGN KEY (purchase_task_id, request_id) REFERENCES purchase_task (id, request_id)'
    WHEN @tears06_cycle_task_named = 0 THEN 'DO 0'
    WHEN @tears06_cycle_task_named = 1
     AND FIND_IN_SET('fk_repair_cycle_purchase_task_same_request', @tears06_cycle_task_match) > 0 THEN 'DO 0'
    ELSE 'SELECT 1 FROM tears06_STOPPED_fk_cycle_task_changed' END;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- =====================================================================
-- PART C – VERIFY keys (read-only; the triggers are verified in D3)
-- =====================================================================

-- composite FKs: expect each of the 3 protections below once, either under its 06 name or under the
-- identical FK reported as EXISTS_EQUIVALENT by the pre-check; rules RESTRICT / NO ACTION
SELECT k.table_name, k.constraint_name,
       GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position)            AS columns_,
       MAX(k.referenced_table_name)                                      AS referenced_table,
       GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position) AS referenced_columns,
       MAX(rc.update_rule) AS on_update, MAX(rc.delete_rule) AS on_delete
FROM information_schema.key_column_usage k
JOIN information_schema.referential_constraints rc
  ON rc.constraint_schema = k.table_schema AND rc.constraint_name = k.constraint_name
 AND rc.table_name = k.table_name
WHERE k.table_schema = DATABASE()
  AND k.table_name IN ('request_invoice', 'repair_cycle')
  AND k.referenced_table_schema = DATABASE()
  AND k.referenced_table_name IN ('purchase_task', 'repair_cycle')
GROUP BY k.table_name, k.constraint_name
HAVING referenced_columns = 'id,request_id'
ORDER BY k.table_name, columns_, k.constraint_name;

-- unique FK targets: expect at least one row with exact_definition = 'yes' for EACH of purchase_task and
-- repair_cycle, either under the 06 name (created now or EXISTS_OK) or under another name (EXISTS_EQUIVALENT).
-- Listed: every index with the 06 name (whatever its definition) and every index with the exact definition.
SELECT table_name, index_name, MAX(non_unique) AS non_unique, MAX(index_type) AS index_type,
       GROUP_CONCAT(CONCAT(column_name, IFNULL(CONCAT('(', sub_part, ')'), ''))
                    ORDER BY seq_in_index) AS columns_,
       IF(MAX(non_unique) = 0
          AND LOWER(GROUP_CONCAT(column_name ORDER BY seq_in_index)) = 'id,request_id'
          AND MAX(sub_part) IS NULL
          AND MIN(index_type) = 'BTREE' AND MAX(index_type) = 'BTREE', 'yes', 'NO') AS exact_definition,
       IF(MAX(index_name) IN ('uk_purchase_task_id_request', 'uk_repair_cycle_id_request'),
          '06 name', 'other name') AS name_kind
FROM information_schema.statistics
WHERE table_schema = DATABASE()
  AND table_name IN ('purchase_task', 'repair_cycle')
GROUP BY table_name, index_name
HAVING exact_definition = 'yes'
    OR MAX(index_name) IN ('uk_purchase_task_id_request', 'uk_repair_cycle_id_request')
ORDER BY table_name, name_kind, index_name;

-- FK checks are enforced only while foreign_key_checks = 1 (expected 1)
SELECT @@SESSION.foreign_key_checks AS session_fk_checks, @@GLOBAL.foreign_key_checks AS global_fk_checks;

DROP TEMPORARY TABLE IF EXISTS tears06_precheck;

-- =====================================================================
-- PART D – TRIGGERS (runs last)
-- MySQL 5.7 has no CREATE TRIGGER IF NOT EXISTS, CREATE / DROP TRIGGER cannot be prepared, and they are
-- not allowed inside stored programs. So a trigger statement cannot be skipped, only stopped before:
-- each gate below either lets the next trigger block run (DO 0) or ends the script on purpose with
-- ERROR 1146 on a table name that never exists. Read the NAME in that error (and the *_decision row
-- printed just before it):
--   * tears06_DONE_*     = intended end, SUCCESS: the triggers are already correct, nothing (more) to change.
--                          This is not a failure; PART A to PART C (and anything above the gate) have run.
--   * tears06_STOPPED_*  = stopped for safety, ACTION NEEDED: a conflict or a manual step. The gate itself
--                          changed nothing; read the name and the decision row, fix, then re-run.
-- Any other error (not 1146, or 1146 on another table name) is a real failure, not one of these gates.
-- A trigger is dropped only when it is recognized as 06's by the owner-marker heuristic (see A5: right
-- table, BEFORE, right event, owner marker in the body) AND its body differs from this version.
-- A correct trigger is never dropped.
-- =====================================================================

-- ---------- D0) live trigger state (same rules as A5, read again) ----------
-- Ownership is a HEURISTIC, not proof: a trigger counts as "this script's own" when it has the expected
-- name, table (request_invoice), timing (BEFORE) and event, AND its body contains the owner marker
--   tears06-owner:request-invoice-link:7c1e9a4b
-- (declared as an unused local variable, because comments are stripped by the client). The marker is
-- unique to this project, and the pre-check stops if it appears in any other trigger; still, anyone who
-- copies the marker into another trigger with the same name would make that trigger look like 06's and
-- it could be replaced automatically. The older marker [tears-06] (in the error messages) is NOT accepted
-- as ownership: a trigger with only that marker is treated as not 06's and is never dropped.
SET @tears06_owner_marker := 'tears06-owner:request-invoice-link:7c1e9a4b';
SET @tears06_trg_body := CONCAT(
    'BEGIN',
    'DECLAREtears06_owner_markerVARCHAR(64)DEFAULT''tears06-owner:request-invoice-link:7c1e9a4b'';',
    'IFBINARYNEW.invoice_type=''PURCHASE''THEN',
    'IFNEW.purchase_task_idISNULLORNEW.repair_cycle_idISNOTNULLTHEN',
    'SIGNALSQLSTATE''45000''',
    'SETMESSAGE_TEXT=''[tears-06]PURCHASEinvoicerequirespurchase_task_idandnorepair_cycle_id'';',
    'ENDIF;',
    'ELSEIFBINARYNEW.invoice_type=''REPAIR''THEN',
    'IFNEW.repair_cycle_idISNULLORNEW.purchase_task_idISNOTNULLTHEN',
    'SIGNALSQLSTATE''45000''',
    'SETMESSAGE_TEXT=''[tears-06]REPAIRinvoicerequiresrepair_cycle_idandnopurchase_task_id'';',
    'ENDIF;',
    'ELSE',
    'SIGNALSQLSTATE''45000''',
    'SETMESSAGE_TEXT=''[tears-06]unsupportedinvoice_type(allowed:PURCHASE,REPAIR)'';',
    'ENDIF;',
    'END');
SET @tears06_bi_state := (
    SELECT CASE
        WHEN COUNT(*) = 0 THEN 'ABSENT'
        WHEN MAX(event_object_table) = 'request_invoice' AND MAX(action_timing) = 'BEFORE'
         AND MAX(event_manipulation) = 'INSERT'
         AND MAX(action_statement) LIKE CONCAT('%', @tears06_owner_marker, '%') THEN
             IF(BINARY REPLACE(REPLACE(REPLACE(REPLACE(MAX(action_statement), ' ', ''), CHAR(9), ''), CHAR(10), ''), CHAR(13), '')
                = BINARY @tears06_trg_body, 'CURRENT', 'OWNED_OUTDATED')
        ELSE 'FOREIGN' END
    FROM information_schema.triggers
    WHERE trigger_schema = DATABASE() AND trigger_name = 'trg_request_invoice_link_bi');
SET @tears06_bu_state := (
    SELECT CASE
        WHEN COUNT(*) = 0 THEN 'ABSENT'
        WHEN MAX(event_object_table) = 'request_invoice' AND MAX(action_timing) = 'BEFORE'
         AND MAX(event_manipulation) = 'UPDATE'
         AND MAX(action_statement) LIKE CONCAT('%', @tears06_owner_marker, '%') THEN
             IF(BINARY REPLACE(REPLACE(REPLACE(REPLACE(MAX(action_statement), ' ', ''), CHAR(9), ''), CHAR(10), ''), CHAR(13), '')
                = BINARY @tears06_trg_body, 'CURRENT', 'OWNED_OUTDATED')
        ELSE 'FOREIGN' END
    FROM information_schema.triggers
    WHERE trigger_schema = DATABASE() AND trigger_name = 'trg_request_invoice_link_bu');
-- the owner marker must not appear in any other trigger of this schema, otherwise it proves nothing
SET @tears06_marker_elsewhere := (
    SELECT GROUP_CONCAT(trigger_name ORDER BY trigger_name)
    FROM information_schema.triggers
    WHERE trigger_schema = DATABASE()
      AND trigger_name NOT IN ('trg_request_invoice_link_bi', 'trg_request_invoice_link_bu')
      AND action_statement LIKE CONCAT('%', @tears06_owner_marker, '%'));
SELECT @tears06_bi_state AS bi_state, @tears06_bu_state AS bu_state,
       IFNULL(@tears06_marker_elsewhere, '-') AS owner_marker_also_in;

-- ---------- D1) gate before trg_request_invoice_link_bi ----------
--   owner marker found in another trigger      -> STOPPED, nothing touched (ownership is ambiguous)
--   a trigger under these names not recognized -> STOPPED, nothing touched
--   bi and bu both current                     -> DONE (success), nothing touched
--   bi current, bu missing / outdated          -> STOPPED: manual step for bu (see A5 and MANUAL block)
--   bi missing or recognized-and-outdated      -> CONTINUE: (re)create bi
SELECT CASE
    WHEN @tears06_marker_elsewhere IS NOT NULL
        THEN CONCAT('STOPPED (conflict): the 06 owner marker is also used in ', @tears06_marker_elsewhere,
                    '. Nothing changed. Resolve manually, then re-run.')
    WHEN @tears06_bi_state = 'FOREIGN' OR @tears06_bu_state = 'FOREIGN'
        THEN 'STOPPED (conflict): a trigger under a 06 name is not recognized as 06''s. Nothing changed. Check it, remove or rename it manually, then re-run.'
    WHEN @tears06_bi_state = 'CURRENT' AND @tears06_bu_state = 'CURRENT'
        THEN 'DONE (success): both triggers are already current. Nothing changed. The ERROR 1146 on tears06_DONE_* that follows is the intended end.'
    WHEN @tears06_bi_state = 'CURRENT'
        THEN 'STOPPED (manual step needed): bi is current, bu is missing or outdated. Nothing changed. Run the MANUAL block for bu at the end of this file, then re-run.'
    WHEN @tears06_bi_state IN ('ABSENT', 'OWNED_OUTDATED')
        THEN 'CONTINUE: trg_request_invoice_link_bi will be (re)created now.'
    ELSE 'STOPPED (unexpected): unknown trigger state. Nothing changed. Check the pre-check report.' END AS d1_decision;
SET @sql := CASE
    WHEN @tears06_marker_elsewhere IS NOT NULL
        THEN 'SELECT 1 FROM tears06_STOPPED_owner_marker_used_elsewhere'
    WHEN @tears06_bi_state = 'FOREIGN' OR @tears06_bu_state = 'FOREIGN'
        THEN 'SELECT 1 FROM tears06_STOPPED_trigger_not_recognized_as_06'
    WHEN @tears06_bi_state = 'CURRENT' AND @tears06_bu_state = 'CURRENT'
        THEN 'SELECT 1 FROM tears06_DONE_triggers_up_to_date_nothing_changed'
    WHEN @tears06_bi_state = 'CURRENT'
        THEN 'SELECT 1 FROM tears06_STOPPED_manual_step_needed_for_bu'
    WHEN @tears06_bi_state IN ('ABSENT', 'OWNED_OUTDATED') THEN 'DO 0'
    ELSE 'SELECT 1 FROM tears06_STOPPED_unknown_trigger_state' END;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Reached only after CONTINUE in D1: bi is absent, or recognized as 06's with an older body.
-- The DROP removes only that version (D1 stops for every other state, so the drop condition is not widened).
DROP TRIGGER IF EXISTS trg_request_invoice_link_bi;

DELIMITER $$

CREATE TRIGGER trg_request_invoice_link_bi
BEFORE INSERT ON request_invoice
FOR EACH ROW
BEGIN
    DECLARE tears06_owner_marker VARCHAR(64) DEFAULT 'tears06-owner:request-invoice-link:7c1e9a4b';
    IF BINARY NEW.invoice_type = 'PURCHASE' THEN
        IF NEW.purchase_task_id IS NULL OR NEW.repair_cycle_id IS NOT NULL THEN
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = '[tears-06] PURCHASE invoice requires purchase_task_id and no repair_cycle_id';
        END IF;
    ELSEIF BINARY NEW.invoice_type = 'REPAIR' THEN
        IF NEW.repair_cycle_id IS NULL OR NEW.purchase_task_id IS NOT NULL THEN
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = '[tears-06] REPAIR invoice requires repair_cycle_id and no purchase_task_id';
        END IF;
    ELSE
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = '[tears-06] unsupported invoice_type (allowed: PURCHASE, REPAIR)';
    END IF;
END$$

DELIMITER ;

-- ---------- D2) gate before trg_request_invoice_link_bu (state read again) ----------
-- uses @tears06_owner_marker and @tears06_trg_body set in D0
--   not recognized as 06's               -> STOPPED, bu untouched (bi was already (re)created above)
--   current                              -> DONE (success), bu left unchanged
--   missing / recognized-and-outdated    -> CONTINUE: (re)create bu
SET @tears06_bu_state := (
    SELECT CASE
        WHEN COUNT(*) = 0 THEN 'ABSENT'
        WHEN MAX(event_object_table) = 'request_invoice' AND MAX(action_timing) = 'BEFORE'
         AND MAX(event_manipulation) = 'UPDATE'
         AND MAX(action_statement) LIKE CONCAT('%', @tears06_owner_marker, '%') THEN
             IF(BINARY REPLACE(REPLACE(REPLACE(REPLACE(MAX(action_statement), ' ', ''), CHAR(9), ''), CHAR(10), ''), CHAR(13), '')
                = BINARY @tears06_trg_body, 'CURRENT', 'OWNED_OUTDATED')
        ELSE 'FOREIGN' END
    FROM information_schema.triggers
    WHERE trigger_schema = DATABASE() AND trigger_name = 'trg_request_invoice_link_bu');
SELECT CASE
    WHEN @tears06_bu_state = 'FOREIGN'
        THEN 'STOPPED (conflict): trg_request_invoice_link_bu is not recognized as 06''s; it was not touched. bi is already current. Check bu, remove or rename it manually, then re-run.'
    WHEN @tears06_bu_state = 'CURRENT'
        THEN 'DONE (success): bi was (re)created and bu is already current. The ERROR 1146 on tears06_DONE_* that follows is the intended end.'
    WHEN @tears06_bu_state IN ('ABSENT', 'OWNED_OUTDATED')
        THEN 'CONTINUE: trg_request_invoice_link_bu will be (re)created now.'
    ELSE 'STOPPED (unexpected): unknown trigger state for bu; it was not touched. Check it, then re-run.' END AS d2_decision;
SET @sql := CASE
    WHEN @tears06_bu_state = 'FOREIGN'
        THEN 'SELECT 1 FROM tears06_STOPPED_bu_not_recognized_as_06'
    WHEN @tears06_bu_state = 'CURRENT'
        THEN 'SELECT 1 FROM tears06_DONE_bi_replaced_bu_already_current'
    WHEN @tears06_bu_state IN ('ABSENT', 'OWNED_OUTDATED') THEN 'DO 0'
    ELSE 'SELECT 1 FROM tears06_STOPPED_unknown_trigger_state' END;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Reached only after CONTINUE in D2: bu is absent, or recognized as 06's with an older body.
DROP TRIGGER IF EXISTS trg_request_invoice_link_bu;

DELIMITER $$

CREATE TRIGGER trg_request_invoice_link_bu
BEFORE UPDATE ON request_invoice
FOR EACH ROW
BEGIN
    DECLARE tears06_owner_marker VARCHAR(64) DEFAULT 'tears06-owner:request-invoice-link:7c1e9a4b';
    IF BINARY NEW.invoice_type = 'PURCHASE' THEN
        IF NEW.purchase_task_id IS NULL OR NEW.repair_cycle_id IS NOT NULL THEN
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = '[tears-06] PURCHASE invoice requires purchase_task_id and no repair_cycle_id';
        END IF;
    ELSEIF BINARY NEW.invoice_type = 'REPAIR' THEN
        IF NEW.repair_cycle_id IS NULL OR NEW.purchase_task_id IS NOT NULL THEN
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = '[tears-06] REPAIR invoice requires repair_cycle_id and no purchase_task_id';
        END IF;
    ELSE
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = '[tears-06] unsupported invoice_type (allowed: PURCHASE, REPAIR)';
    END IF;
END$$

DELIMITER ;

-- ---------- D3) verify triggers (read-only) ----------
-- Reaching D3 means both triggers were just (re)created and the script ran to its last statement with
-- no ERROR 1146. (A run that ended at a tears06_DONE_* gate never gets here; that is also success.)
SET @tears06_owner_marker := 'tears06-owner:request-invoice-link:7c1e9a4b';
SET @tears06_trg_body := CONCAT(
    'BEGIN',
    'DECLAREtears06_owner_markerVARCHAR(64)DEFAULT''tears06-owner:request-invoice-link:7c1e9a4b'';',
    'IFBINARYNEW.invoice_type=''PURCHASE''THEN',
    'IFNEW.purchase_task_idISNULLORNEW.repair_cycle_idISNOTNULLTHEN',
    'SIGNALSQLSTATE''45000''',
    'SETMESSAGE_TEXT=''[tears-06]PURCHASEinvoicerequirespurchase_task_idandnorepair_cycle_id'';',
    'ENDIF;',
    'ELSEIFBINARYNEW.invoice_type=''REPAIR''THEN',
    'IFNEW.repair_cycle_idISNULLORNEW.purchase_task_idISNOTNULLTHEN',
    'SIGNALSQLSTATE''45000''',
    'SETMESSAGE_TEXT=''[tears-06]REPAIRinvoicerequiresrepair_cycle_idandnopurchase_task_id'';',
    'ENDIF;',
    'ELSE',
    'SIGNALSQLSTATE''45000''',
    'SETMESSAGE_TEXT=''[tears-06]unsupportedinvoice_type(allowed:PURCHASE,REPAIR)'';',
    'ENDIF;',
    'END');
SET @tears06_bi_state := (
    SELECT CASE
        WHEN COUNT(*) = 0 THEN 'ABSENT'
        WHEN MAX(event_object_table) = 'request_invoice' AND MAX(action_timing) = 'BEFORE'
         AND MAX(event_manipulation) = 'INSERT'
         AND MAX(action_statement) LIKE CONCAT('%', @tears06_owner_marker, '%') THEN
             IF(BINARY REPLACE(REPLACE(REPLACE(REPLACE(MAX(action_statement), ' ', ''), CHAR(9), ''), CHAR(10), ''), CHAR(13), '')
                = BINARY @tears06_trg_body, 'CURRENT', 'OWNED_OUTDATED')
        ELSE 'FOREIGN' END
    FROM information_schema.triggers
    WHERE trigger_schema = DATABASE() AND trigger_name = 'trg_request_invoice_link_bi');
SET @tears06_bu_state := (
    SELECT CASE
        WHEN COUNT(*) = 0 THEN 'ABSENT'
        WHEN MAX(event_object_table) = 'request_invoice' AND MAX(action_timing) = 'BEFORE'
         AND MAX(event_manipulation) = 'UPDATE'
         AND MAX(action_statement) LIKE CONCAT('%', @tears06_owner_marker, '%') THEN
             IF(BINARY REPLACE(REPLACE(REPLACE(REPLACE(MAX(action_statement), ' ', ''), CHAR(9), ''), CHAR(10), ''), CHAR(13), '')
                = BINARY @tears06_trg_body, 'CURRENT', 'OWNED_OUTDATED')
        ELSE 'FOREIGN' END
    FROM information_schema.triggers
    WHERE trigger_schema = DATABASE() AND trigger_name = 'trg_request_invoice_link_bu');
-- the owner marker must not appear in any other trigger of this schema, otherwise it proves nothing
SET @tears06_marker_elsewhere := (
    SELECT GROUP_CONCAT(trigger_name ORDER BY trigger_name)
    FROM information_schema.triggers
    WHERE trigger_schema = DATABASE()
      AND trigger_name NOT IN ('trg_request_invoice_link_bi', 'trg_request_invoice_link_bu')
      AND action_statement LIKE CONCAT('%', @tears06_owner_marker, '%'));
-- expected: bi_state = CURRENT, bu_state = CURRENT, owner_marker_also_in = '-'
SELECT @tears06_bi_state AS bi_state, @tears06_bu_state AS bu_state,
       IFNULL(@tears06_marker_elsewhere, '-') AS owner_marker_also_in,
       IF(@tears06_bi_state = 'CURRENT' AND @tears06_bu_state = 'CURRENT' AND @tears06_marker_elsewhere IS NULL,
          'OK: both triggers current', 'CHECK: not as expected - compare with the pre-check report') AS d3_result;

-- expect 2 rows, BEFORE INSERT and BEFORE UPDATE on request_invoice
SELECT trigger_name, action_timing, event_manipulation, event_object_table, definer, created
FROM information_schema.triggers
WHERE trigger_schema = DATABASE()
  AND trigger_name IN ('trg_request_invoice_link_bi', 'trg_request_invoice_link_bu')
ORDER BY trigger_name;

-- =====================================================================
-- MANUAL block for trg_request_invoice_link_bu – NOT part of the normal run (kept as comments).
-- Use it ONLY when BOTH hold:
--   * the pre-check row "trigger pair: work order bi -> bu" is CONFLICT (MANUAL STEP NEEDED), and
--   * the run ended in D1 with ERROR 1146 on tears06_STOPPED_manual_step_needed_for_bu.
-- That 1146 is a stop that asks for this block, not a failure of the database; nothing was changed by it.
-- Do NOT use this block for any other tears06_STOPPED_* name (those are conflicts to resolve by hand).
-- Steps:
--   1) DROP line: only if the pre-check row for trg_request_invoice_link_bu says WILL_REPLACE
--      (recognized as 06's by the owner marker, older body). Skip it if that row says WILL_CREATE.
--      Never run it when that row says CONFLICT: that trigger is not recognized as 06's.
--   2) Uncomment and run the DELIMITER / CREATE TRIGGER / DELIMITER lines as one script.
--   3) Run this script again: the pre-check reports both triggers UP_TO_DATE and the run ends with
--      ERROR 1146 on tears06_DONE_triggers_up_to_date_nothing_changed, which means success.
-- =====================================================================
-- DROP TRIGGER IF EXISTS trg_request_invoice_link_bu;
--
-- DELIMITER $$
-- CREATE TRIGGER trg_request_invoice_link_bu
-- BEFORE UPDATE ON request_invoice
-- FOR EACH ROW
-- BEGIN
--     DECLARE tears06_owner_marker VARCHAR(64) DEFAULT 'tears06-owner:request-invoice-link:7c1e9a4b';
--     IF BINARY NEW.invoice_type = 'PURCHASE' THEN
--         IF NEW.purchase_task_id IS NULL OR NEW.repair_cycle_id IS NOT NULL THEN
--             SIGNAL SQLSTATE '45000'
--                 SET MESSAGE_TEXT = '[tears-06] PURCHASE invoice requires purchase_task_id and no repair_cycle_id';
--         END IF;
--     ELSEIF BINARY NEW.invoice_type = 'REPAIR' THEN
--         IF NEW.repair_cycle_id IS NULL OR NEW.purchase_task_id IS NOT NULL THEN
--             SIGNAL SQLSTATE '45000'
--                 SET MESSAGE_TEXT = '[tears-06] REPAIR invoice requires repair_cycle_id and no purchase_task_id';
--         END IF;
--     ELSE
--         SIGNAL SQLSTATE '45000'
--             SET MESSAGE_TEXT = '[tears-06] unsupported invoice_type (allowed: PURCHASE, REPAIR)';
--     END IF;
-- END$$
-- DELIMITER ;
