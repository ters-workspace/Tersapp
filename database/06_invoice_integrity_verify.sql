-- =====================================================================
-- Tears – 06 functional test (MySQL 5.7.24). Run AFTER 06_invoice_integrity.sql.
--
-- Proves that the triggers and the composite FKs reject bad rows, and that valid rows are still accepted.
-- Nothing is kept: every test runs inside one transaction that ends with ROLLBACK.
-- Use a test / staging copy of the database when possible: the test holds row locks until step 7.
--
-- START IN A BRAND-NEW CONNECTION, with no transaction open:
--   START TRANSACTION silently COMMITS any transaction already open in the session, and so does
--   SET autocommit = 1. Never run this test in a session where other statements were run before
--   (for example the session that ran 06_invoice_integrity.sql, or any session with pending work).
--     - MySQL Workbench: open a new connection from the Home screen (a fresh SQL editor), and
--       leave the toolbar "auto-commit" toggle at its default (on) until step 1.
--     - mysql command line: start a new interactive session: mysql -u <user> -p <schema>
--   Step 0 below confirms the session is clean before anything else runs.
--
-- HOW TO RUN (do NOT run this file as a whole script):
--   * Use that ONE new connection for the whole test, and run ONE statement at a time:
--       - MySQL Workbench: put the cursor on a statement and press Ctrl+Enter
--         ("Execute current statement"). Do not use "Execute all" (Ctrl+Shift+Enter).
--       - mysql command line: paste one statement at a time. An error does not end the session
--         or the transaction.
--   * An expected error (1644 or 1452) only cancels that one statement. The transaction
--     stays open, so continue with the next statement.
--   * Never run COMMIT here. Finish with the ROLLBACK in step 7.
--     If the connection is closed or lost before that, MySQL rolls the transaction back itself.
--
-- HOW TO READ THE RESULTS (write the outcome of every test down):
--   A test counts only if its coverage row (step 3 for INSERT tests, step 5 for UPDATE tests) says
--   RUNNABLE. A NOT RUNNABLE test is NOT RUN, whatever the statement prints.
--   negative tests T1-T11 (must be rejected):
--     the expected error (code AND message / constraint name)  -> PASS
--     an error with another code, or 1452 naming another FK     -> INCONCLUSIVE (not a PASS; see the test)
--     "0 row(s) affected"                                       -> NOT RUN: test data missing
--     "1 row(s) affected"                                       -> FAIL: protection not active
--   positive tests P1-P2 (must be accepted):
--     "1 row(s) affected" -> PASS;  any error -> FAIL;  "0 row(s) affected" -> NOT RUN
--   A test that is NOT RUN or INCONCLUSIVE proves nothing: do not count it as PASS.
--
-- Checked against the CREATE TABLE statements of 05 (purchase_task, repair_cycle, request_invoice):
--   request_invoice NOT NULL without default: request_id, invoice_type VARCHAR(16), uploaded_by_employee_id,
--     storage_key VARCHAR(255), content_sha256 VARCHAR(64), uploaded_at DATETIME(6) - all supplied.
--     report_id, original_name, content_type, size_bytes, note are NULL-able and left out.
--   request_invoice UNIQUE (purchase_task_id, content_sha256) and (repair_cycle_id, content_sha256):
--     every row uses its own content_sha256 (SHA2 of a unique text, 64 hex characters).
--   request_invoice single-column FKs (request_id, purchase_task_id, repair_cycle_id,
--     uploaded_by_employee_id) only receive ids read from the database in step 2; report_id stays NULL.
--   repair_cycle NOT NULL without default: request_id, cycle_number; UNIQUE (request_id, cycle_number):
--     T9 uses a cycle_number that is unused for its request and inside the column's range.
--     report_id and technician_id stay NULL; purchase_task_id and request_id are existing ids.
--   invoice_type is VARCHAR(16) (no ENUM), so 'purchase' and 'OTHER' are stored as typed and reach the
--     trigger; step 3 reads the live column types and NOT NULL columns to confirm all of this, in case
--     the live tables differ from 05 (05 uses CREATE TABLE IF NOT EXISTS).
-- Order of checks in MySQL 5.7 for one row: column conversion, BEFORE trigger, NOT NULL, then UNIQUE
-- and FK checks. So T1-T6 and T10-T11 always reach the trigger. T7-T9 pass the trigger, NOT NULL,
-- UNIQUE and every single-column FK from 05, so only the composite FK can reject them.
-- =====================================================================

