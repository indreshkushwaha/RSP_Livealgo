-- Normalize legacy UI strategy name to the registered runtime name.
UPDATE run
SET    strategy_name = 'PHASE_SPREAD',
       updated_at    = NOW()
WHERE  strategy_name = 'PhasedSpread';

UPDATE run_config
SET    strategy_name = 'PHASE_SPREAD',
       updated_at    = NOW()
WHERE  strategy_name = 'PhasedSpread';
