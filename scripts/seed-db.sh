#!/usr/bin/env bash
# =============================================================
# seed-db.sh — Insert dummy data for local development
# =============================================================
# Usage:
#   ./scripts/seed-db.sh           seed (skips existing rows)
#   ./scripts/seed-db.sh --reset   truncate all rows, then seed
#
# Creates:
#   - 1 broker session (active)
#   - 3 runs  (AWAITING_ENTRY / ACTIVE / COMPLETED)
#   - 2 legs  per active run, 2 legs per completed run
#   - 1 entry broker order per leg
#   - run_state rows for each run
#   - audit_event rows
# =============================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

RESET=false
for arg in "$@"; do
  [[ "$arg" == "--reset" ]] && RESET=true
done

echo "==> Checking PostgreSQL is up..."
until docker exec trading_postgres pg_isready -U trading_user -d trading_db &>/dev/null; do
  sleep 1; printf "."
done
echo " ready."

if $RESET; then
  echo "==> Resetting tables..."
  docker exec trading_postgres psql -U trading_user -d trading_db -c \
    "TRUNCATE audit_event, broker_order, run_state, leg, run, broker_session RESTART IDENTITY CASCADE;"
  echo "    Tables cleared."
fi

echo "==> Seeding dummy data..."

docker exec -i trading_postgres psql -U trading_user -d trading_db << 'SQL'

DO $$
DECLARE
  -- broker session
  sid   UUID := 'aaaaaaaa-0000-0000-0000-000000000001';

  -- runs
  r1    UUID := 'bbbbbbbb-0000-0000-0000-000000000001';  -- AWAITING_ENTRY
  r2    UUID := 'bbbbbbbb-0000-0000-0000-000000000002';  -- ACTIVE
  r3    UUID := 'bbbbbbbb-0000-0000-0000-000000000003';  -- COMPLETED

  -- legs for r2 (ACTIVE)
  l2a   UUID := 'cccccccc-0000-0000-0000-000000000001';
  l2b   UUID := 'cccccccc-0000-0000-0000-000000000002';

  -- legs for r3 (COMPLETED)
  l3a   UUID := 'cccccccc-0000-0000-0000-000000000003';
  l3b   UUID := 'cccccccc-0000-0000-0000-000000000004';

  -- broker orders
  o2a   UUID := 'dddddddd-0000-0000-0000-000000000001';
  o2b   UUID := 'dddddddd-0000-0000-0000-000000000002';
  o3a   UUID := 'dddddddd-0000-0000-0000-000000000003';
  o3b   UUID := 'dddddddd-0000-0000-0000-000000000004';
  o3ax  UUID := 'dddddddd-0000-0000-0000-000000000005';  -- exit order l3a
  o3bx  UUID := 'dddddddd-0000-0000-0000-000000000006';  -- exit order l3b

BEGIN

-- ── Broker Session ──────────────────────────────────────────────────────
INSERT INTO broker_session (
  id, broker_name, api_key, access_token, public_token,
  broker_user_id, broker_username,
  is_active, token_expiry,
  created_at, updated_at
) VALUES (
  sid, 'ZERODHA', 'dev_api_key_placeholder', 'dev_access_token', 'dev_public_token',
  'ZE1234', 'Dev Trader',
  true, NOW() + INTERVAL '22 hours',
  NOW() - INTERVAL '2 hours', NOW() - INTERVAL '2 hours'
) ON CONFLICT (id) DO NOTHING;

-- ── Run 1 — AWAITING_ENTRY ──────────────────────────────────────────────
INSERT INTO run (
  id, strategy_name, target_instrument, expiry_date,
  lot_size, quantity_per_lot, max_loss_limit, status,
  realised_pnl, unrealised_pnl, total_charges, recovery_attempts,
  broker_session_id, created_at, updated_at
) VALUES (
  r1, 'ShortStraddle', 'NIFTY', '2026-06-26',
  1, 50, 5000.00, 'AWAITING_ENTRY',
  0.00, 0.00, 0.00, 0,
  NULL, NOW() - INTERVAL '5 minutes', NOW() - INTERVAL '5 minutes'
) ON CONFLICT (id) DO NOTHING;

INSERT INTO run_state (id, run_id, from_status, to_status, triggered_by, reason, transitioned_at)
VALUES (gen_random_uuid(), r1, NULL, 'AWAITING_ENTRY', 'USER', 'Run created via UI', NOW() - INTERVAL '5 minutes')
ON CONFLICT DO NOTHING;

