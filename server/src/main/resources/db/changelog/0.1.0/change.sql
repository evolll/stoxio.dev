BEGIN;

SET search_path = public;

DO $$
BEGIN
  IF to_regclass('public.transaction_record') IS NULL THEN
    RETURN;
  END IF;

  IF to_regclass('public.trade') IS NULL THEN
    RAISE EXCEPTION 'Table trade must exist before migrating transaction_record';
  END IF;

  INSERT INTO trade (
    resource_id,
    user_id,
    instrument_id,
    direction,
    status,
    amount,
    input_currency,
    quantity,
    price,
    price_currency,
    price_source,
    fx_rate,
    fee_detail,
    traded_at,
    created_at,
    updated_at
  )
  SELECT
    source.id,
    source.user_id,
    source.instrument_id,
    source.tx_type,
    'SETTLED',
    abs(source.quantity * source.price),
    source.currency,
    abs(source.quantity),
    source.price,
    source.currency,
    'MANUAL',
    source.fx_rate,
    NULL,
    source.tx_date::timestamp,
    source.created_at,
    source.created_at
  FROM transaction_record source
  WHERE source.tx_type IN ('BUY', 'SELL')
    AND NOT EXISTS (
      SELECT 1
      FROM trade existing
      WHERE existing.resource_id = source.id
    );

  DROP TABLE transaction_record;
END;
$$;

CREATE OR REPLACE FUNCTION pg_temp.stoxio_table_exists(table_name text)
RETURNS boolean
LANGUAGE plpgsql
AS $$
BEGIN
  RETURN to_regclass(format('public.%I', table_name)) IS NOT NULL;
END;
$$;

CREATE OR REPLACE FUNCTION pg_temp.stoxio_column_exists(table_name text, column_name text)
RETURNS boolean
LANGUAGE plpgsql
AS $$
DECLARE
  found_column boolean;
BEGIN
  SELECT EXISTS (
    SELECT 1
    FROM pg_attribute a
    JOIN pg_class t ON t.oid = a.attrelid
    JOIN pg_namespace n ON n.oid = t.relnamespace
    WHERE n.nspname = 'public'
      AND t.relname = table_name
      AND a.attname = column_name
      AND a.attnum > 0
      AND NOT a.attisdropped
  )
  INTO found_column;

  RETURN found_column;
END;
$$;

CREATE OR REPLACE FUNCTION pg_temp.stoxio_column_is_bigint(table_name text, column_name text)
RETURNS boolean
LANGUAGE plpgsql
AS $$
DECLARE
  bigint_column boolean;
BEGIN
  SELECT EXISTS (
    SELECT 1
    FROM pg_attribute a
    JOIN pg_class t ON t.oid = a.attrelid
    JOIN pg_namespace n ON n.oid = t.relnamespace
    WHERE n.nspname = 'public'
      AND t.relname = table_name
      AND a.attname = column_name
      AND a.atttypid = 'pg_catalog.int8'::regtype
      AND a.attnum > 0
      AND NOT a.attisdropped
  )
  INTO bigint_column;

  RETURN bigint_column;
END;
$$;

CREATE OR REPLACE FUNCTION pg_temp.stoxio_column_is_identity(table_name text, column_name text)
RETURNS boolean
LANGUAGE plpgsql
AS $$
DECLARE
  identity_column boolean;
BEGIN
  SELECT EXISTS (
    SELECT 1
    FROM pg_attribute a
    JOIN pg_class t ON t.oid = a.attrelid
    JOIN pg_namespace n ON n.oid = t.relnamespace
    WHERE n.nspname = 'public'
      AND t.relname = table_name
      AND a.attname = column_name
      AND a.attidentity <> ''
      AND a.attnum > 0
      AND NOT a.attisdropped
  )
  INTO identity_column;

  RETURN identity_column;
END;
$$;

CREATE OR REPLACE FUNCTION pg_temp.stoxio_primary_key_name(table_name text)
RETURNS text
LANGUAGE plpgsql
AS $$
DECLARE
  primary_key_name text;
BEGIN
  SELECT c.conname
  INTO primary_key_name
  FROM pg_constraint c
  JOIN pg_class t ON t.oid = c.conrelid
  JOIN pg_namespace n ON n.oid = t.relnamespace
  WHERE n.nspname = 'public'
    AND t.relname = table_name
    AND c.contype = 'p'
  LIMIT 1;

  RETURN primary_key_name;
END;
$$;

CREATE OR REPLACE FUNCTION pg_temp.stoxio_primary_key_is_single_column(table_name text, column_name text)
RETURNS boolean
LANGUAGE plpgsql
AS $$
DECLARE
  matched boolean;