-- ---------- step 0: confirm a clean session (read-only) ----------
-- expected: autocommit = 1 (a new connection). If it is 0, a previous transaction may be open:
-- STOP, close this connection and open a new one.
SELECT @@SESSION.autocommit AS autocommit, CONNECTION_ID() AS connection_id;

-- optional, needs the PROCESS privilege: expected 0 (no transaction open in this connection)
SELECT COUNT(*) AS open_transactions
FROM information_schema.innodb_trx
WHERE trx_mysql_thread_id = CONNECTION_ID();

-- ---------- step 1: open the transaction (run each line separately) ----------
SET autocommit = 0;
START TRANSACTION;

-- ---------- step 2: test data (read-only lookups) ----------
SET @emp       := (SELECT id FROM employee ORDER BY id LIMIT 1);
SET @req       := (SELECT id FROM car_service_request ORDER BY id LIMIT 1);
SET @task      := (SELECT id FROM purchase_task ORDER BY id LIMIT 1);
SET @task_req  := (SELECT request_id FROM purchase_task WHERE id = @task);
SET @task_other_req  := (SELECT id FROM car_service_request WHERE id <> @task_req ORDER BY id LIMIT 1);
SET @cycle     := (SELECT id FROM repair_cycle ORDER BY id LIMIT 1);
SET @cycle_req := (SELECT request_id FROM repair_cycle WHERE id = @cycle);
SET @cycle_other_req := (SELECT id FROM car_service_request WHERE id <> @cycle_req ORDER BY id LIMIT 1);

-- T9 cycle number: unused for @task_other_req AND inside the range of repair_cycle.cycle_number.
-- 05 defines it as INT (signed: -2147483648 .. 2147483647). Only INT / INT UNSIGNED are handled;
-- any other live type leaves @t9_cycle_number NULL, and T9 is NOT RUN.
SET @t9_cn_type := (SELECT LOWER(column_type) FROM information_schema.columns
                    WHERE table_schema = DATABASE() AND table_name = 'repair_cycle'
                      AND column_name = 'cycle_number');
SET @t9_cn_max := CASE WHEN @t9_cn_type LIKE 'int%unsigned%' THEN 4294967295
                       WHEN @t9_cn_type LIKE 'int%'          THEN 2147483647 END;
SET @t9_cn_min := CASE WHEN @t9_cn_type LIKE 'int%unsigned%' THEN 0
                       WHEN @t9_cn_type LIKE 'int%'          THEN -2147483648 END;
-- MAX + 1 if that stays in range, otherwise MIN - 1 if that stays in range, otherwise NULL (NOT RUN).
-- CASE evaluates only the chosen branch, so no out-of-range arithmetic is attempted.
SET @t9_cycle_number := (
    SELECT CASE WHEN @task_other_req IS NULL OR @t9_cn_max IS NULL THEN NULL
                WHEN COUNT(*) = 0 THEN 1
                WHEN MAX(cycle_number) < @t9_cn_max THEN MAX(cycle_number) + 1
                WHEN MIN(cycle_number) > @t9_cn_min THEN MIN(cycle_number) - 1
                ELSE NULL END
    FROM repair_cycle WHERE request_id = @task_other_req);

SELECT @emp AS emp, @req AS req, @task AS task, @task_req AS task_req, @task_other_req AS task_other_req,
       @cycle AS cycle, @cycle_req AS cycle_req, @cycle_other_req AS cycle_other_req,
       @t9_cn_type AS cycle_number_type, @t9_cycle_number AS t9_cycle_number;