-- ── Run 2 — ACTIVE ─────────────────────────────────────────────────────
INSERT INTO run (
  id, strategy_name, target_instrument, expiry_date,
  lot_size, quantity_per_lot, max_loss_limit, status,
  realised_pnl, unrealised_pnl, total_charges, recovery_attempts,
  broker_session_id, entry_at, entry_spot_price,
  created_at, updated_at
) VALUES (
  r2, 'ShortStraddle', 'NIFTY', '2026-06-26',
  1, 50, 5000.00, 'ACTIVE',
  0.00, 1250.00, 85.00, 0,
  sid, NOW() - INTERVAL '90 minutes', 24150.00,
  NOW() - INTERVAL '95 minutes', NOW() - INTERVAL '1 minute'
) ON CONFLICT (id) DO NOTHING;

INSERT INTO run_state (id, run_id, from_status, to_status, triggered_by, reason, transitioned_at)
VALUES
  (gen_random_uuid(), r2, NULL,             'AWAITING_ENTRY', 'USER',            'Run created via UI',         NOW() - INTERVAL '95 minutes'),
  (gen_random_uuid(), r2, 'AWAITING_ENTRY', 'ACTIVE',         'TICK_EVALUATION', 'EnterSpreadAction received',  NOW() - INTERVAL '90 minutes')
ON CONFLICT DO NOTHING;

-- Legs for r2
INSERT INTO leg (
  id, run_id, leg_number,
  instrument_token, trading_symbol, exchange,
  option_type, strike_price, expiry_date,
  side, quantity, status,
  entry_order_id, entry_price, entry_at,
  created_at, updated_at
) VALUES
  (l2a, r2, 1,
   9001234, 'NIFTY26JUN24150CE', 'NFO',
   'CE', 24150.00, '2026-06-26',
   'SELL', 50, 'ACTIVE',
   o2a, 185.50, NOW() - INTERVAL '89 minutes',
   NOW() - INTERVAL '90 minutes', NOW() - INTERVAL '89 minutes'),
  (l2b, r2, 2,
   9001235, 'NIFTY26JUN24150PE', 'NFO',
   'PE', 24150.00, '2026-06-26',
   'SELL', 50, 'ACTIVE',
   o2b, 172.25, NOW() - INTERVAL '89 minutes',
   NOW() - INTERVAL '90 minutes', NOW() - INTERVAL '89 minutes')
ON CONFLICT (id) DO NOTHING;

-- Broker orders for r2 (entry, COMPLETE)
INSERT INTO broker_order (
  id, run_id, leg_id,
  broker_order_id, trading_symbol, exchange, instrument_token,
  order_type, product_type, transaction_type,
  quantity, filled_quantity, pending_quantity, cancelled_quantity,
  average_price, order_status,
  is_entry_order, is_exit_order,
  placed_at, filled_at, created_at, updated_at
) VALUES
  (o2a, r2, l2a,
   '240608100003401', 'NIFTY26JUN24150CE', 'NFO', 9001234,
   'MARKET', 'MIS', 'SELL',
   50, 50, 0, 0,
   185.50, 'COMPLETE', true, false,
   NOW() - INTERVAL '90 minutes', NOW() - INTERVAL '89 minutes',
   NOW() - INTERVAL '90 minutes', NOW() - INTERVAL '89 minutes'),
  (o2b, r2, l2b,
   '240608100003402', 'NIFTY26JUN24150PE', 'NFO', 9001235,
   'MARKET', 'MIS', 'SELL',
   50, 50, 0, 0,
   172.25, 'COMPLETE', true, false,
   NOW() - INTERVAL '90 minutes', NOW() - INTERVAL '89 minutes',
   NOW() - INTERVAL '90 minutes', NOW() - INTERVAL '89 minutes')
ON CONFLICT (id) DO NOTHING;