BEGIN
  SELECT COUNT(*) = 1 AND MIN(a.attname) = column_name
  INTO matched
  FROM pg_constraint c
  JOIN pg_class t ON t.oid = c.conrelid
  JOIN pg_namespace n ON n.oid = t.relnamespace
  JOIN unnest(c.conkey) AS key(attnum) ON true
  JOIN pg_attribute a ON a.attrelid = t.oid AND a.attnum = key.attnum
  WHERE n.nspname = 'public'
    AND t.relname = table_name
    AND c.contype = 'p'
  GROUP BY c.oid;

  RETURN COALESCE(matched, false);
END;
$$;

CREATE OR REPLACE FUNCTION pg_temp.stoxio_unique_constraint_is_single_column(
  table_name text,
  column_name text
)
RETURNS boolean
LANGUAGE plpgsql
AS $$
DECLARE
  matched boolean;
BEGIN
  SELECT EXISTS (
    SELECT 1
    FROM pg_constraint c
    JOIN pg_class t ON t.oid = c.conrelid
    JOIN pg_namespace n ON n.oid = t.relnamespace
    JOIN unnest(c.conkey) AS key(attnum) ON true
    JOIN pg_attribute a ON a.attrelid = t.oid AND a.attnum = key.attnum
    WHERE n.nspname = 'public'
      AND t.relname = table_name
      AND c.contype = 'u'
    GROUP BY c.oid
    HAVING COUNT(*) = 1 AND bool_and(a.attname = column_name)
  )
  INTO matched;

  RETURN COALESCE(matched, false);
END;
$$;

CREATE OR REPLACE FUNCTION pg_temp.stoxio_drop_primary_key(table_name text)
RETURNS void
LANGUAGE plpgsql
AS $$
DECLARE
  primary_key_name text;
BEGIN
  primary_key_name := pg_temp.stoxio_primary_key_name(table_name);
  IF primary_key_name IS NOT NULL THEN
    EXECUTE format('ALTER TABLE %I DROP CONSTRAINT %I', table_name, primary_key_name);
  END IF;
END;
$$;

CREATE OR REPLACE FUNCTION pg_temp.stoxio_fill_bigint_id(table_name text)
RETURNS void
LANGUAGE plpgsql
AS $$
DECLARE
  sequence_name text;
BEGIN
  IF NOT pg_temp.stoxio_column_exists(table_name, 'id') THEN
    EXECUTE format('ALTER TABLE %I ADD COLUMN id bigint', table_name);
  END IF;

  IF NOT pg_temp.stoxio_column_is_bigint(table_name, 'id') THEN
    RAISE EXCEPTION 'Column %.id is not bigint', table_name;
  END IF;

  IF pg_temp.stoxio_column_is_identity(table_name, 'id') THEN
    RETURN;
  END IF;

  sequence_name := table_name || '_id_seq';

  EXECUTE format('CREATE SEQUENCE IF NOT EXISTS %I', sequence_name);
  EXECUTE format('ALTER SEQUENCE %I OWNED BY %I.id', sequence_name, table_name);
  EXECUTE format(
    'UPDATE %I SET id = nextval(%L::regclass) WHERE id IS NULL',
    table_name,
    sequence_name
  );
  EXECUTE format(
    'SELECT setval(%L::regclass, COALESCE((SELECT MAX(id) FROM %I), 0) + 1, false)',
    sequence_name,
    table_name
  );
  EXECUTE format(
    'ALTER TABLE %I ALTER COLUMN id SET DEFAULT nextval(%L::regclass)',
    table_name,
    sequence_name
  );
  EXECUTE format('ALTER TABLE %I ALTER COLUMN id SET NOT NULL', table_name);
END;
$$;

CREATE OR REPLACE FUNCTION pg_temp.stoxio_add_id_primary_key(table_name text)
RETURNS void
LANGUAGE plpgsql
AS $$
BEGIN
  IF NOT pg_temp.stoxio_primary_key_is_single_column(table_name, 'id') THEN
    PERFORM pg_temp.stoxio_drop_primary_key(table_name);
    EXECUTE format('ALTER TABLE %I ADD CONSTRAINT %I PRIMARY KEY (id)', table_name, table_name || '_pkey');
  END IF;
END;
$$;

