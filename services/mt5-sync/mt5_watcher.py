#!/usr/bin/env python3
"""
mt5_watcher.py — демони ихтиёрии синхронизатсияи MetaTrader 5 → Журнал.

Чӣ кор мекунад:
  * савдоҳои басташуда (history deals) ва мавқеъҳои кушодаро аз терминали MT5 мехонад;
  * шамъҳои брокерро (M1…D1) барои рамзҳои савдошуда мегирад;
  * ҳамаро бо POST ба /api/sync/mt5 мефиристад (сарлавҳаи X-Sync-Key).

Танзимот (тағйирёбандаҳои муҳит ё параметрҳои CLI):
  JOURNAL_URL   — масалан https://your-app.vercel.app
  SYNC_KEY      — калид аз «Танзимот → Синхронизатсияи MT5»
  SYNC_SYMBOLS  — рамзҳои иловагӣ барои шамъҳо, бо вергул (ихтиёрӣ)

Истифода:
  python mt5_watcher.py                 # давомдор, ҳар 60 сония
  python mt5_watcher.py --once          # як маротиба
  python mt5_watcher.py --dry-run       # бе MT5 ва бе шабака: санҷиши бастаи намунавӣ
"""
from __future__ import annotations

import argparse
import json
import logging
import os
import sys
import time
from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any

STATE_FILE = Path(__file__).with_name(".state.json")
TIMEFRAMES = ("M15", "H1")
BATCH = 400
log = logging.getLogger("mt5-sync")


@dataclass
class Config:
    url: str
    key: str
    symbols: list[str] = field(default_factory=list)
    interval: int = 60
    lookback_days: int = 30


def load_state() -> dict[str, Any]:
    try:
        return json.loads(STATE_FILE.read_text("utf-8"))
    except (OSError, ValueError):
        return {}


def save_state(state: dict[str, Any]) -> None:
    STATE_FILE.write_text(json.dumps(state), "utf-8")


def iso(ts: float) -> str:
    return datetime.fromtimestamp(ts, tz=timezone.utc).isoformat()


# --------------------------------------------------------------------------- MT5
def mt5_module():
    try:
        import MetaTrader5 as mt5  # type: ignore[import-not-found]
    except ImportError:
        log.error("Бастаи MetaTrader5 нест. Танҳо дар Windows: pip install MetaTrader5")
        sys.exit(2)
    if not mt5.initialize():
        log.error("Пайвастшавӣ ба терминали MT5 иҷро нашуд: %s", mt5.last_error())
        sys.exit(3)
    return mt5


def collect_trades(mt5, since: datetime) -> list[dict[str, Any]]:
    """Ҷамъ кардани савдоҳо аз рӯи position_id (IN + OUT)."""
    deals = mt5.history_deals_get(since, datetime.now(timezone.utc) + timedelta(days=1)) or []
    positions: dict[int, dict[str, Any]] = {}
    for d in deals:
        if d.type not in (mt5.DEAL_TYPE_BUY, mt5.DEAL_TYPE_SELL):
            continue
        p = positions.setdefault(d.position_id, {"in": None, "out": [], "commission": 0.0, "swap": 0.0, "profit": 0.0})
        p["commission"] += abs(d.commission) + abs(getattr(d, "fee", 0.0))
        p["swap"] += d.swap
        p["profit"] += d.profit
        if d.entry == mt5.DEAL_ENTRY_IN:
            p["in"] = d
        elif d.entry in (mt5.DEAL_ENTRY_OUT, mt5.DEAL_ENTRY_OUT_BY, mt5.DEAL_ENTRY_INOUT):
            p["out"].append(d)

    out: list[dict[str, Any]] = []
    for pid, p in positions.items():
        d_in = p["in"]
        if d_in is None or not p["out"]:
            continue
        last = max(p["out"], key=lambda x: x.time)
        info = mt5.symbol_info(d_in.symbol)
        orders = mt5.history_orders_get(position=pid) or []
        sl = next((o.sl for o in orders if o.sl), None)
        tp = next((o.tp for o in orders if o.tp), None)
        out.append({
            "ticket": str(pid), "symbol": d_in.symbol,
            "direction": "BUY" if d_in.type == mt5.DEAL_TYPE_BUY else "SELL",
            "lot": d_in.volume, "entry_price": d_in.price, "exit_price": last.price, "sl": sl, "tp": tp,
            "commission": round(p["commission"], 2), "swap": round(p["swap"], 2), "profit": round(p["profit"], 2),
            "opened_at": iso(d_in.time), "closed_at": iso(last.time), "status": "CLOSED",
            "contract_size": getattr(info, "trade_contract_size", None), "digits": getattr(info, "digits", None),
        })

    for pos in mt5.positions_get() or []:
        info = mt5.symbol_info(pos.symbol)
        out.append({
            "ticket": str(pos.identifier), "symbol": pos.symbol,
            "direction": "BUY" if pos.type == mt5.POSITION_TYPE_BUY else "SELL",
            "lot": pos.volume, "entry_price": pos.price_open, "exit_price": None,
            "sl": pos.sl or None, "tp": pos.tp or None, "commission": 0, "swap": round(pos.swap, 2), "profit": None,
            "opened_at": iso(pos.time), "closed_at": None, "status": "OPEN",
            "contract_size": getattr(info, "trade_contract_size", None), "digits": getattr(info, "digits", None),
        })
    return out


def collect_candles(mt5, symbols: list[str]) -> list[dict[str, Any]]:
    tf_map = {"M15": mt5.TIMEFRAME_M15, "H1": mt5.TIMEFRAME_H1}
    result = []
    for sym in symbols:
        mt5.symbol_select(sym, True)
        for tf in TIMEFRAMES:
            rates = mt5.copy_rates_from_pos(sym, tf_map[tf], 0, 500)
            if rates is None or len(rates) == 0:
                continue
            bars = [[int(r["time"]), float(r["open"]), float(r["high"]), float(r["low"]), float(r["close"]), float(r["tick_volume"])] for r in rates]
            result.append({"symbol": sym, "timeframe": tf, "bars": bars})
    return result