-- ---------- step 3: can the INSERT tests reach their protection? (read-only) ----------
-- 3a) live column types: expected invoice_type = varchar(16), cycle_number = int(11) (or int).
--     If invoice_type is an enum, T5, T6 and T11 are INCONCLUSIVE (an enum changes or rejects the
--     value before the trigger sees it).
SELECT table_name, column_name, column_type, is_nullable, column_default
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND ((table_name = 'request_invoice' AND column_name = 'invoice_type')
    OR (table_name = 'repair_cycle'    AND column_name = 'cycle_number'));

-- 3b) NOT NULL columns without a default that the tests do NOT supply, or that some tests set to NULL:
--     expected NO ROWS.
--     Two separate conditions:
--       (1) any other column that is NOT NULL, has no default, is not AUTO_INCREMENT and is not
--           supplied by the tests (unchanged rule);
--       (2) request_invoice.purchase_task_id and repair_cycle_id: listed whenever they are NOT NULL,
--           whatever their default. They are NULL-able in 05 and several tests send NULL in them
--           explicitly (P1, P2, T7, T8 ...); an explicit NULL into a NOT NULL column fails (1048)
--           even when the column has a default, so the default must not hide them.
--     Any row here means the live table differs from 05 and the INSERT tests on that table would fail
--     on NOT NULL instead of their protection: record them as INCONCLUSIVE.
SELECT table_name, column_name, column_type, column_default
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND is_nullable = 'NO'
  AND (
        -- (1) NOT NULL, no default, not supplied by the tests
        (column_default IS NULL AND extra NOT LIKE '%auto_increment%'
         AND ((table_name = 'request_invoice'
               AND column_name NOT IN ('request_id', 'invoice_type', 'purchase_task_id', 'repair_cycle_id',
                                       'uploaded_by_employee_id', 'storage_key', 'content_sha256', 'uploaded_at'))
           OR (table_name = 'repair_cycle'
               AND column_name NOT IN ('request_id', 'cycle_number', 'purchase_task_id', 'started_at'))))
        -- (2) link columns that the tests set to NULL explicitly: NOT NULL with or without a default
     OR (table_name = 'request_invoice' AND column_name IN ('purchase_task_id', 'repair_cycle_id'))
      );

-- 3c) other triggers on the two tables (not from 06): expected NO ROWS.
--     A row here may reject or change test rows first: record the affected tests as INCONCLUSIVE.
SELECT trigger_name, action_timing, event_manipulation, event_object_table
FROM information_schema.triggers
WHERE trigger_schema = DATABASE()
  AND event_object_table IN ('request_invoice', 'repair_cycle')
  AND trigger_name NOT IN ('trg_request_invoice_link_bi', 'trg_request_invoice_link_bu');

-- 3d) coverage of the INSERT tests (UPDATE tests are evaluated in step 5, after P1 / P2)
SELECT t.test, IF(t.ok, 'RUNNABLE', CONCAT('NOT RUNNABLE - needs ', t.needs)) AS status
FROM (SELECT 'P1' AS test, @task IS NOT NULL AND @emp IS NOT NULL AS ok,
             'a purchase_task and an employee' AS needs
      UNION ALL SELECT 'P2', @cycle IS NOT NULL AND @emp IS NOT NULL, 'a repair_cycle and an employee'
      UNION ALL SELECT 'T1', @req IS NOT NULL AND @emp IS NOT NULL, 'a request and an employee'
      UNION ALL SELECT 'T2', @task IS NOT NULL AND @cycle IS NOT NULL AND @emp IS NOT NULL,
                       'a purchase_task, a repair_cycle and an employee'
      UNION ALL SELECT 'T3', @req IS NOT NULL AND @emp IS NOT NULL, 'a request and an employee'
      UNION ALL SELECT 'T4', @task IS NOT NULL AND @cycle IS NOT NULL AND @emp IS NOT NULL,
                       'a purchase_task, a repair_cycle and an employee'
      UNION ALL SELECT 'T5', @req IS NOT NULL AND @emp IS NOT NULL, 'a request and an employee'
      UNION ALL SELECT 'T6', @task IS NOT NULL AND @emp IS NOT NULL, 'a purchase_task and an employee'
      UNION ALL SELECT 'T7', @task IS NOT NULL AND @task_other_req IS NOT NULL AND @emp IS NOT NULL,
                       'a purchase_task, a second request and an employee'
      UNION ALL SELECT 'T8', @cycle IS NOT NULL AND @cycle_other_req IS NOT NULL AND @emp IS NOT NULL,
                       'a repair_cycle, a second request and an employee'
      UNION ALL SELECT 'T9', @task IS NOT NULL AND @task_other_req IS NOT NULL AND @t9_cycle_number IS NOT NULL,
                       'a purchase_task, a second request, and a free in-range cycle_number (INT column)') t;

