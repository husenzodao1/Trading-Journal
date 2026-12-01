//+------------------------------------------------------------------+
//| JournalSync.mq5 — Советники ихтиёрии синхронизатсия бо Журнал     |
//| Ҳар InpIntervalSec сония савдоҳои басташуда ва мавқеъҳои кушодаро|
//| ба /api/sync/mt5 мефиристад (сарлавҳаи X-Sync-Key).              |
//| Муҳим: Tools → Options → Expert Advisors → «Allow WebRequest» ва |
//| URL-и барномаро (масалан https://your-app.vercel.app) илова кунед.|
//+------------------------------------------------------------------+
#property copyright "Trade Journal"
#property version   "1.00"
#property strict

input string InpUrl         = "https://your-app.vercel.app"; // URL-и барнома
input string InpSyncKey     = "";                             // Калиди синхронизатсия
input int    InpIntervalSec = 60;                             // Давраи синхронизатсия (сония)
input int    InpLookbackDays= 30;                             // Таърих (рӯз) ҳангоми оғоз

datetime g_since = 0;

int OnInit()
{
   if(StringLen(InpSyncKey) < 20) { Print("JournalSync: калиди синхронизатсия холӣ аст"); return(INIT_PARAMETERS_INCORRECT); }
   g_since = TimeCurrent() - InpLookbackDays * 86400;
   EventSetTimer(MathMax(15, InpIntervalSec));
   SyncNow();
   return(INIT_SUCCEEDED);
}

void OnDeinit(const int reason) { EventKillTimer(); }
void OnTimer() { SyncNow(); }

string Iso(datetime t)
{
   MqlDateTime s; TimeToStruct(t, s);
   // Вақти сервери брокер → UTC
   long offset = (long)(TimeTradeServer() - TimeGMT());
   datetime u = (datetime)((long)t - offset);
   TimeToStruct(u, s);
   return StringFormat("%04d-%02d-%02dT%02d:%02d:%02dZ", s.year, s.mon, s.day, s.hour, s.min, s.sec);
}

string Num(double v, int digits) { return DoubleToString(v, digits); }
string JStr(string s) { StringReplace(s, "\\", "\\\\"); StringReplace(s, "\"", "\\\""); return "\"" + s + "\""; }

string TradeJson(string ticket, string symbol, string dir, double lot, double entry, double exitp, bool hasExit,
                 double sl, double tp, double commission, double swap, double profit, bool hasProfit,
                 datetime opened, datetime closed, bool isClosed)
{
   int d = (int)SymbolInfoInteger(symbol, SYMBOL_DIGITS);
   double cs = SymbolInfoDouble(symbol, SYMBOL_TRADE_CONTRACT_SIZE);
   string j = "{";
   j += "\"ticket\":" + JStr(ticket) + ",\"symbol\":" + JStr(symbol) + ",\"direction\":" + JStr(dir);
   j += ",\"lot\":" + Num(lot, 2) + ",\"entry_price\":" + Num(entry, d);
   j += ",\"exit_price\":" + (hasExit ? Num(exitp, d) : "null");
   j += ",\"sl\":" + (sl > 0 ? Num(sl, d) : "null") + ",\"tp\":" + (tp > 0 ? Num(tp, d) : "null");
   j += ",\"commission\":" + Num(MathAbs(commission), 2) + ",\"swap\":" + Num(swap, 2);
   j += ",\"profit\":" + (hasProfit ? Num(profit, 2) : "null");
   j += ",\"opened_at\":" + JStr(Iso(opened)) + ",\"closed_at\":" + (isClosed ? JStr(Iso(closed)) : "null");
   j += ",\"status\":" + JStr(isClosed ? "CLOSED" : "OPEN");
   j += ",\"contract_size\":" + Num(cs, 2) + ",\"digits\":" + IntegerToString(d) + "}";
   return j;
}

