docker exec -i trading_postgres psql -U trading_user -d trading_db << 'SQL'

DO $$
DECLARE
  r1 UUID := 'bbbbbbbb-0000-0000-0000-000000000001';
  r2 UUID := 'bbbbbbbb-0000-0000-0000-000000000002';
  r3 UUID := 'bbbbbbbb-0000-0000-0000-000000000003';
BEGIN

INSERT INTO audit_event (id, run_id, event_type, severity, message, event_data, source, occurred_at) VALUES

-- ── System startup events (no run) ────────────────────────────────────────
(gen_random_uuid(), NULL, 'APP_STARTED',            'INFO',
 'TradingPlatformApplication started successfully',
 '{"version":"0.0.1-SNAPSHOT","javaVersion":"21.0.11","profiles":"default"}',
 'TradingPlatformApplication', NOW() - INTERVAL '3 hours 5 minutes'),

(gen_random_uuid(), NULL, 'WEBSOCKET_CONNECTED',     'INFO',
 'Kite WebSocket connected successfully',
 '{"endpoint":"wss://ws.kite.trade","subscriptions":0}',
 'KiteWebSocketAdapter', NOW() - INTERVAL '3 hours 4 minutes'),

(gen_random_uuid(), NULL, 'STARTUP_RECOVERY',        'INFO',
 'Startup recovery: loaded 0 live run(s) from database',
 '{"liveRuns":0}',
 'RunOrchestrator', NOW() - INTERVAL '3 hours 4 minutes'),

(gen_random_uuid(), NULL, 'BROKER_SESSION_CREATED',  'INFO',
 'Broker session established for ZERODHA user ZZ1234',
 '{"brokerName":"ZERODHA","userId":"ZZ1234","expiresAt":"2026-06-08T23:59:59Z"}',
 'BrokerLoginUseCase', NOW() - INTERVAL '3 hours 2 minutes'),

-- ── Run 3 lifecycle (BANKNIFTY, COMPLETED) ────────────────────────────────
(gen_random_uuid(), r3, 'RUN_CREATED',              'INFO',
 'Run created: ShortStraddle on BANKNIFTY, expiry 2026-06-19',
 '{"strategyName":"ShortStraddle","instrument":"BANKNIFTY","expiry":"2026-06-19","lotSize":1,"maxLoss":3000}',
 'CreateRunUseCase', NOW() - INTERVAL '3 hours 1 minute'),

(gen_random_uuid(), r3, 'STRATEGY_EVALUATED',       'DEBUG',
 'Strategy evaluated: market not yet open, waiting for entry signal',
 '{"action":"HoldAction","spotPrice":null,"reason":"Pre-market"}',
 'ShortStraddleStrategy', NOW() - INTERVAL '3 hours'),

(gen_random_uuid(), r3, 'STRATEGY_EVALUATED',       'INFO',
 'Entry conditions met: BANKNIFTY spot 52400 — placing straddle orders',
 '{"action":"EnterSpreadAction","spotPrice":52400,"atmStrike":52400}',
 'ShortStraddleStrategy', NOW() - INTERVAL '3 hours'),

(gen_random_uuid(), r3, 'ORDER_PLACED',             'INFO',
 'Entry order placed: NIFTYBANK19JUN52400CE SELL 15 @ MARKET',
 '{"brokerOrderId":"240608090001001","symbol":"NIFTYBANK19JUN52400CE","side":"SELL","qty":15,"type":"MARKET"}',
 'RunOrchestrator', NOW() - INTERVAL '2 hours 59 minutes'),

(gen_random_uuid(), r3, 'ORDER_PLACED',             'INFO',
 'Entry order placed: NIFTYBANK19JUN52400PE SELL 15 @ MARKET',
 '{"brokerOrderId":"240608090001002","symbol":"NIFTYBANK19JUN52400PE","side":"SELL","qty":15,"type":"MARKET"}',
 'RunOrchestrator', NOW() - INTERVAL '2 hours 59 minutes'),

(gen_random_uuid(), r3, 'ORDER_FILLED',             'INFO',
 'Entry orders filled — run transitioned to ACTIVE. CE avg 420.00, PE avg 395.00',
 '{"ceAvgPrice":420.00,"peAvgPrice":395.00,"totalPremium":12225.00}',
 'RunOrchestrator', NOW() - INTERVAL '2 hours 58 minutes'),

