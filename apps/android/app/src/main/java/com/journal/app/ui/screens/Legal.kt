package com.journal.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journal.app.i18n.I18n
import com.journal.app.ui.components.Ic
import com.journal.app.ui.components.tap

enum class LegalDoc { Terms, Privacy }

/** White «paper» document: formal serif typography, numbered sections */
@Composable
fun LegalScreen(doc: LegalDoc, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val en = I18n.lang == "en"
    val (title, sections) = when (doc) {
        LegalDoc.Terms -> (if (en) "Terms of Use" else "Условия использования") to (if (en) Legal.termsEn else Legal.termsRu)
        LegalDoc.Privacy -> (if (en) "Privacy Policy" else "Политика конфиденциальности") to (if (en) Legal.privacyEn else Legal.privacyRu)
    }
    val ink = Color(0xFF1B1D22); val soft = Color(0xFF5A5F69)
    Box(Modifier.fillMaxSize().background(Color(0xFFF7F6F2))) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).tap(onClose), contentAlignment = Alignment.Center) { Icon(Ic.ArrowLeft, null, tint = ink, modifier = Modifier.size(20.dp)) }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 26.dp, vertical = 8.dp).widthIn(max = 680.dp)) {
                Text("Trade Atlas", style = TextStyle(fontFamily = Serif, fontStyle = FontStyle.Italic, fontSize = 15.sp, color = soft))
                Text(title, style = TextStyle(fontFamily = Serif, fontSize = 34.sp, lineHeight = 38.sp, color = ink), modifier = Modifier.padding(top = 4.dp))
                Text(if (en) "Effective date: 3 December 2026 · Version 1.0" else "Дата вступления в силу: 3 декабря 2026 г. · Редакция 1.0", style = TextStyle(fontFamily = Serif, fontSize = 13.sp, color = soft), modifier = Modifier.padding(top = 8.dp, bottom = 18.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFD9D6CE)))
                sections.forEachIndexed { i, (h, body) ->
                    Text("${i + 1}. $h", style = TextStyle(fontFamily = Serif, fontSize = 19.sp, lineHeight = 24.sp, color = ink), modifier = Modifier.padding(top = 22.dp, bottom = 6.dp))
                    Text(body, style = TextStyle(fontFamily = Serif, fontSize = 15.sp, lineHeight = 23.sp, color = Color(0xFF30333A)))
                }
                Box(Modifier.padding(top = 28.dp).fillMaxWidth().height(1.dp).background(Color(0xFFD9D6CE)))
                Text(if (en) "© 2026 Trade Atlas. All rights reserved." else "© 2026 Trade Atlas. Все права защищены.", style = TextStyle(fontFamily = Serif, fontStyle = FontStyle.Italic, fontSize = 13.sp, color = soft), modifier = Modifier.padding(vertical = 18.dp))
            }
        }
    }
}

