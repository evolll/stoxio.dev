-- Align an existing PostgreSQL database with the current baseline string and numeric semantics.
-- This file is intentionally not included by Liquibase. Run it manually after reviewing data impact.

CREATE COLLATION IF NOT EXISTS case_insensitive (
    provider = icu,
    locale = 'und-u-ks-level2',
    deterministic = false
    );

DO
$$
BEGIN
  IF
EXISTS (SELECT 1 FROM register_verification_token WHERE token IS NULL) THEN
    RAISE EXCEPTION 'register_verification_token.token contains NULL values; clean them before applying NOT NULL';
END IF;
END $$;

DO
$$
DECLARE
spec record;
BEGIN
FOR spec IN
SELECT *
FROM (VALUES ('user', 'username', 120),
             ('user', 'role', 20),
             ('user', 'email', 255),
             ('user', 'status', 20),
             ('system_config', 'key', 256),
             ('user_preference', 'pref_key', 64),
             ('instrument', 'code', 64),
             ('instrument', 'instrument_type', 16),
             ('instrument', 'region', 8),
             ('quote', 'code', 64),
             ('quote', 'currency', 8),
             ('candle', 'code', 64),
             ('candle', 'currency', 8),
             ('market_news', 'resource_id', 64),
             ('market_news', 'category', 32),
             ('market_news', 'source', 64),
             ('market_news_symbol', 'news_resource_id', 64),
             ('market_news_symbol', 'symbol', 32),
             ('macro_data', 'indicator', 32),
             ('macro_data', 'region', 8),
             ('holding', 'id', 64),
             ('holding', 'instrument_id', 32),
             ('holding', 'currency', 8),
             ('transaction_record', 'id', 64),
             ('transaction_record', 'instrument_id', 32),
             ('transaction_record', 'tx_type', 32),
             ('transaction_record', 'currency', 8),
             ('portfolio_daily_pnl', 'instrument_id', 64),
             ('portfolio_daily_pnl', 'currency', 8),
             ('watchlist_item', 'id', 64),
             ('watchlist_item', 'instrument_id', 32),
             ('conversation', 'id', 64),
             ('conversation', 'active_root_message_id', 64),
             ('chat_message', 'id', 64),
             ('chat_message', 'conversation_id', 64),
             ('chat_message', 'role', 32),
             ('chat_message', 'parent_id', 64),
             ('chat_message', 'active_child_id', 64),
             ('chat_message', 'status', 16),
             ('conversation_summary', 'id', 64),
             ('conversation_summary', 'conversation_id', 64),
             ('conversation_summary', 'anchor_message_id', 64),
             ('conversation_summary', 'covered_path_hash', 64),
             ('conversation_summary', 'status', 16),
             ('user_memory', 'id', 64),
             ('user_memory', 'name', 64),
             ('user_memory', 'type', 20),
             ('scheduled_agent_task', 'id', 64),
             ('scheduled_agent_task', 'trigger_type', 16),
             ('scheduled_agent_task', 'event_key', 128),
             ('scheduled_agent_task', 'conversation_id', 64),
             ('scheduled_agent_task', 'status', 16),
             ('announcement', 'resource_id', 64),
             ('announcement', 'type', 20),
             ('announcement', 'visibility', 20),
             ('user_notification', 'resource_id', 64),
             ('user_notification', 'type', 20),
             ('user_notification', 'conversation_id', 64),
             ('ai_model', 'resource_id', 64),
             ('ai_model', 'slug', 64),
             ('ai_model', 'provider', 32),
             ('ai_model', 'tier', 16),
             ('board', 'id', 64),
             ('board', 'type', 16),
             ('board_membership', 'board_id', 64),
             ('board_membership', 'instrument_id', 64),
             ('board_daily', 'board_id', 64),
             ('board_daily', 'currency', 8),
             ('fund_holding', 'fund_instrument_id', 64),
             ('fund_holding', 'disclosure_level', 32),
             ('fund_holding', 'stock_instrument_id', 64),
             ('invitation_code', 'code', 64),
             ('invitation_code_usage', 'code', 64)) AS
values (table_name, column_name, length)
    LOOP
    EXECUTE format(
    'ALTER TABLE %I ALTER COLUMN %I TYPE varchar(%s) COLLATE case_insensitive', spec.table_name, spec.column_name, spec.length
    );
END LOOP;
END $$;

ALTER TABLE market_news
    ADD COLUMN IF NOT EXISTS url_hash varchar (64) COLLATE "C";
UPDATE market_news
SET url_hash = encode(sha256(convert_to(url, 'UTF8')), 'hex')
WHERE url_hash IS NULL
   OR url_hash = '';
ALTER TABLE market_news
    ALTER COLUMN url_hash SET NOT NULL;
ALTER TABLE market_news DROP CONSTRAINT IF EXISTS uk_market_news_url;