-- ── Run 3 — COMPLETED ───────────────────────────────────────────────────
INSERT INTO run (
  id, strategy_name, target_instrument, expiry_date,
  lot_size, quantity_per_lot, max_loss_limit, status,
  realised_pnl, unrealised_pnl, total_charges, recovery_attempts,
  broker_session_id, entry_at, entry_spot_price, exit_at, exit_spot_price,
  created_at, updated_at
) VALUES (
  r3, 'ShortStraddle', 'BANKNIFTY', '2026-06-19',
  1, 15, 3000.00, 'COMPLETED',
  4875.00, 0.00, 42.00, 0,
  sid,
  NOW() - INTERVAL '3 hours',  52400.00,
  NOW() - INTERVAL '1 hour',   52350.00,
  NOW() - INTERVAL '3 hours 5 minutes', NOW() - INTERVAL '1 hour'
) ON CONFLICT (id) DO NOTHING;

INSERT INTO run_state (id, run_id, from_status, to_status, triggered_by, reason, transitioned_at)
VALUES
  (gen_random_uuid(), r3, NULL,            'AWAITING_ENTRY', 'USER',            'Run created via UI',                NOW() - INTERVAL '3 hours 5 minutes'),
  (gen_random_uuid(), r3, 'AWAITING_ENTRY','ACTIVE',         'TICK_EVALUATION', 'EnterSpreadAction received',         NOW() - INTERVAL '3 hours'),
  (gen_random_uuid(), r3, 'ACTIVE',        'SQUARING_OFF',   'TICK_EVALUATION', 'SquareOff: profit target reached',   NOW() - INTERVAL '1 hour 5 minutes'),
  (gen_random_uuid(), r3, 'SQUARING_OFF',  'COMPLETED',      'ALL_LEGS_CLOSED', 'All legs filled and closed',         NOW() - INTERVAL '1 hour')
ON CONFLICT DO NOTHING;

-- Legs for r3 (CLOSED)
INSERT INTO leg (
  id, run_id, leg_number,
  instrument_token, trading_symbol, exchange,
  option_type, strike_price, expiry_date,
  side, quantity, status,
  entry_order_id, exit_order_id,
  entry_price, exit_price, entry_at, exit_at,
  leg_pnl,
  created_at, updated_at
) VALUES
  (l3a, r3, 1,
   9002345, 'NIFTYBANK19JUN52400CE', 'NFO',
   'CE', 52400.00, '2026-06-19',
   'SELL', 15, 'CLOSED',
   o3a, o3ax,
   420.00, 258.00, NOW() - INTERVAL '3 hours', NOW() - INTERVAL '1 hour',
   2430.00,
   NOW() - INTERVAL '3 hours', NOW() - INTERVAL '1 hour'),
  (l3b, r3, 2,
   9002346, 'NIFTYBANK19JUN52400PE', 'NFO',
   'PE', 52400.00, '2026-06-19',
   'SELL', 15, 'CLOSED',
   o3b, o3bx,
   395.00, 220.00, NOW() - INTERVAL '3 hours', NOW() - INTERVAL '1 hour',
   2625.00,
   NOW() - INTERVAL '3 hours', NOW() - INTERVAL '1 hour')
ON CONFLICT (id) DO NOTHING;

-- Broker orders for r3 (entry + exit, all COMPLETE)
INSERT INTO broker_order (
  id, run_id, leg_id,
  broker_order_id, trading_symbol, exchange, instrument_token,
  order_type, product_type, transaction_type,
  quantity, filled_quantity, pending_quantity, cancelled_quantity,
  average_price, order_status,
  is_entry_order, is_exit_order,
  placed_at, filled_at, created_at, updated_at
) VALUES
  -- entry orders
  (o3a,  r3, l3a, '240608090001001', 'NIFTYBANK19JUN52400CE', 'NFO', 9002345,
   'MARKET','MIS','SELL', 15,15,0,0, 420.00,'COMPLETE', true,false,
   NOW()-INTERVAL '3 hours', NOW()-INTERVAL '3 hours', NOW()-INTERVAL '3 hours', NOW()-INTERVAL '3 hours'),
  (o3b,  r3, l3b, '240608090001002', 'NIFTYBANK19JUN52400PE', 'NFO', 9002346,
   'MARKET','MIS','SELL', 15,15,0,0, 395.00,'COMPLETE', true,false,
   NOW()-INTERVAL '3 hours', NOW()-INTERVAL '3 hours', NOW()-INTERVAL '3 hours', NOW()-INTERVAL '3 hours'),
  -- exit orders
  (o3ax, r3, l3a, '240608110001003', 'NIFTYBANK19JUN52400CE', 'NFO', 9002345,
   'MARKET','MIS','BUY', 15,15,0,0, 258.00,'COMPLETE', false,true,
   NOW()-INTERVAL '1 hour 1 minute', NOW()-INTERVAL '1 hour', NOW()-INTERVAL '1 hour 1 minute', NOW()-INTERVAL '1 hour'),
  (o3bx, r3, l3b, '240608110001004', 'NIFTYBANK19JUN52400PE', 'NFO', 9002346,
   'MARKET','MIS','BUY', 15,15,0,0, 220.00,'COMPLETE', false,true,
   NOW()-INTERVAL '1 hour 1 minute', NOW()-INTERVAL '1 hour', NOW()-INTERVAL '1 hour 1 minute', NOW()-INTERVAL '1 hour')