object Legal {
    val termsRu = listOf(
        "Предмет и принятие условий" to "Настоящие Условия использования (далее — «Условия») регулируют доступ к приложению Trade Atlas и связанным веб-сервисам (далее — «Сервис»): торговому журналу, аналитике, заметкам и AI-аналитику. Выполняя вход (в том числе через Google), вы подтверждаете, что прочитали Условия и Политику конфиденциальности, понимаете их и принимаете в полном объёме. Если вы не согласны хотя бы с одним положением, не используйте Сервис.",
        "Характер Сервиса" to "Trade Atlas — инструмент учёта и самоанализа торговой деятельности. Сервис не является брокером, биржей, инвестиционным советником или финансовой организацией, не принимает и не хранит денежные средства, не исполняет реальные сделки на рынке и не подключается к вашему брокерскому счёту без вашего прямого действия. «Сделки» в журнале — это записи, которые вы создаёте сами или поручаете создать AI-аналитику; автоматическое срабатывание Stop-Loss, Take-Profit и лимитных ордеров является моделированием по рыночным котировкам и не порождает реальных торговых операций.",
        "Отсутствие инвестиционных рекомендаций" to "Любая информация, расчёты, статистика, графики и ответы AI-аналитика носят исключительно информационный и образовательный характер и не являются индивидуальной инвестиционной рекомендацией, офертой или побуждением к совершению сделок. Торговля финансовыми инструментами, включая производные инструменты, контракты на разницу цен, фьючерсы и криптовалютные бессрочные контракты, сопряжена с высоким риском, в том числе с риском полной потери вложенных средств. Решения о сделках вы принимаете самостоятельно и под свою ответственность.",
        "Рыночные данные" to "Котировки и свечи получаются из открытых источников (в том числе OKX, Gate.io и Yahoo Finance) и могут содержать задержки, пропуски, расхождения с котировками вашего брокера или ошибки. Сервис не гарантирует точность, полноту и непрерывность рыночных данных; результаты расчёта PnL, R:R, маржи и автоматического закрытия позиций являются оценочными.",
        "AI-аналитик" to "AI-аналитик формирует ответы на основе языковой модели, ваших данных журнала и изображений графиков. Ответы могут быть неточными, неполными или устаревшими. Проверяйте важные выводы самостоятельно. Поручая AI записать или закрыть сделку, вы подтверждаете, что такое действие выполняется от вашего имени.",
        "Учётная запись и доступ" to "Сервис предназначен для личного использования владельцем журнала. Вы обязуетесь обеспечивать конфиденциальность своего аккаунта Google и устройства, не передавать доступ третьим лицам и незамедлительно сообщать о несанкционированном доступе. Мы вправе ограничить доступ при нарушении Условий, попытках вмешательства в работу Сервиса или требованиях закона.",
        "Ваши данные и контент" to "Записи, заметки, изображения и иные материалы, которые вы добавляете, принадлежат вам. Вы предоставляете Сервису неисключительное право хранить и обрабатывать их исключительно в объёме, необходимом для работы функций (хранение, отображение, расчёт статистики, поиск похожих сетапов, ответы AI). Вы можете в любой момент удалить отдельные записи или все данные через «Настройки → Удалить данные».",
        "Допустимое использование" to "Запрещается: использовать Сервис в противоправных целях; пытаться получить несанкционированный доступ к системам или чужим данным; нарушать работу Сервиса, в том числе автоматизированной нагрузкой; загружать вредоносный код или материалы, нарушающие права третьих лиц; выполнять обратную разработку, за исключением случаев, прямо разрешённых законом.",
        "Ограничение ответственности" to "Сервис предоставляется «как есть» и «по мере доступности». В максимально допустимой законом степени мы не несём ответственности за упущенную выгоду, торговые убытки, потерю данных, перерывы в работе, а также за косвенные и случайные убытки, возникшие в связи с использованием Сервиса или невозможностью его использования, включая решения, принятые на основе рыночных данных или ответов AI.",
        "Изменения Сервиса и Условий" to "Мы можем развивать и изменять функции Сервиса, а также обновлять Условия. Существенные изменения публикуются в приложении. Продолжение использования Сервиса после вступления изменений в силу означает согласие с новой редакцией.",
        "Применимое право и споры" to "К Условиям применяется право страны вашего постоянного проживания в части, в которой это прямо требуется законодательством о защите прав потребителей; в остальном — общепринятые принципы международного частного права. Споры разрешаются путём переговоров, а при недостижении согласия — в компетентном суде.",
        "Контакты" to "Вопросы по Условиям направляйте владельцу Сервиса через раздел «Настройки» приложения.",
    )
    val privacyRu = listOf(
        "Общие положения" to "Настоящая Политика описывает, какие данные обрабатывает Trade Atlas, для каких целей, на каком основании, как долго они хранятся и какими правами вы обладаете. Мы придерживаемся принципов минимизации данных, ограничения цели и прозрачности.",
        "Какие данные мы обрабатываем" to "• Данные аккаунта: адрес электронной почты и идентификатор, полученные от Google при входе.\n• Данные журнала: сделки (инструмент, направление, цены, объём, плечо, время, SL/TP, результат), заметки, эмоции, теги, правила дисциплины, скриншоты и изображения.\n• Данные AI-чата: ваши сообщения, приложенные изображения и ответы.\n• Технические данные: события использования приложения (например, открытие экранов), необходимые для аналитики поведения в торговле и стабильной работы.\nМы не запрашиваем паспортные данные, банковские реквизиты и доступ к брокерским счетам.",
        "Цели обработки" to "Предоставление функций журнала и статистики; автоматическое моделирование исполнения SL/TP и лимитных ордеров; поиск похожих сетапов; формирование ответов AI-аналитика; синхронизация между вашими устройствами; обеспечение безопасности и предотвращение злоупотреблений.",
        "Правовые основания" to "Исполнение договора (предоставление Сервиса по вашему запросу), ваше согласие (вход и загрузка материалов) и законный интерес в обеспечении безопасности и улучшении качества Сервиса.",
        "Обработчики и передача данных" to "Данные хранятся у провайдера инфраструктуры Supabase (база данных и хранилище файлов) и обрабатываются серверной частью на платформе Vercel. Для ответов AI текст запроса, необходимые выдержки из журнала и изображения графиков передаются поставщику языковой модели (Google Gemini) только в объёме, нужном для ответа. Рыночные котировки запрашиваются из открытых источников без передачи ваших персональных данных. Мы не продаём персональные данные и не используем их для рекламы.",
        "Хранение и удаление" to "Данные хранятся, пока существует ваш журнал. При заполнении базы очень старые сделки могут быть перенесены в локальный архив на вашем телефоне. Вы можете удалить отдельные сделки и заметки (свайп вправо) или все данные сразу («Настройки → Удалить данные»): записи удаляются из базы, а файлы — из хранилища без возможности восстановления.",
        "Безопасность" to "Передача данных защищена шифрованием TLS; доступ к записям ограничен на уровне базы данных правилами построчной безопасности (RLS); привилегированные серверные операции защищены отдельным секретом. Ни одна система не может гарантировать абсолютную безопасность, однако мы применяем разумные организационные и технические меры.",
        "Ваши права" to "Вы вправе получить доступ к своим данным и их копию (экспорт), исправить их, удалить, ограничить обработку и отозвать согласие, прекратив использование Сервиса и удалив данные. Для реализации прав используйте функции приложения или свяжитесь с владельцем Сервиса.",
        "Дети" to "Сервис не предназначен для лиц младше 18 лет и не собирает намеренно их данные.",
        "Изменения Политики" to "Мы можем обновлять Политику; актуальная редакция всегда доступна в приложении с указанием даты вступления в силу.",
    )
    val termsEn = listOf(
        "Subject and acceptance" to "These Terms of Use («Terms») govern access to the Trade Atlas app and related web services («Service»): the trading journal, analytics, notes and the AI analyst. By signing in (including with Google) you confirm that you have read, understood and fully accept these Terms and the Privacy Policy. If you disagree with any provision, do not use the Service.",
        "Nature of the Service" to "Trade Atlas is a record-keeping and self-analysis tool. It is not a broker, exchange, investment adviser or financial institution; it does not accept or hold funds, does not execute real market orders and does not connect to your brokerage account without your direct action. «Trades» in the journal are records you create yourself or ask the AI analyst to create; automatic Stop-Loss, Take-Profit and limit-order execution is a simulation based on market quotes and creates no real transactions.",
        "No investment advice" to "All information, calculations, statistics, charts and AI answers are for informational and educational purposes only and are not personal investment advice, an offer or a solicitation to trade. Trading financial instruments, including derivatives, CFDs, futures and crypto perpetual contracts, carries a high level of risk, including the loss of all invested capital. You make trading decisions independently and at your own risk.",
        "Market data" to "Quotes and candles come from open sources (including OKX, Gate.io and Yahoo Finance) and may be delayed, incomplete, differ from your broker's prices or contain errors. The Service does not guarantee the accuracy, completeness or continuity of market data; PnL, R:R, margin and automatic position closing are estimates.",
        "AI analyst" to "The AI analyst generates answers with a language model using your journal data and chart images. Answers may be inaccurate, incomplete or outdated; verify important conclusions yourself. When you ask the AI to record or close a trade, you confirm that the action is performed on your behalf.",
        "Account and access" to "The Service is intended for personal use by the journal owner. You must keep your Google account and device secure, not share access with third parties and promptly report any unauthorised access. We may restrict access in case of breach of these Terms, interference with the Service or legal requirements.",
        "Your data and content" to "Entries, notes, images and other materials you add belong to you. You grant the Service a non-exclusive right to store and process them solely as needed to provide its features (storage, display, statistics, similar-setup search, AI answers). You can delete individual entries or all data at any time via «Settings → Delete data».",
        "Acceptable use" to "You must not: use the Service unlawfully; attempt unauthorised access to systems or others' data; disrupt the Service, including by automated load; upload malicious code or materials infringing third-party rights; reverse-engineer the Service except where expressly permitted by law.",
        "Limitation of liability" to "The Service is provided «as is» and «as available». To the maximum extent permitted by law we are not liable for lost profits, trading losses, data loss, interruptions, or indirect and incidental damages arising from the use of or inability to use the Service, including decisions made on the basis of market data or AI answers.",
        "Changes" to "We may develop and change the Service and update these Terms. Material changes are announced in the app. Continued use after changes take effect means acceptance of the updated Terms.",
        "Governing law and disputes" to "Mandatory consumer-protection law of your country of residence applies where required; otherwise generally accepted principles of private international law apply. Disputes are resolved by negotiation and, failing agreement, by a competent court.",
        "Contact" to "Questions about these Terms can be sent to the owner of the Service via the app's Settings.",
    )
    val privacyEn = listOf(
        "General" to "This Policy explains what data Trade Atlas processes, why, on what basis, for how long and what rights you have. We follow the principles of data minimisation, purpose limitation and transparency.",
        "Data we process" to "• Account data: e-mail address and identifier received from Google at sign-in.\n• Journal data: trades (instrument, direction, prices, size, leverage, time, SL/TP, result), notes, emotions, tags, discipline rules, screenshots and images.\n• AI chat data: your messages, attached images and the answers.\n• Technical data: app usage events (e.g. opening screens) needed for trading-behaviour analytics and reliable operation.\nWe do not request ID documents, bank details or access to brokerage accounts.",
        "Purposes" to "Providing the journal and statistics; simulating SL/TP and limit-order execution; finding similar setups; generating AI answers; syncing between your devices; security and abuse prevention.",
        "Legal bases" to "Performance of a contract (providing the Service at your request), your consent (signing in and uploading materials) and our legitimate interest in security and improving the Service.",
        "Processors and transfers" to "Data is stored with the infrastructure provider Supabase (database and file storage) and processed by the server on the Vercel platform. For AI answers, the request text, the necessary journal excerpts and chart images are sent to the language-model provider (Google Gemini) only to the extent needed for the answer. Market quotes are requested from open sources without sending your personal data. We do not sell personal data or use it for advertising.",
        "Retention and deletion" to "Data is kept while your journal exists. When the database is nearly full, very old trades may be moved to a local archive on your phone. You can delete individual trades and notes (swipe right) or all data at once («Settings → Delete data»): records are removed from the database and files from storage permanently.",
        "Security" to "Data in transit is protected by TLS; access to records is restricted in the database by row-level security (RLS); privileged server operations are protected by a separate secret. No system can guarantee absolute security, but we apply reasonable organisational and technical measures.",
        "Your rights" to "You may access your data and obtain a copy (export), correct, delete or restrict its processing, and withdraw consent by stopping use of the Service and deleting your data. Use the app's features or contact the owner of the Service.",
        "Children" to "The Service is not intended for persons under 18 and does not knowingly collect their data.",
        "Changes" to "We may update this Policy; the current version with its effective date is always available in the app.",
    )
}