CREATE OR REPLACE FUNCTION pg_temp.stoxio_add_resource_id_unique(
  table_name text,
  unique_name text
)
RETURNS void
LANGUAGE plpgsql
AS $$
BEGIN
  EXECUTE format('ALTER TABLE %I ALTER COLUMN resource_id SET NOT NULL', table_name);

  IF NOT pg_temp.stoxio_unique_constraint_is_single_column(table_name, 'resource_id') THEN
    EXECUTE format('ALTER TABLE %I ADD CONSTRAINT %I UNIQUE (resource_id)', table_name, unique_name);
  END IF;
END;
$$;

CREATE OR REPLACE FUNCTION pg_temp.stoxio_migrate_external_entity(
  table_name text,
  unique_name text
)
RETURNS void
LANGUAGE plpgsql
AS $$
BEGIN
  IF NOT pg_temp.stoxio_table_exists(table_name) THEN
    RETURN;
  END IF;

  IF NOT pg_temp.stoxio_column_exists(table_name, 'resource_id') THEN
    IF pg_temp.stoxio_column_exists(table_name, 'id')
        AND NOT pg_temp.stoxio_column_is_bigint(table_name, 'id') THEN
      EXECUTE format('ALTER TABLE %I RENAME COLUMN id TO resource_id', table_name);
    ELSE
      RAISE EXCEPTION 'Cannot derive %.resource_id from the current schema', table_name;
    END IF;
  END IF;

  IF pg_temp.stoxio_column_exists(table_name, 'id')
      AND NOT pg_temp.stoxio_column_is_bigint(table_name, 'id') THEN
    RAISE EXCEPTION 'Column %.id must be bigint after resource id migration', table_name;
  END IF;

  PERFORM pg_temp.stoxio_fill_bigint_id(table_name);
  PERFORM pg_temp.stoxio_add_id_primary_key(table_name);
  PERFORM pg_temp.stoxio_add_resource_id_unique(table_name, unique_name);
END;
$$;

CREATE OR REPLACE FUNCTION pg_temp.stoxio_migrate_internal_entity(table_name text)
RETURNS void
LANGUAGE plpgsql
AS $$
BEGIN
  IF NOT pg_temp.stoxio_table_exists(table_name) THEN
    RETURN;
  END IF;

  IF pg_temp.stoxio_column_exists(table_name, 'id')
      AND NOT pg_temp.stoxio_column_is_bigint(table_name, 'id') THEN
    PERFORM pg_temp.stoxio_drop_primary_key(table_name);
    EXECUTE format('ALTER TABLE %I RENAME COLUMN id TO legacy_id', table_name);
  END IF;

  PERFORM pg_temp.stoxio_fill_bigint_id(table_name);
  PERFORM pg_temp.stoxio_add_id_primary_key(table_name);

  IF pg_temp.stoxio_column_exists(table_name, 'legacy_id') THEN
    EXECUTE format('ALTER TABLE %I DROP COLUMN legacy_id', table_name);
  END IF;
END;
$$;

SELECT pg_temp.stoxio_migrate_external_entity('market_news', 'uk_market_news_resource_id');
SELECT pg_temp.stoxio_migrate_external_entity('conversation', 'uk_conversation_resource_id');
SELECT pg_temp.stoxio_migrate_external_entity('chat_message', 'uk_chat_message_resource_id');
SELECT pg_temp.stoxio_migrate_external_entity('scheduled_agent_task', 'uk_scheduled_agent_task_resource_id');

SELECT pg_temp.stoxio_migrate_internal_entity('holding');
SELECT pg_temp.stoxio_migrate_internal_entity('watchlist_item');
SELECT pg_temp.stoxio_migrate_internal_entity('conversation_summary');
SELECT pg_temp.stoxio_migrate_internal_entity('user_memory');

COMMIT;

BEGIN;

ALTER TABLE IF EXISTS candle
    DROP CONSTRAINT IF EXISTS uk_candle_code_trade_date;

ALTER TABLE IF EXISTS candle
    DROP COLUMN IF EXISTS trade_date;

ALTER TABLE IF EXISTS fund_holding
    DROP CONSTRAINT IF EXISTS uk_fund_holding;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'fund_holding'
          AND column_name = 'stock_instrument_id'
    ) AND NOT EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'fund_holding'
          AND column_name = 'holding_instrument_id'
    ) THEN
        ALTER TABLE fund_holding
            RENAME COLUMN stock_instrument_id TO holding_instrument_id;
    END IF;
END $$;

ALTER TABLE IF EXISTS fund_holding
    DROP COLUMN IF EXISTS stock_name;

ALTER TABLE IF EXISTS fund_holding
    DROP COLUMN IF EXISTS name;

ALTER TABLE IF EXISTS fund_holding
    ADD CONSTRAINT uk_fund_holding UNIQUE (fund_instrument_id, report_date, holding_instrument_id);

COMMIT;