ON CONFLICT (id) DO NOTHING;

-- ── Audit events ─────────────────────────────────────────────────────────
INSERT INTO audit_event (id, run_id, event_type, severity, message, event_data, source, occurred_at)
VALUES
  (gen_random_uuid(), r2, 'ORDER_PLACED', 'INFO',
   'Entry order placed: NIFTY26JUN24150CE SELL 50',
   '{"brokerOrderId":"240608100003401","symbol":"NIFTY26JUN24150CE","side":"SELL","qty":50,"price":185.50}',
   'RunOrchestrator', NOW() - INTERVAL '90 minutes'),
  (gen_random_uuid(), r2, 'ORDER_PLACED', 'INFO',
   'Entry order placed: NIFTY26JUN24150PE SELL 50',
   '{"brokerOrderId":"240608100003402","symbol":"NIFTY26JUN24150PE","side":"SELL","qty":50,"price":172.25}',
   'RunOrchestrator', NOW() - INTERVAL '90 minutes'),
  (gen_random_uuid(), r3, 'ORDER_PLACED', 'INFO',
   'Entry order placed: NIFTYBANK19JUN52400CE SELL 15',
   '{"brokerOrderId":"240608090001001","symbol":"NIFTYBANK19JUN52400CE","side":"SELL","qty":15,"price":420.00}',
   'RunOrchestrator', NOW() - INTERVAL '3 hours'),
  (gen_random_uuid(), r3, 'ORDER_PLACED', 'INFO',
   'Entry order placed: NIFTYBANK19JUN52400PE SELL 15',
   '{"brokerOrderId":"240608090001002","symbol":"NIFTYBANK19JUN52400PE","side":"SELL","qty":15,"price":395.00}',
   'RunOrchestrator', NOW() - INTERVAL '3 hours'),
  (gen_random_uuid(), r3, 'STRATEGY_EVALUATED', 'INFO',
   'Strategy action: SquareOffAction — profit target reached',
   '{"action":"SquareOffAction","reason":"SquareOff: profit target reached"}',
   'RunOrchestrator', NOW() - INTERVAL '1 hour 5 minutes'),
  (gen_random_uuid(), r3, 'ORDER_PLACED', 'INFO',
   'Exit order placed: NIFTYBANK19JUN52400CE BUY 15',
   '{"brokerOrderId":"240608110001003","symbol":"NIFTYBANK19JUN52400CE","side":"BUY","qty":15,"price":258.00}',
   'RunOrchestrator', NOW() - INTERVAL '1 hour 1 minute'),
  (gen_random_uuid(), r3, 'RUN_COMPLETED', 'INFO',
   'Run completed. Realised P&L: 4875.00',
   '{"realisedPnl":"4875.00","totalCharges":"42.00","durationMinutes":120}',
   'RunOrchestrator', NOW() - INTERVAL '1 hour')
ON CONFLICT DO NOTHING;

RAISE NOTICE 'Seed complete!';
RAISE NOTICE '  Run AWAITING_ENTRY: %', r1;
RAISE NOTICE '  Run ACTIVE:         %', r2;
RAISE NOTICE '  Run COMPLETED:      %', r3;

END $$;
SQL

echo ""
echo "✓ Seed complete!"
echo ""
echo "  Run IDs:"
echo "    AWAITING_ENTRY : bbbbbbbb-0000-0000-0000-000000000001"
echo "    ACTIVE         : bbbbbbbb-0000-0000-0000-000000000002  (NIFTY, unrealised +₹1250)"
echo "    COMPLETED      : bbbbbbbb-0000-0000-0000-000000000003  (BANKNIFTY, realised +₹4875)"
echo ""
echo "  Re-seed fresh: ./scripts/seed-db.sh --reset"