(gen_random_uuid(), r3, 'RECONCILIATION_TRIGGERED', 'DEBUG',
 'Periodic reconciliation: all positions match broker state',
 '{"checkedLegs":2,"discrepancies":0}',
 'ReconciliationJob', NOW() - INTERVAL '2 hours 30 minutes'),

(gen_random_uuid(), r3, 'STRATEGY_EVALUATED',       'INFO',
 'Profit target reached: unrealised P&L 4875 > 40% of max premium',
 '{"action":"SquareOffAction","unrealisedPnl":4875,"threshold":4890,"reason":"Profit target"}',
 'ShortStraddleStrategy', NOW() - INTERVAL '1 hour 5 minutes'),

(gen_random_uuid(), r3, 'ORDER_PLACED',             'INFO',
 'Exit order placed: NIFTYBANK19JUN52400CE BUY 15 @ MARKET',
 '{"brokerOrderId":"240608110001003","symbol":"NIFTYBANK19JUN52400CE","side":"BUY","qty":15,"type":"MARKET"}',
 'RunOrchestrator', NOW() - INTERVAL '1 hour 1 minute'),

(gen_random_uuid(), r3, 'ORDER_PLACED',             'INFO',
 'Exit order placed: NIFTYBANK19JUN52400PE BUY 15 @ MARKET',
 '{"brokerOrderId":"240608110001004","symbol":"NIFTYBANK19JUN52400PE","side":"BUY","qty":15,"type":"MARKET"}',
 'RunOrchestrator', NOW() - INTERVAL '1 hour 1 minute'),

(gen_random_uuid(), r3, 'ORDER_FILLED',             'INFO',
 'Exit orders filled — CE avg 258.00, PE avg 220.00',
 '{"ceAvgPrice":258.00,"peAvgPrice":220.00}',
 'RunOrchestrator', NOW() - INTERVAL '1 hour'),

(gen_random_uuid(), r3, 'RUN_COMPLETED',            'INFO',
 'Run completed. Realised P&L: +₹4875.00 | Net (after charges ₹42): +₹4833.00',
 '{"realisedPnl":4875.00,"totalCharges":42.00,"netPnl":4833.00,"durationMinutes":120}',
 'RunOrchestrator', NOW() - INTERVAL '1 hour'),

-- ── Run 2 lifecycle (NIFTY, ACTIVE) ─────────────────────────────────────
(gen_random_uuid(), r2, 'RUN_CREATED',              'INFO',
 'Run created: ShortStraddle on NIFTY, expiry 2026-06-26',
 '{"strategyName":"ShortStraddle","instrument":"NIFTY","expiry":"2026-06-26","lotSize":1,"maxLoss":5000}',
 'CreateRunUseCase', NOW() - INTERVAL '95 minutes'),

(gen_random_uuid(), r2, 'STRATEGY_EVALUATED',       'INFO',
 'Entry conditions met: NIFTY spot 24150 — placing straddle orders',
 '{"action":"EnterSpreadAction","spotPrice":24150,"atmStrike":24150}',
 'ShortStraddleStrategy', NOW() - INTERVAL '91 minutes'),

(gen_random_uuid(), r2, 'ORDER_PLACED',             'INFO',
 'Entry order placed: NIFTY26JUN24150CE SELL 50 @ MARKET',
 '{"brokerOrderId":"240608100003401","symbol":"NIFTY26JUN24150CE","side":"SELL","qty":50,"type":"MARKET"}',
 'RunOrchestrator', NOW() - INTERVAL '90 minutes'),

(gen_random_uuid(), r2, 'ORDER_PLACED',             'INFO',
 'Entry order placed: NIFTY26JUN24150PE SELL 50 @ MARKET',
 '{"brokerOrderId":"240608100003402","symbol":"NIFTY26JUN24150PE","side":"SELL","qty":50,"type":"MARKET"}',
 'RunOrchestrator', NOW() - INTERVAL '90 minutes'),

(gen_random_uuid(), r2, 'ORDER_FILLED',             'INFO',
 'Entry orders filled — run transitioned to ACTIVE. CE avg 185.50, PE avg 172.25',
 '{"ceAvgPrice":185.50,"peAvgPrice":172.25,"totalPremium":17887.50}',
 'RunOrchestrator', NOW() - INTERVAL '89 minutes'),

(gen_random_uuid(), r2, 'RECONCILIATION_TRIGGERED', 'DEBUG',
 'Periodic reconciliation: all positions match broker state',
 '{"checkedLegs":2,"discrepancies":0}',
 'ReconciliationJob', NOW() - INTERVAL '60 minutes'),

