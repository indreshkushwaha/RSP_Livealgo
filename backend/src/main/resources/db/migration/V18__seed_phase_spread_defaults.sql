-- Default PHASE_SPREAD platform configuration (version 1).
INSERT INTO strategy_definition (
    strategy_type,
    version,
    config_json,
    created_at,
    updated_at
) VALUES (
    'PHASE_SPREAD',
    1,
    '{
        "targetPremium": 50,
        "premiumTolerance": 15,
        "hedgeDistance": 300,
        "maxAdjustments": 4,
        "stoplossAmount": 10000,
        "entryDay": "MONDAY",
        "entryTime": "15:00",
        "exitDay": "WEDNESDAY",
        "exitTime": "15:15",
        "triggers": [76, 98, 115, 134],
        "finalTrigger": 150
    }'::jsonb,
    NOW(),
    NOW()
);
