DO $$
BEGIN
    IF to_regclass('public.holding') IS NOT NULL THEN
        INSERT INTO holding_lot (
            user_id,
            instrument_id,
            acquired_date,
            quantity,
            cost_price,
            currency,
            created_at,
            updated_at
        )
        SELECT
            h.user_id,
            h.instrument_id,
            COALESCE(
                (
                    SELECT MIN(CAST(t.traded_at AS date))
                    FROM trade t
                    WHERE t.user_id = h.user_id
                      AND t.instrument_id = h.instrument_id
                      AND t.direction = 'BUY'
                      AND t.status = 'SETTLED'
                ),
                CAST(h.created_at AS date),
                CURRENT_DATE
            ),
            h.quantity,
            h.cost_price,
            h.currency,
            h.created_at,
            h.updated_at
        FROM holding h
        WHERE h.quantity > 0
          AND NOT EXISTS (
              SELECT 1
              FROM holding_lot lot
              WHERE lot.user_id = h.user_id
                AND lot.instrument_id = h.instrument_id
          );

        DROP TABLE holding;
    END IF;
END $$;

COMMIT;