DO
$$
BEGIN
  IF
NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'uk_market_news_url_hash'
  ) THEN
ALTER TABLE market_news
    ADD CONSTRAINT uk_market_news_url_hash UNIQUE (url_hash);
END IF;
END $$;

DO
$$
DECLARE
spec record;
BEGIN
FOR spec IN
SELECT *
FROM (VALUES ('user', 'password', 120),
             ('user', 'phone', 255),
             ('register_verification_token', 'token', 256),
             ('user_preference', 'pref_value', 512),
             ('market_news', 'url', 1024),
             ('market_news', 'url_hash', 64),
             ('macro_data', 'period', 64),
             ('macro_data', 'unit', 32),
             ('conversation_summary', 'model', 64),
             ('user_notification', 'link', 128),
             ('ai_model', 'base_url', 512),
             ('ai_model', 'api_key', 512),
             ('ai_model', 'model_name', 128)) AS
values (table_name, column_name, length)
    LOOP
    EXECUTE format(
    'ALTER TABLE %I ALTER COLUMN %I TYPE varchar(%s) COLLATE "C"', spec.table_name, spec.column_name, spec.length
    );
END LOOP;
END $$;

ALTER TABLE register_verification_token
    ALTER COLUMN token SET NOT NULL;

ALTER TABLE quote ALTER COLUMN change_percent TYPE numeric(12,6) USING round(change_percent::numeric, 6);
ALTER TABLE board_daily ALTER COLUMN change_percent TYPE numeric(12,6) USING round(change_percent::numeric, 6);
ALTER TABLE fund_holding ALTER COLUMN weight_percent TYPE numeric(12,6) USING round(weight_percent::numeric, 6);

DO
$$
DECLARE
spec record;
BEGIN
FOR spec IN
SELECT *
FROM (VALUES ('user', 'registered_at'),
             ('user', 'updated_at'),
             ('system_config', 'created_at'),
             ('system_config', 'updated_at'),
             ('register_verification_token', 'expires_at'),
             ('user_preference', 'created_at'),
             ('user_preference', 'updated_at'),
             ('instrument', 'created_at'),
             ('instrument', 'updated_at'),
             ('quote', 'ts'),
             ('quote', 'created_at'),
             ('quote', 'updated_at'),
             ('candle', 'created_at'),
             ('candle', 'updated_at'),
             ('market_news', 'published_at'),
             ('market_news', 'created_at'),
             ('market_news', 'updated_at'),
             ('market_news_symbol', 'created_at'),
             ('market_news_symbol', 'updated_at'),
             ('macro_data', 'created_at'),
             ('macro_data', 'updated_at'),
             ('holding', 'created_at'),
             ('holding', 'updated_at'),
             ('transaction_record', 'created_at'),
             ('portfolio_daily_pnl', 'created_at'),
             ('portfolio_daily_pnl', 'updated_at'),
             ('watchlist_item', 'added_at'),
             ('watchlist_item', 'created_at'),
             ('watchlist_item', 'updated_at'),
             ('conversation', 'created_at'),
             ('conversation', 'updated_at'),
             ('chat_message', 'created_at'),
             ('conversation_summary', 'created_at'),
             ('conversation_summary', 'updated_at'),
             ('user_memory', 'created_at'),
             ('user_memory', 'updated_at'),
             ('scheduled_agent_task', 'next_fire_at'),
             ('scheduled_agent_task', 'last_fired_at'),
             ('scheduled_agent_task', 'expires_at'),
             ('scheduled_agent_task', 'created_at'),
             ('scheduled_agent_task', 'updated_at'),
             ('announcement', 'published_at'),
             ('announcement', 'expires_at'),
             ('announcement', 'created_at'),
             ('announcement', 'updated_at'),
             ('announcement_read', 'read_until'),
             ('announcement_read', 'created_at'),
             ('announcement_read', 'updated_at'),
             ('user_notification', 'read_at'),
             ('user_notification', 'created_at'),
             ('ai_model', 'created_at'),
             ('ai_model', 'updated_at'),
             ('board', 'created_at'),
             ('board', 'updated_at'),
             ('board_membership', 'created_at'),
             ('board_membership', 'updated_at'),
             ('board_daily', 'created_at'),
             ('board_daily', 'updated_at'),
             ('fund_holding', 'created_at'),
             ('fund_holding', 'updated_at'),
             ('invitation_code', 'expires_at'),
             ('invitation_code', 'created_at'),
             ('invitation_code', 'updated_at'),
             ('invitation_code_usage', 'created_at')) AS
values (table_name, column_name)
    LOOP
    EXECUTE format(
    'ALTER TABLE %I ALTER COLUMN %I TYPE timestamp(6)', spec.table_name, spec.column_name
    );
END LOOP;
END $$;