-- ---------- step 4: INSERT tests (run each statement separately, in this order) ----------

-- P1 positive: a valid PURCHASE invoice is accepted (the triggers and FKs must not block real uploads)
--    passes: trigger (PURCHASE + task, no cycle), NOT NULL (all supplied), UNIQUE (own hash),
--    single FKs (request = the task's request, task, employee exist), composite FK (same request)
--    expected: 1 row(s) affected
INSERT INTO request_invoice (request_id, invoice_type, purchase_task_id, repair_cycle_id,
                             uploaded_by_employee_id, storage_key, content_sha256, uploaded_at)
SELECT @task_req, 'PURCHASE', @task, NULL,
       @emp, 'tears06-verify-P1', SHA2('tears06-verify-P1', 256), NOW(6)
FROM DUAL WHERE @task IS NOT NULL AND @emp IS NOT NULL;

-- P2 positive: a valid REPAIR invoice is accepted
--    passes: trigger (REPAIR + cycle, no task), NOT NULL, UNIQUE (own hash), single FKs (request = the
--    cycle's request, cycle, employee exist), composite FK (same request)
--    expected: 1 row(s) affected
INSERT INTO request_invoice (request_id, invoice_type, purchase_task_id, repair_cycle_id,
                             uploaded_by_employee_id, storage_key, content_sha256, uploaded_at)
SELECT @cycle_req, 'REPAIR', NULL, @cycle,
       @emp, 'tears06-verify-P2', SHA2('tears06-verify-P2', 256), NOW(6)
FROM DUAL WHERE @cycle IS NOT NULL AND @emp IS NOT NULL;

-- T1 trigger, INSERT: PURCHASE without purchase_task_id
--    (all values valid for column types; the BEFORE trigger runs before NOT NULL / UNIQUE / FK checks)
--    expected: ERROR 1644 (45000): [tears-06] PURCHASE invoice requires purchase_task_id and no repair_cycle_id
INSERT INTO request_invoice (request_id, invoice_type, purchase_task_id, repair_cycle_id,
                             uploaded_by_employee_id, storage_key, content_sha256, uploaded_at)
SELECT @req, 'PURCHASE', NULL, NULL,
       @emp, 'tears06-verify-T1', SHA2('tears06-verify-T1', 256), NOW(6)
FROM DUAL WHERE @req IS NOT NULL AND @emp IS NOT NULL;

-- T2 trigger, INSERT: PURCHASE that also carries repair_cycle_id
--    expected: ERROR 1644 (45000): [tears-06] PURCHASE invoice requires purchase_task_id and no repair_cycle_id
INSERT INTO request_invoice (request_id, invoice_type, purchase_task_id, repair_cycle_id,
                             uploaded_by_employee_id, storage_key, content_sha256, uploaded_at)
SELECT @task_req, 'PURCHASE', @task, @cycle,
       @emp, 'tears06-verify-T2', SHA2('tears06-verify-T2', 256), NOW(6)
FROM DUAL WHERE @task IS NOT NULL AND @cycle IS NOT NULL AND @emp IS NOT NULL;

-- T3 trigger, INSERT: REPAIR without repair_cycle_id
--    expected: ERROR 1644 (45000): [tears-06] REPAIR invoice requires repair_cycle_id and no purchase_task_id
INSERT INTO request_invoice (request_id, invoice_type, purchase_task_id, repair_cycle_id,
                             uploaded_by_employee_id, storage_key, content_sha256, uploaded_at)
SELECT @req, 'REPAIR', NULL, NULL,
       @emp, 'tears06-verify-T3', SHA2('tears06-verify-T3', 256), NOW(6)
FROM DUAL WHERE @req IS NOT NULL AND @emp IS NOT NULL;

-- T4 trigger, INSERT: REPAIR that also carries purchase_task_id
--    expected: ERROR 1644 (45000): [tears-06] REPAIR invoice requires repair_cycle_id and no purchase_task_id
INSERT INTO request_invoice (request_id, invoice_type, purchase_task_id, repair_cycle_id,
                             uploaded_by_employee_id, storage_key, content_sha256, uploaded_at)
SELECT @cycle_req, 'REPAIR', @task, @cycle,
       @emp, 'tears06-verify-T4', SHA2('tears06-verify-T4', 256), NOW(6)
FROM DUAL WHERE @task IS NOT NULL AND @cycle IS NOT NULL AND @emp IS NOT NULL;

-- T5 trigger, INSERT: unsupported invoice_type ('OTHER' fits VARCHAR(16))
--    expected: ERROR 1644 (45000): [tears-06] unsupported invoice_type (allowed: PURCHASE, REPAIR)
--    (ERROR 1265 instead means invoice_type is an ENUM: INCONCLUSIVE)
INSERT INTO request_invoice (request_id, invoice_type, purchase_task_id, repair_cycle_id,
                             uploaded_by_employee_id, storage_key, content_sha256, uploaded_at)
SELECT @req, 'OTHER', NULL, NULL,
       @emp, 'tears06-verify-T5', SHA2('tears06-verify-T5', 256), NOW(6)
FROM DUAL WHERE @req IS NOT NULL AND @emp IS NOT NULL;

-- T6 trigger, INSERT: wrong letter case with an otherwise valid PURCHASE link.
--    'purchase' fits VARCHAR(16) and is stored exactly as typed (no ENUM, no conversion), so the trigger
--    receives 'purchase'; BINARY makes the comparison case-sensitive, so it is not treated as PURCHASE.
--    Without the trigger this row would be accepted (same values as P1 apart from the hash and the
--    letter case), so a PASS can only come from the trigger.
--    expected: ERROR 1644 (45000): [tears-06] unsupported invoice_type (allowed: PURCHASE, REPAIR)
INSERT INTO request_invoice (request_id, invoice_type, purchase_task_id, repair_cycle_id,
                             uploaded_by_employee_id, storage_key, content_sha256, uploaded_at)
SELECT @task_req, 'purchase', @task, NULL,
       @emp, 'tears06-verify-T6', SHA2('tears06-verify-T6', 256), NOW(6)
FROM DUAL WHERE @task IS NOT NULL AND @emp IS NOT NULL;

-- T7 composite FK: PURCHASE invoice whose purchase task belongs to another request
--    passes: trigger (valid PURCHASE link), NOT NULL, UNIQUE (own hash), fk_invoice_request
--    (@task_other_req exists), fk_invoice_purchase_task (@task exists), fk_invoice_uploaded_by;
--    only the composite FK can reject it.
--    expected: ERROR 1452 (23000): ... CONSTRAINT `fk_invoice_purchase_task_same_request` ...
--              (or the identical FK the 06 pre-check reported as EXISTS_EQUIVALENT)
--    1452 naming any other constraint -> INCONCLUSIVE
INSERT INTO request_invoice (request_id, invoice_type, purchase_task_id, repair_cycle_id,
                             uploaded_by_employee_id, storage_key, content_sha256, uploaded_at)
SELECT @task_other_req, 'PURCHASE', @task, NULL,
       @emp, 'tears06-verify-T7', SHA2('tears06-verify-T7', 256), NOW(6)
FROM DUAL WHERE @task IS NOT NULL AND @task_other_req IS NOT NULL AND @emp IS NOT NULL;

-- T8 composite FK: REPAIR invoice whose repair cycle belongs to another request
--    passes: trigger (valid REPAIR link), NOT NULL, UNIQUE (own hash), fk_invoice_request,
--    fk_invoice_repair_cycle (@cycle exists), fk_invoice_uploaded_by; only the composite FK can reject it.
--    expected: ERROR 1452 (23000): ... CONSTRAINT `fk_invoice_repair_cycle_same_request` ...
--              (or the identical FK the 06 pre-check reported as EXISTS_EQUIVALENT)
--    1452 naming any other constraint -> INCONCLUSIVE
INSERT INTO request_invoice (request_id, invoice_type, purchase_task_id, repair_cycle_id,
                             uploaded_by_employee_id, storage_key, content_sha256, uploaded_at)
SELECT @cycle_other_req, 'REPAIR', NULL, @cycle,
       @emp, 'tears06-verify-T8', SHA2('tears06-verify-T8', 256), NOW(6)
FROM DUAL WHERE @cycle IS NOT NULL AND @cycle_other_req IS NOT NULL AND @emp IS NOT NULL;

-- T9 composite FK: repair cycle whose purchase task belongs to another request
--    passes: NOT NULL (request_id, cycle_number supplied), column range (@t9_cycle_number is inside the
--    INT range), UNIQUE (request_id, cycle_number) (number unused for this request),
--    fk_repair_cycle_request (@task_other_req exists), fk_repair_cycle_purchase_task (@task exists);
--    report_id and technician_id stay NULL. Only the composite FK can reject it.
--    expected: ERROR 1452 (23000): ... CONSTRAINT `fk_repair_cycle_purchase_task_same_request` ...
--              (or the identical FK the 06 pre-check reported as EXISTS_EQUIVALENT)
--    "0 row(s) affected" -> NOT RUN (no data, or no free in-range cycle_number)
--    ERROR 1062 (another session took the same number meanwhile) -> INCONCLUSIVE, repeat step 2 and T9
INSERT INTO repair_cycle (request_id, cycle_number, purchase_task_id, started_at)
SELECT @task_other_req, @t9_cycle_number, @task, NOW(6)
FROM DUAL WHERE @task IS NOT NULL AND @task_other_req IS NOT NULL AND @t9_cycle_number IS NOT NULL;

-- ---------- step 5: UPDATE targets and their coverage (read-only) ----------
-- Target = the row P1 / P2 really inserted in this transaction. If P1 / P2 did not insert a row
-- (NOT RUN or FAIL), an existing invoice of the same type that is valid before the test is used
-- instead; any change to it is undone by the ROLLBACK. Rows inserted by this test file
-- (tears06-verify-*) other than P1 / P2 are never used, so a negative test that FAILED cannot
-- become a target. Without a real row the target stays NULL and the test is NOT RUNNABLE.
SET @inv_purchase := (SELECT id FROM request_invoice
                      WHERE storage_key = 'tears06-verify-P1'
                        AND BINARY invoice_type = 'PURCHASE'
                        AND purchase_task_id IS NOT NULL AND repair_cycle_id IS NULL
                      ORDER BY id LIMIT 1);
SET @inv_purchase_source := IF(@inv_purchase IS NULL, NULL, 'P1');
SET @inv_purchase := IFNULL(@inv_purchase,
                     (SELECT id FROM request_invoice
                      WHERE storage_key NOT LIKE 'tears06-verify-%'
                        AND BINARY invoice_type = 'PURCHASE'
                        AND purchase_task_id IS NOT NULL AND repair_cycle_id IS NULL
                      ORDER BY id LIMIT 1));
SET @inv_purchase_source := IFNULL(@inv_purchase_source, IF(@inv_purchase IS NULL, NULL, 'existing invoice'));

SET @inv_repair := (SELECT id FROM request_invoice
                    WHERE storage_key = 'tears06-verify-P2'
                      AND BINARY invoice_type = 'REPAIR'
                      AND repair_cycle_id IS NOT NULL AND purchase_task_id IS NULL
                    ORDER BY id LIMIT 1);
SET @inv_repair_source := IF(@inv_repair IS NULL, NULL, 'P2');
SET @inv_repair := IFNULL(@inv_repair,
                   (SELECT id FROM request_invoice
                    WHERE storage_key NOT LIKE 'tears06-verify-%'
                      AND BINARY invoice_type = 'REPAIR'
                      AND repair_cycle_id IS NOT NULL AND purchase_task_id IS NULL
                    ORDER BY id LIMIT 1));
SET @inv_repair_source := IFNULL(@inv_repair_source, IF(@inv_repair IS NULL, NULL, 'existing invoice'));

SET @inv_any := IFNULL(@inv_repair, @inv_purchase);

SELECT @inv_purchase AS inv_purchase, @inv_purchase_source AS inv_purchase_source,
       @inv_repair AS inv_repair, @inv_repair_source AS inv_repair_source, @inv_any AS inv_any;

-- coverage of the UPDATE tests: based only on the target rows found above
SELECT t.test, IF(t.target IS NOT NULL, CONCAT('RUNNABLE - invoice id ', t.target),
                  CONCAT('NOT RUNNABLE - needs ', t.needs)) AS status
FROM (SELECT 'T10a' AS test, @inv_purchase AS target,
             'a PURCHASE invoice (P1 did not insert one and none exists)' AS needs
      UNION ALL SELECT 'T10b', @inv_repair,
                       'a REPAIR invoice (P2 did not insert one and none exists)'
      UNION ALL SELECT 'T11', @inv_any, 'any valid invoice (none from P1 / P2 and none exists)') t;

-- ---------- step 6: UPDATE tests (run each statement separately) ----------
-- Each UPDATE changes one column of a row that is valid before the test, and expects only its own
-- message, so the order and the outcome of the others do not matter.

-- T10a trigger, UPDATE: a PURCHASE invoice loses its purchase task
--    expected: ERROR 1644 (45000): [tears-06] PURCHASE invoice requires purchase_task_id and no repair_cycle_id
--    "0 row(s) affected" -> NOT RUN (@inv_purchase is NULL)
UPDATE request_invoice SET purchase_task_id = NULL WHERE id = @inv_purchase;

-- T10b trigger, UPDATE: a REPAIR invoice loses its repair cycle
--    expected: ERROR 1644 (45000): [tears-06] REPAIR invoice requires repair_cycle_id and no purchase_task_id
--    "0 row(s) affected" -> NOT RUN (@inv_repair is NULL)
UPDATE request_invoice SET repair_cycle_id = NULL WHERE id = @inv_repair;

-- T11 trigger, UPDATE: the type becomes an unsupported value (checked before any link rule)
--    expected: ERROR 1644 (45000): [tears-06] unsupported invoice_type (allowed: PURCHASE, REPAIR)
--    "0 row(s) affected" -> NOT RUN (@inv_any is NULL)
UPDATE request_invoice SET invoice_type = 'OTHER' WHERE id = @inv_any;

-- ---------- step 7: always finish here ----------
ROLLBACK;
SET autocommit = 1;

-- expected 0 and 0 (nothing from the test remains)
SELECT COUNT(*) AS leftover_invoices FROM request_invoice WHERE storage_key LIKE 'tears06-verify-%';
SELECT COUNT(*) AS leftover_cycles   FROM repair_cycle
WHERE request_id = @task_other_req AND cycle_number = @t9_cycle_number;