(gen_random_uuid(), r2, 'STRATEGY_EVALUATED',       'DEBUG',
 'Strategy holding: unrealised P&L 880.00, no exit signal yet',
 '{"action":"HoldAction","unrealisedPnl":880.00,"maxLoss":-5000}',
 'ShortStraddleStrategy', NOW() - INTERVAL '45 minutes'),

(gen_random_uuid(), r2, 'RECONCILIATION_TRIGGERED', 'DEBUG',
 'Periodic reconciliation: all positions match broker state',
 '{"checkedLegs":2,"discrepancies":0}',
 'ReconciliationJob', NOW() - INTERVAL '30 minutes'),

(gen_random_uuid(), r2, 'STRATEGY_EVALUATED',       'DEBUG',
 'Strategy holding: unrealised P&L 1250.00, no exit signal yet',
 '{"action":"HoldAction","unrealisedPnl":1250.00,"maxLoss":-5000}',
 'ShortStraddleStrategy', NOW() - INTERVAL '5 minutes'),

-- ── Run 1 lifecycle (AWAITING_ENTRY) ──────────────────────────────────────
(gen_random_uuid(), r1, 'RUN_CREATED',              'INFO',
 'Run created: ShortStraddle on NIFTY, expiry 2026-06-26',
 '{"strategyName":"ShortStraddle","instrument":"NIFTY","expiry":"2026-06-26","lotSize":1,"maxLoss":5000}',
 'CreateRunUseCase', NOW() - INTERVAL '10 minutes'),

(gen_random_uuid(), r1, 'STRATEGY_EVALUATED',       'DEBUG',
 'Awaiting entry: no active market data — Zerodha WebSocket not yet connected',
 '{"action":"HoldAction","reason":"No tick data received"}',
 'ShortStraddleStrategy', NOW() - INTERVAL '9 minutes'),

(gen_random_uuid(), r1, 'STRATEGY_EVALUATED',       'DEBUG',
 'Awaiting entry: entry signal not met, holding',
 '{"action":"HoldAction","spotPrice":null}',
 'ShortStraddleStrategy', NOW() - INTERVAL '2 minutes'),

-- ── System-level WARN / ERROR samples ────────────────────────────────────
(gen_random_uuid(), NULL, 'WEBSOCKET_DISCONNECTED',  'WARN',
 'Kite WebSocket disconnected unexpectedly — will reconnect in 5 s',
 '{"reason":"ConnectionReset","reconnectIn":5000}',
 'KiteWebSocketAdapter', NOW() - INTERVAL '50 minutes'),

(gen_random_uuid(), NULL, 'WEBSOCKET_CONNECTED',     'INFO',
 'Kite WebSocket reconnected successfully',
 '{"reconnectAttempt":1,"subscriptions":3}',
 'KiteWebSocketAdapter', NOW() - INTERVAL '49 minutes 55 seconds'),

(gen_random_uuid(), r2,   'ORDER_REJECTION',         'ERROR',
 'Order rejected by broker: insufficient margin (simulation)',
 '{"brokerOrderId":null,"symbol":"NIFTY26JUN24150CE","reason":"Insufficient margin","code":"OMS_7001"}',
 'RunOrchestrator', NOW() - INTERVAL '88 minutes'),

(gen_random_uuid(), r2,   'ORDER_PLACED',            'INFO',
 'Retry: entry order re-placed after margin top-up',
 '{"brokerOrderId":"240608100003401","symbol":"NIFTY26JUN24150CE","attempt":2}',
 'RunOrchestrator', NOW() - INTERVAL '88 minutes'),

(gen_random_uuid(), NULL, 'MAX_LOSS_MONITOR',        'WARN',
 'Max-loss monitor: run r2 approaching limit — current loss -3200 vs limit -5000',
 '{"runId":"bbbbbbbb-0000-0000-0000-000000000002","currentPnl":-3200,"limit":-5000,"pct":64}',
 'MaxLossMonitor', NOW() - INTERVAL '70 minutes'),

(gen_random_uuid(), NULL, 'RECONCILIATION_TRIGGERED','INFO',
 'Global reconciliation complete: 3 runs checked, 0 discrepancies',
 '{"runsChecked":3,"discrepancies":0,"durationMs":42}',
 'ReconciliationJob', NOW() - INTERVAL '15 minutes');

END $$;

SELECT 'audit_events: ' || COUNT(*) FROM audit_event;
SQL