void SyncNow()
{
   if(!HistorySelect(g_since, TimeCurrent() + 86400)) return;
   string items = "";
   int count = 0;
   int total = HistoryDealsTotal();
   for(int i = 0; i < total; i++)
   {
      ulong deal = HistoryDealGetTicket(i);
      if(HistoryDealGetInteger(deal, DEAL_ENTRY) != DEAL_ENTRY_OUT && HistoryDealGetInteger(deal, DEAL_ENTRY) != DEAL_ENTRY_OUT_BY) continue;
      long pos = HistoryDealGetInteger(deal, DEAL_POSITION_ID);
      // Аҳди воридшавӣ барои ҳамин мавқеъ
      ulong inDeal = 0; double comm = 0, swap = 0, profit = 0;
      for(int k = 0; k < total; k++)
      {
         ulong t = HistoryDealGetTicket(k);
         if(HistoryDealGetInteger(t, DEAL_POSITION_ID) != pos) continue;
         comm += HistoryDealGetDouble(t, DEAL_COMMISSION) + HistoryDealGetDouble(t, DEAL_FEE);
         swap += HistoryDealGetDouble(t, DEAL_SWAP);
         profit += HistoryDealGetDouble(t, DEAL_PROFIT);
         if(HistoryDealGetInteger(t, DEAL_ENTRY) == DEAL_ENTRY_IN) inDeal = t;
      }
      if(inDeal == 0) continue;
      string dir = HistoryDealGetInteger(inDeal, DEAL_TYPE) == DEAL_TYPE_BUY ? "BUY" : "SELL";
      if(count > 0) items += ",";
      items += TradeJson(IntegerToString(pos), HistoryDealGetString(inDeal, DEAL_SYMBOL), dir,
                         HistoryDealGetDouble(inDeal, DEAL_VOLUME), HistoryDealGetDouble(inDeal, DEAL_PRICE),
                         HistoryDealGetDouble(deal, DEAL_PRICE), true, HistoryDealGetDouble(deal, DEAL_SL), HistoryDealGetDouble(deal, DEAL_TP),
                         comm, swap, profit, true, (datetime)HistoryDealGetInteger(inDeal, DEAL_TIME), (datetime)HistoryDealGetInteger(deal, DEAL_TIME), true);
      count++;
      if(count >= 400) break;
   }
   for(int p = 0; p < PositionsTotal() && count < 450; p++)
   {
      ulong ticket = PositionGetTicket(p);
      if(!PositionSelectByTicket(ticket)) continue;
      string dir = PositionGetInteger(POSITION_TYPE) == POSITION_TYPE_BUY ? "BUY" : "SELL";
      if(count > 0) items += ",";
      items += TradeJson(IntegerToString(PositionGetInteger(POSITION_IDENTIFIER)), PositionGetString(POSITION_SYMBOL), dir,
                         PositionGetDouble(POSITION_VOLUME), PositionGetDouble(POSITION_PRICE_OPEN), 0, false,
                         PositionGetDouble(POSITION_SL), PositionGetDouble(POSITION_TP), 0, PositionGetDouble(POSITION_SWAP), 0, false,
                         (datetime)PositionGetInteger(POSITION_TIME), 0, false);
      count++;
   }
   string body = "{\"account\":" + JStr(IntegerToString(AccountInfoInteger(ACCOUNT_LOGIN))) + ",\"trades\":[" + items + "],\"candles\":[]}";
   char data[]; char result[]; string resHeaders;
   StringToCharArray(body, data, 0, StringLen(body), CP_UTF8);
   string headers = "Content-Type: application/json\r\nX-Sync-Key: " + InpSyncKey + "\r\n";
   ResetLastError();
   int code = WebRequest("POST", InpUrl + "/api/sync/mt5", headers, 15000, data, result, resHeaders);
   if(code == -1) { PrintFormat("JournalSync: WebRequest хато %d — URL-ро дар танзимот иҷозат диҳед", GetLastError()); return; }
   if(code == 200) g_since = TimeCurrent() - 2 * 86400; // OPEN → CLOSED-и шабона гум намешавад
   PrintFormat("JournalSync: %d савдо фиристода шуд, ҷавоб %d %s", count, code, CharArrayToString(result, 0, -1, CP_UTF8));
}
//+------------------------------------------------------------------+