# --------------------------------------------------------------------------- HTTP
def post(cfg: Config, payload: dict[str, Any]) -> dict[str, Any]:
    import requests

    for attempt in range(4):
        try:
            r = requests.post(f"{cfg.url.rstrip('/')}/api/sync/mt5", json=payload, headers={"X-Sync-Key": cfg.key}, timeout=60)
            if r.status_code == 401:
                log.error("Калиди синхронизатсия нодуруст аст")
                sys.exit(4)
            r.raise_for_status()
            return r.json()
        except requests.RequestException as e:
            wait = 2 ** attempt * 3
            log.warning("Хатои шабака (%s). Кӯшиши дубора баъд аз %s с", e, wait)
            time.sleep(wait)
    raise RuntimeError("Фиристодан иҷро нашуд")


def sync_once(cfg: Config, mt5) -> None:
    state = load_state()
    since = datetime.fromtimestamp(state.get("since", (datetime.now(timezone.utc) - timedelta(days=cfg.lookback_days)).timestamp()), tz=timezone.utc)
    trades = collect_trades(mt5, since)
    symbols = sorted({t["symbol"] for t in trades} | set(cfg.symbols))
    candles = collect_candles(mt5, symbols)
    account = mt5.account_info()
    acc = str(account.login) if account else None
    for i in range(0, max(len(trades), 1), BATCH):
        res = post(cfg, {"account": acc, "trades": trades[i:i + BATCH], "candles": candles if i == 0 else []})
        log.info("Синхронизатсия: %s", res)
    # Бо 2 рӯз такрор, то OPEN → CLOSED дар шаб гум нашавад
    state["since"] = (datetime.now(timezone.utc) - timedelta(days=2)).timestamp()
    save_state(state)


# --------------------------------------------------------------------------- dry-run
def sample_payload() -> dict[str, Any]:
    now = datetime.now(timezone.utc)
    return {
        "account": "demo",
        "trades": [
            {"ticket": "1001", "symbol": "XAUUSD.m", "direction": "BUY", "lot": 0.5, "entry_price": 2648.1, "exit_price": 2656.4,
             "sl": 2644.0, "tp": 2657.0, "commission": 3.5, "swap": 0, "profit": 415.0,
             "opened_at": (now - timedelta(hours=3)).isoformat(), "closed_at": (now - timedelta(hours=2)).isoformat(),
             "status": "CLOSED", "contract_size": 100, "digits": 2},
            {"ticket": "1002", "symbol": "EURUSD", "direction": "SELL", "lot": 1.0, "entry_price": 1.0541, "exit_price": None,
             "sl": 1.0560, "tp": 1.0500, "commission": 0, "swap": 0, "profit": None,
             "opened_at": (now - timedelta(minutes=20)).isoformat(), "closed_at": None, "status": "OPEN", "contract_size": 100000, "digits": 5},
        ],
        "candles": [{"symbol": "XAUUSD.m", "timeframe": "M15", "bars": [[int(now.timestamp()) - 900 * i, 2650.0, 2651.0, 2649.0, 2650.5, 120.0] for i in range(3, 0, -1)]}],
    }


def validate(payload: dict[str, Any]) -> list[str]:
    errs = []
    for t in payload["trades"]:
        for k in ("ticket", "symbol", "direction", "lot", "entry_price", "opened_at", "status"):
            if t.get(k) in (None, ""):
                errs.append(f"{t.get('ticket')}: {k} холӣ")
        if t["direction"] not in ("BUY", "SELL"):
            errs.append(f"{t['ticket']}: direction")
        if t["status"] == "CLOSED" and t.get("exit_price") is None:
            errs.append(f"{t['ticket']}: exit_price лозим")
    for c in payload["candles"]:
        if any(len(b) != 6 for b in c["bars"]):
            errs.append(f"{c['symbol']}: бар бояд 6 қимат дошта бошад")
    return errs


def main() -> int:
    ap = argparse.ArgumentParser(description="MT5 → Журнал синхронизатсия")
    ap.add_argument("--url", default=os.environ.get("JOURNAL_URL", ""))
    ap.add_argument("--key", default=os.environ.get("SYNC_KEY", ""))
    ap.add_argument("--symbols", default=os.environ.get("SYNC_SYMBOLS", ""))
    ap.add_argument("--interval", type=int, default=60)
    ap.add_argument("--once", action="store_true")
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")

    if args.dry_run:
        payload = sample_payload()
        errs = validate(payload)
        print(json.dumps(payload, ensure_ascii=False, indent=2)[:600])
        if errs:
            log.error("Хатоҳо: %s", errs)
            return 1
        log.info("Санҷиши dry-run гузашт: %d савдо, %d силсилаи шамъ", len(payload["trades"]), len(payload["candles"]))
        return 0

    if not args.url or not args.key:
        log.error("JOURNAL_URL ва SYNC_KEY лозиманд")
        return 1
    cfg = Config(url=args.url, key=args.key, symbols=[s.strip() for s in args.symbols.split(",") if s.strip()], interval=max(15, args.interval))
    mt5 = mt5_module()
    try:
        while True:
            try:
                sync_once(cfg, mt5)
            except Exception as e:  # noqa: BLE001 — демон бояд кор кунад
                log.exception("Хатои синхронизатсия: %s", e)
            if args.once:
                break
            time.sleep(cfg.interval)
    finally:
        mt5.shutdown()
    return 0


if __name__ == "__main__":
    sys.exit(main())
