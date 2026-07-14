BEGIN;

ALTER TABLE ai_model
    ADD COLUMN "order" integer,
    ADD COLUMN is_default boolean NOT NULL DEFAULT false,
    ADD COLUMN labels text,
    ADD COLUMN connection text,
    ADD COLUMN execution text,
    ADD COLUMN pricing text;

UPDATE ai_model
SET
    "order" = CASE tier
        WHEN 'FREE' THEN 0
        WHEN 'STANDARD' THEN 1
        WHEN 'PRO' THEN 2
        ELSE 3
    END,
    labels = jsonb_build_object(
        'zh-Hans',
        CASE tier
            WHEN 'FREE' THEN '免费'
            WHEN 'STANDARD' THEN '标准'
            WHEN 'PRO' THEN '专业'
            ELSE display_name
        END,
        'en', display_name
    )::text,
    connection = jsonb_build_object(
        'provider', provider,
        'baseUrl', base_url,
        'apiKey', api_key,
        'modelName', model_name
    )::text,
    execution = jsonb_build_object(
        'contextWindow', context_window
    )::text,
    pricing = jsonb_build_object(
        'inputCreditCostPer1k', CASE tier
            WHEN 'STANDARD' THEN 1
            WHEN 'PRO' THEN 3
            ELSE 0
        END,
        'outputCreditCostPer1k', CASE tier
            WHEN 'STANDARD' THEN 2
            WHEN 'PRO' THEN 6
            ELSE 0
        END
    )::text;

UPDATE ai_model
SET enabled = true
WHERE id = (
    SELECT id
    FROM ai_model
    WHERE enabled = false
    ORDER BY "order"
    LIMIT 1
)
AND NOT EXISTS (
    SELECT 1
    FROM ai_model
    WHERE enabled = true
);

UPDATE ai_model
SET is_default = id = (
    SELECT id
    FROM ai_model
    WHERE enabled = true
    ORDER BY "order"
    LIMIT 1
);

UPDATE chat_message AS message
SET metadata = jsonb_set(
    message.metadata::jsonb - 'model',
    '{modelResourceId}',
    to_jsonb(model.resource_id),
    true
)::text
FROM ai_model AS model
WHERE message.metadata IS NOT NULL
  AND message.metadata::jsonb ->> 'model' = model.tier;

UPDATE scheduled_agent_task AS task
SET action = jsonb_set(
    task.action::jsonb - 'tier',
    '{modelResourceId}',
    to_jsonb(model.resource_id),
    true
)::text
FROM ai_model AS model
WHERE task.action::jsonb ->> 'type' = 'AGENT_RUN'
  AND task.action::jsonb ->> 'tier' = model.tier;

ALTER TABLE ai_model
    ALTER COLUMN "order" SET NOT NULL,
    ALTER COLUMN labels SET NOT NULL,
    ALTER COLUMN connection SET NOT NULL,
    ALTER COLUMN execution SET NOT NULL,
    ALTER COLUMN pricing SET NOT NULL;

ALTER TABLE ai_model DROP CONSTRAINT IF EXISTS uk_ai_model_tier;
DROP INDEX IF EXISTS idx_ai_model_enabled;
ALTER TABLE ai_model ADD CONSTRAINT uk_ai_model_order UNIQUE ("order");

ALTER TABLE ai_model
    DROP COLUMN slug,
    DROP COLUMN display_name,
    DROP COLUMN provider,
    DROP COLUMN base_url,
    DROP COLUMN api_key,
    DROP COLUMN model_name,
    DROP COLUMN tier,
    DROP COLUMN context_window;

UPDATE candle
SET adjustment_basis = 'UNIT_NAV'
WHERE adjustment_basis = 'FORWARD_ADJUSTED'
  AND code LIKE 'FUND.%';

COMMIT;
