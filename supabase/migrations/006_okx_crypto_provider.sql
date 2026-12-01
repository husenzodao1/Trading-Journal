-- =====================================================================
-- 006_okx_crypto_provider.sql
-- Манбаи фючерсҳои крипто: Bybit → OKX USDT-SWAP (бе калид; захира: Gate.io).
-- Рамзи дохилӣ (BTCUSDT) бетағйир мемонад — танҳо провайдер ва рамзи манбаъ.
-- =====================================================================
update public.instrument_catalog
   set provider = 'okx_swap',
       upstream_symbol = regexp_replace(symbol, 'USDT$', '') || '-USDT-SWAP',
       updated_at = now()
 where provider = 'bybit_linear';

