-- Copyright 2004-2024 H2 Group. Multiple-Licensed under the MPL 2.0,
-- and the EPL 1.0 (https://h2database.com/html/license.html).
-- Initial Developer: H2 Group
--

-- Test basic JSONB functionality
SELECT '{"tag1":"simple string"}' FORMAT JSONB;
>> {"tag1":"simple string"}

SELECT CAST('{"tag1":"simple string"}' FORMAT JSONB AS JSONB);
>> {"tag1":"simple string"}

SELECT CAST('text' AS JSONB);
>> "text"

SELECT X'31' FORMAT JSONB;
>> 1

SELECT 0::JSONB;
>> 0

SELECT '0' FORMAT JSONB;
>> 0

SELECT JSONB '1', JSONB X'31', JSONB '1' IS OF (JSONB), JSONB X'31' IS OF (JSONB);
> JSONB '1' JSONB '1' TRUE TRUE
> ---------- ---------- ---- ----
> 1          1          TRUE TRUE
> rows: 1

SELECT JSONB 'tr' 'ue', JSONB X'7472' '7565', JSONB 'tr' 'ue' IS OF (JSONB), JSONB X'7472' '7565' IS OF (JSONB);
> JSONB 'true' JSONB 'true' TRUE TRUE
> ------------ ------------ ---- ----
> true         true         TRUE TRUE
> rows: 1

SELECT 1::JSONB;
>> 1

SELECT 1L::JSONB;
>> 1

SELECT 1000000000000L::JSONB;
>> 1000000000000

SELECT CAST(1e100::FLOAT AS JSONB);
>> 1.0E100

SELECT CAST(1e100::DOUBLE AS JSONB);
>> 1.0E100

SELECT CAST(1e100 AS JSONB);
>> 1E100

SELECT CAST(TRUE AS JSONB);
>> true

SELECT CAST('true' FORMAT JSONB AS JSONB);
>> true

SELECT CAST(FALSE AS JSONB);
>> false

SELECT CAST('false' FORMAT JSONB AS JSONB);
>> false

SELECT CAST('null' FORMAT JSONB AS JSONB);
>> null

SELECT CAST('10' FORMAT JSONB AS VARBINARY);
>> X'3130'

SELECT CAST('10' FORMAT JSONB AS BLOB);
>> X'3130'

-- Test JSONB table creation and data insertion
CREATE TABLE TEST (ID INT, DATA JSONB);
> ok

INSERT INTO TEST VALUES
(1, '{"tag1":"simple string", "tag2": 333, "tag3":[1, 2, 3]}' format jsonb),
(2, '{"tag1":"another string", "tag4":{"lvl1":"lvl2"}}' format jsonb),
(3, '["string", 5555, {"arr":"yes"}]' format jsonb),
(4, '{"1":"val1"}' format jsonb);
> update count: 4

@reconnect

SELECT ID, DATA FROM TEST;
> ID DATA
> -- --------------------------------------------------
> 1  {"tag1":"simple string","tag2":333,"tag3":[1,2,3]}
> 2  {"tag1":"another string","tag4":{"lvl1":"lvl2"}}
> 3  ["string",5555,{"arr":"yes"}]
> 4  {"1":"val1"}
> rows: 4

-- Test JSONB normalization (whitespace removal, key sorting)
INSERT INTO TEST VALUES (5, '{"c":3,"a":1,"b":2}' format jsonb);
> update count: 1

SELECT DATA FROM TEST WHERE ID = 5;
> DATA
> -------------------
> {"a":1,"b":2,"c":3}
> rows: 1

-- Test JSONB with duplicate keys (should remove duplicates)
INSERT INTO TEST VALUES (6, '{"a":1,"a":2,"b":3}' format jsonb);
> update count: 1

SELECT DATA FROM TEST WHERE ID = 6;
> DATA
> -----------
> {"a":2,"b":3}
> rows: 1

-- Test JSONB type checking
CREATE TABLE TEST_TYPES (S VARCHAR, J JSON, JB JSONB);
> ok

INSERT INTO TEST_TYPES VALUES ('text', '{"a":1}', '{"a":1}');
> update count: 1

SELECT S IS JSON, J IS JSON, JB IS JSONB FROM TEST_TYPES;
> S IS JSON J IS JSON JB IS JSONB
> --------- --------- -----------
> FALSE      TRUE      TRUE
> rows: 1

-- Test JSONB conversion from JSON
INSERT INTO TEST_TYPES VALUES ('text', '{"b":2}', CAST('{"b":2}' AS JSONB));
> update count: 1

SELECT J, JB FROM TEST_TYPES WHERE S = 'text';
> J JB
> ----- -----
> {"b":2} {"b":2}
> rows: 1

-- Test JSONB conversion to JSON
SELECT CAST(JB AS JSON) FROM TEST_TYPES WHERE S = 'text';
> CAST(JB AS JSON)
> ----------------
> {"b":2}
> rows: 1

-- Test JSONB length constraints
CREATE TABLE TEST_CONSTRAINTS(J JSONB(10));
> ok

INSERT INTO TEST_CONSTRAINTS VALUES JSONB '[1,2,3]';
> update count: 1

INSERT INTO TEST_CONSTRAINTS VALUES JSONB '[1,2,3,4,5,6,7,8,9,10,11]';
> exception VALUE_TOO_LONG_2

DROP TABLE TEST_CONSTRAINTS;
> ok

-- Test JSONB null handling
SELECT NULL FORMAT JSONB, (NULL FORMAT JSONB) IS NULL;
> NULL TRUE
> ---- ----
> null TRUE
> rows: 1

-- Test JSONB memory table
CREATE MEMORY TABLE TEST_MEMORY(J JSONB) AS VALUES ('["\u00A7''",{}]' FORMAT JSONB);
> ok

SCRIPT NOPASSWORDS NOSETTINGS NOVERSION TABLE TEST_MEMORY;
> SCRIPT
> ----------------------------------------------------------------
> CREATE USER IF NOT EXISTS "SA" PASSWORD '' ADMIN;
> CREATE MEMORY TABLE "PUBLIC"."TEST_MEMORY"( "J" JSONB );
> -- 1 +/- SELECT COUNT(*) FROM PUBLIC.TEST_MEMORY;
> INSERT INTO "PUBLIC"."TEST_MEMORY" VALUES (JSONB '["\u00a7\u0027",{}]');
> rows (ordered): 4

DROP TABLE TEST_MEMORY;
> ok

-- Test JSONB with various data types
SELECT JSONB_OBJECT(
    'CHAR' : CAST('C' AS CHAR),
    'VARCHAR' : 'C',
    'CLOB' : CAST('C' AS CLOB),
    'IGNORECASE' : CAST('C' AS VARCHAR_IGNORECASE));
>> {"CHAR":"C","CLOB":"C","IGNORECASE":"C","VARCHAR":"C"}

SELECT JSONB_OBJECT(
    'BINARY' : CAST(X'7b7d' AS BINARY(2)),
    'VARBINARY' : CAST(X'7b7d' AS VARBINARY),
    'BLOB' : CAST(X'7b7d' AS BLOB));
>> {"BINARY":{},"BLOB":{},"VARBINARY":{}}

SELECT CAST(TRUE AS JSONB);
>> true

SELECT JSONB_OBJECT(
    'TINYINT' : CAST(1 AS TINYINT),
    'SMALLINT' : CAST(2 AS SMALLINT),
    'INTEGER' : 3,
    'BIGINT' : 4L,
    'NUMERIC' : 1.1,
    'REAL' : CAST(1.2 AS REAL),
    'DOUBLE' : CAST(1.3 AS DOUBLE),
    'DECFLOAT' : 1e-1);
>> {"BIGINT":4,"DECFLOAT":0.1,"DOUBLE":1.3,"INTEGER":3,"NUMERIC":1.1,"REAL":1.2,"SMALLINT":2,"TINYINT":1}

SELECT JSONB_OBJECT(
    'DATE' : DATE '2001-01-31',
    'TIME' : TIME '10:00:00.123456789',
    'TIME_TZ' : TIME WITH TIME ZONE '10:00:00.123456789+10:00');
>> {"DATE":"2001-01-31","TIME":"10:00:00.123456789","TIME_TZ":"10:00:00.123456789+10"}

SELECT JSONB_OBJECT(
    'TIMESTAMP' : TIMESTAMP '2001-01-31 10:00:00.123456789',
    'TIMESTAMP_TZ' : TIMESTAMP WITH TIME ZONE '2001-01-31 10:00:00.123456789+10:00');
>> {"TIMESTAMP":"2001-01-31T10:00:00.123456789","TIMESTAMP_TZ":"2001-01-31T10:00:00.123456789+10"}

SELECT JSONB_OBJECT(
    'GEOMETRY' : GEOMETRY 'POINT (1 2)',
    'UUID' : UUID '550e8400-e29b-41d4-a716-446655440000');
>> {"GEOMETRY":"POINT (1 2)","UUID":"550e8400-e29b-41d4-a716-446655440000"}

-- Clean up
DROP TABLE TEST, TEST_TYPES;
> ok
