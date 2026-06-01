package com.agrolink.backend.service;

import com.agrolink.backend.dto.ChatDtos;
import com.agrolink.backend.dto.OrderDtos;
import com.agrolink.backend.dto.ProductDtos;
import com.agrolink.backend.model.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ChatbotService {

    // ── Fallback state machine ────────────────────────────────────────────────
    enum State {
        IDLE,
        F_NAME, F_CATEGORY, F_AVAILABILITY, F_QUANTITY, F_MIN_ORDER,
        F_PRICE, F_DESCRIPTION, F_PHOTO, F_CONFIRM,
        R_SEARCH, R_PICK, R_QTY, R_DELIVERY, R_CONFIRM
    }

    private static class Session {
        // LLM mode
        List<Map<String, String>> llmHistory = new ArrayList<>();
        // Fallback state machine
        State state = State.IDLE;
        Map<String, String> data = new HashMap<>();
        List<ProductDtos.ProductResponse> searchResults = new ArrayList<>();
        // Shared display history
        List<ChatDtos.ChatHistoryEntry> history = new ArrayList<>();

        void addHistory(String role, String content) {
            history.add(new ChatDtos.ChatHistoryEntry(role, content));
        }
    }

    private final ConcurrentHashMap<String, Session> sessions = new ConcurrentHashMap<>();

    private final OllamaService ollamaService;
    private final AuthContextService authContextService;
    private final ProductService productService;
    private final OrderService orderService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    // Cache Ollama availability — check at most once every 30 s
    private volatile boolean ollamaAvailable = false;
    private final AtomicLong lastAvailabilityCheck = new AtomicLong(0);
    private static final Pattern ACTION_PATTERN =
            Pattern.compile("\\[\\[ACTION:(\\{.*?\\})\\]\\]", Pattern.DOTALL);

    // ── Public API ────────────────────────────────────────────────────────────

    public ChatDtos.ChatResponse chat(String token, String message) {
        UserAccount user;
        try {
            user = authContextService.requireUser(token);
        } catch (Exception e) {
            return reply("Please log in first.", null, null);
        }

        Session session = sessions.computeIfAbsent(token, k -> new Session());
        message = message == null ? "" : message.trim();

        // Global reset — clear all state and return a fresh greeting immediately
        String lower = message.toLowerCase(Locale.ROOT);
        boolean isReset = !message.isBlank() && lower.matches("(cancel|restart|reset|start.over|başdan|yenidən|sıfırla).*");
        if (isReset) {
            session.state = State.IDLE;
            session.data.clear();
            session.searchResults = new ArrayList<>();
            session.llmHistory.clear();
            String greeting = user.getRole() == UserRole.FARMER
                    ? "Yenidən başladıq! 👋\n\nHansı məhsulu satmaq istəyirsiniz?"
                    : "Yenidən başladıq! 👋\n\nHansı məhsulu axtarırsınız?";
            session.addHistory("user", message);
            session.addHistory("bot", greeting);
            return new ChatDtos.ChatResponse(greeting, null, null);
        }

        session.addHistory("user", message);

        ChatDtos.ChatResponse response;
        if (isOllamaAvailable()) {
            response = handleWithLLM(session, token, message, user);
        } else {
            response = user.getRole() == UserRole.FARMER
                    ? handleFarmer(session, token, message, user)
                    : handleRestaurant(session, token, message, user);
        }

        session.addHistory("bot", response.reply());
        return response;
    }

    public List<ChatDtos.ChatHistoryEntry> getHistory(String token) {
        return sessions.getOrDefault(token, new Session()).history;
    }

    // ── Ollama availability cache ─────────────────────────────────────────────

    private boolean isOllamaAvailable() {
        long now = System.currentTimeMillis();
        if (now - lastAvailabilityCheck.get() > 30_000) {
            lastAvailabilityCheck.set(now);
            ollamaAvailable = ollamaService.isAvailable();
        }
        return ollamaAvailable;
    }

    // ── LLM-powered chat ─────────────────────────────────────────────────────

    private ChatDtos.ChatResponse handleWithLLM(Session s, String token, String message, UserAccount user) {
        String systemPrompt = user.getRole() == UserRole.FARMER
                ? buildFarmerPrompt(user)
                : buildRestaurantPrompt(user);

        // Seed LLM history with a short Azerbaijani example on first turn
        if (s.llmHistory.isEmpty()) {
            String seedUser = user.getRole() == UserRole.FARMER ? "salam" : "salam";
            String seedBot  = user.getRole() == UserRole.FARMER
                    ? "Salam " + user.getFullName() + "! AgroLink-ə xoş gəlmisiniz 👋 Yeni məhsul elanı yaratmaq istəyirsiniz?"
                    : "Salam " + user.getFullName() + "! AgroLink-ə xoş gəlmisiniz 👋 Hansı məhsulu axtarırsınız?";
            s.llmHistory.add(Map.of("role", "user", "content", seedUser));
            s.llmHistory.add(Map.of("role", "assistant", "content", seedBot));
        }

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        messages.addAll(s.llmHistory);
        String userMsg = message.isBlank() ? "Salam" : message;
        messages.add(Map.of("role", "user", "content", userMsg));

        String llmReply = ollamaService.chat(messages);
        if (llmReply == null) {
            // Ollama died mid-conversation — fall back
            ollamaAvailable = false;
            return user.getRole() == UserRole.FARMER
                    ? handleFarmer(s, token, message, user)
                    : handleRestaurant(s, token, message, user);
        }

        // Add to history before action parsing
        s.llmHistory.add(Map.of("role", "user", "content", userMsg));

        // Parse [[ACTION:{...}]] blocks
        Matcher matcher = ACTION_PATTERN.matcher(llmReply);
        String displayText = llmReply;
        ChatDtos.ChatResponse actionResult = null;

        while (matcher.find()) {
            displayText = displayText.replace(matcher.group(0), "").trim();
            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> action = objectMapper.readValue(matcher.group(1), Map.class);
                String type = (String) action.get("type");
                if ("CREATE_LISTING".equals(type)) {
                    actionResult = executeLLMCreateListing(action, user);
                } else if ("PLACE_ORDER".equals(type)) {
                    actionResult = executeLLMPlaceOrder(action, user);
                }
            } catch (Exception e) {
                displayText += "\n\n⚠️ " + e.getMessage();
            }
        }

        String finalReply;
        String actionType = null;
        Object actionData = null;

        if (actionResult != null) {
            finalReply = (displayText.isBlank() ? "" : displayText + "\n\n") + actionResult.reply();
            actionType = actionResult.actionType();
            actionData = actionResult.actionData();
            // Clear session so the next message starts a brand-new conversation
            s.llmHistory.clear();
            s.data.clear();
            if ("LISTING_CREATED".equals(actionType)) {
                finalReply += "\n\n---\nBaşqa elan yaratmaq üçün yeni məhsulun adını yazın.";
            } else if ("ORDER_PLACED".equals(actionType)) {
                finalReply += "\n\n---\nBaşqa məhsul axtarırsınızsa, adını yazın.";
            }
        } else {
            finalReply = displayText.isBlank() ? llmReply : displayText;
        }

        s.llmHistory.add(Map.of("role", "assistant", "content", finalReply));
        // Keep history bounded
        while (s.llmHistory.size() > 24) s.llmHistory.remove(0);

        return new ChatDtos.ChatResponse(finalReply, actionType, actionData);
    }

    private String buildFarmerPrompt(UserAccount user) {
        return """
Sən AgroLink Fermer Assistantısan. Sən YALNIZ Azərbaycan dilində danışmalısan. Heç vaxt ingilis dilindən istifadə etmə. Əgər bir sözü bilmirsənsə, onu sadə Azərbaycan sözləri ilə izah et.

Fərqli dildə sual versələr belə, CAVABINı HƏMİŞƏ AZƏRBAYCAN DİLİNDƏ VER.

Cari fermer: %s

Vəzifən: Fermerlərə məhsul elanı (listing) yaratmağa kömək etmək.

Azərbaycan dili lüğəti (bunları işlət):
- elan = məhsul bildirişi / listing
- məhsul = product
- qiymət = price
- miqdar = quantity, amount
- çatdırılma = delivery
- sifariş = order
- kq = kg
- kateqoriya = category
- mövcud = available
- gözlənilir = upcoming
- təsdiq = confirm
- əla = great / excellent
- başlayaq = let's start

Elan yaratmaq üçün bu 7 məlumatı ardıcıl topla:
1. Məhsulun adı
2. Kateqoriya (Tərəvəz / Meyvə / Taxıl / Süd məhsulları / Ət / Balıq / Digər)
3. Mövcudluq: AVAILABLE_NOW (indi var) yoxsa UPCOMING_HARVEST (gözlənilir)
4. Ümumi miqdar (kq)
5. Minimum sifariş (kq)
6. Fermer qiyməti (manat/kq) — restoranlar 15%% çox ödəyir
7. Qısa təsvir

⚠️ ƏSAS QAYDA: Hər dəfə YALNIZ BİR SUAL VER. Əvvəlki cavabı aldıqdan sonra növbəti sualı ver. Eyni anda 2 sual vermək YASAQDIR.

NÜMUNƏ SÖHBƏT:
User: salam
Sən: Salam %s! AgroLink-ə xoş gəlmisiniz 👋 Yeni elan yaratmaq istəyirsiniz?
User: bəli
Sən: Əla! Başlayaq. Məhsulunuzun adı nədir?
User: pomidor
Sən: Gözəl! Pomidoru hansı kateqoriyaya aid etmək istərdiniz? (Tərəvəz / Meyvə / Taxıl / Süd məhsulları / Ət / Balıq / Digər)
User: tərəvəz
Sən: İndi mövcudluq: məhsul indi hazırdır (indi var) yoxsa hələ yetişmir (gözlənilir)?
User: indi hazırdır
Sən: Neçə kq pomidorunuz var?
User: 300
Sən: Bir sifarişdə minimum neçə kq sata bilərsiniz?
User: 20
Sən: Bir kq üçün neçə manat istəyirsiniz? (Restoranlar 15%% çox ödəyəcək)
User: 1.50
Sən: Qısa bir təsvir yazın — məsələn, yetişmə üsulu, dadı haqqında.
User: Qubada becərilmiş, tam yetişmiş, üzvi pomidor
Sən: Təsdiqləyirsinizmi? Ad: Pomidor | Kateqoriya: Tərəvəz | Miqdar: 300 kq | Min sifariş: 20 kq | Qiymət: 1.50 ₼/kq | Restorana: 1.73 ₼/kq | Bəli / Xeyr?
User: bəli
Sən: ✅ Elan yaradılır...

Bütün məlumatlar toplanıb fermer TƏSDİQLƏDİKDƏN sonra DƏQIQ BU FORMATI çap et (başqa heç nə əlavə etmə, yalnız bu sətri):
[[ACTION:{"type":"CREATE_LISTING","name":"...","category":"...","availability":"AVAILABLE_NOW","quantity":500,"minimumOrder":20,"price":2.50,"description":"...","photoUrl":""}]]

Yalnız fermer təsdiqlədikdən sonra [[ACTION:...]] çap et. Hər dəfə YALNIZ BİR SUAL ver — əvvəlki cavabı almadan növbəti sualı vermə. Qısa və səmimi ol.
""".formatted(user.getFullName(), user.getFullName());
    }

    private String buildRestaurantPrompt(UserAccount user) {
        List<ProductDtos.ProductResponse> products = productService.getAllProducts();
        StringBuilder sb = new StringBuilder();
        for (ProductDtos.ProductResponse p : products) {
            sb.append(String.format("  [ID:%d] %s | %.2f ₼/kq | Min:%.0fkq | %s | %s%n",
                    p.id(), p.name(), p.restaurantPrice().doubleValue(),
                    p.minimumOrderAmount(), p.category(), p.farmer().farmLocation()));
        }
        if (sb.isEmpty()) sb.append("  (No products available yet)\n");

        return """
Sən AgroLink Restoran Assistantısan. Sən YALNIZ Azərbaycan dilində danışmalısan. Heç vaxt ingilis dilindən istifadə etmə. Fərqli dildə sual versələr belə, CAVABINI HƏMİŞƏ AZƏRBAYCAN DİLİNDƏ VER.

Cari restoran: %s

Mövcud məhsullar:
%s
Vəzifən: Restoranlara təzə məhsul tapmağa və sifariş verməyə kömək etmək.

Azərbaycan dili lüğəti (bunları işlət):
- sifariş = order
- məhsul = product
- qiymət = price (qiymətlərə 15%% komissiya artıq daxildir, manatla göstərilir)
- miqdar = quantity
- çatdırılma = delivery
- birbaşa fermer = direct contact with farmer
- partner logistika = partner logistics delivery
- minimum = ən az miqdar
- kq = kg
- təsdiq = confirm
- bəli = yes
- xeyr = no

NÜMUNƏ SÖHBƏT:
User: salam
Sən: Salam %s! AgroLink-ə xoş gəlmisiniz 👋 Hansı məhsulu axtarırsınız?
User: pomidor
Sən: Bizdə [ID:1] Üzvi Pomidor var — 2.76 ₼/kq, minimum 10 kq, Qubadan. Sifariş vermək istərdinizmi?
User: bəli, 30 kq
Sən: Çatdırılma üsulunu seçin: Birbaşa fermer (DIRECT_CONTACT) yoxsa Partner logistika (PARTNER_LOGISTICS)?
User: birbaşa
Sən: Xülasə: Üzvi Pomidor | 30 kq | 2.76 ₼/kq | Birbaşa fermer | Cəmi: 82.80 ₼. Təsdiqlərsinizmi? (Bəli / Xeyr)
User: bəli
Sən: ✅ Sifariş verilir...

Sifariş üçün lazım olan məlumatlar: hansı məhsul, neçə kq (≥ minimum), çatdırılma üsulu.
⚠️ ƏSAS QAYDA: Hər dəfə YALNIZ BİR SUAL ver. Əvvəlki cavabı almadan növbəti sualı vermə.
İstifadəçi TƏSDİQLƏDİKDƏN sonra DƏQIQ BU FORMATI çap et:
[[ACTION:{"type":"PLACE_ORDER","productId":1,"quantity":30,"delivery":"DIRECT_CONTACT"}]]

Yalnız istifadəçi bəli dedikdən sonra [[ACTION:...]] çap et. Qısa və səmimi ol.
""".formatted(user.getFullName(), sb.toString(), user.getFullName());
    }

    private ChatDtos.ChatResponse executeLLMCreateListing(Map<String, Object> action, UserAccount user) {
        try {
            String photoUrl = (String) action.getOrDefault("photoUrl", "");
            if (photoUrl == null || photoUrl.isBlank()) {
                photoUrl = "https://images.unsplash.com/photo-1542838132-92c53300491e?w=800";
            }
            String avail = (String) action.getOrDefault("availability", "AVAILABLE_NOW");
            ProductDtos.CreateProductRequest req = new ProductDtos.CreateProductRequest(
                    (String) action.get("name"),
                    (String) action.get("category"),
                    "UPCOMING_HARVEST".equals(avail) ? ProductAvailability.UPCOMING_HARVEST : ProductAvailability.AVAILABLE_NOW,
                    toDouble(action.get("quantity")),
                    toDouble(action.getOrDefault("minimumOrder", action.getOrDefault("minOrder", 10))),
                    BigDecimal.valueOf(toDouble(action.get("price"))).setScale(2, java.math.RoundingMode.HALF_UP),
                    (String) action.get("description"),
                    photoUrl,
                    "UPCOMING_HARVEST".equals(avail) ? LocalDate.now().plusWeeks(3) : null
            );
            ProductDtos.ProductResponse product = productService.createProduct(user, req);
            String availability = product.availability() == ProductAvailability.UPCOMING_HARVEST
                    ? "🕒 Gözlənilir" : "✅ İndi mövcuddur";
            return reply(String.format(
                    "✅ Elan uğurla yaradıldı!\n\n" +
                    "📎 Ad: %s\n" +
                    "🏷️ Kateqoriya: %s\n" +
                    "📊 Miqdar: %.0f kq\n" +
                    "📏 Min sifariş: %.0f kq\n" +
                    "🔱 Mövcudluq: %s\n" +
                    "💰 Fermer qiyməti: %.2f ₼/kq\n" +
                    "🏦 Restoran qiyməti: %.2f ₼/kq\n\n" +
                    "Marketpleysdə dərc edildi! 🚀",
                    product.name(), product.category(),
                    product.quantity(), product.minimumOrderAmount(),
                    availability,
                    product.farmerPrice().doubleValue(),
                    product.restaurantPrice().doubleValue()),
                    "LISTING_CREATED", product);
        } catch (Exception e) {
            String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            return reply("❌ Elan yaradılarkən xəta: " + msg, null, null);
        }
    }

    private ChatDtos.ChatResponse executeLLMPlaceOrder(Map<String, Object> action, UserAccount user) {
        try {
            long productId = toLong(action.get("productId"));
            double quantity = toDouble(action.get("quantity"));
            DeliveryChoice dc = DeliveryChoice.valueOf(
                    (String) action.getOrDefault("delivery", "DIRECT_CONTACT"));
            OrderDtos.OrderResponse order = orderService.placeOrder(user,
                    new OrderDtos.PlaceOrderRequest(productId, quantity, dc));
            return reply(String.format(
                    "✅ Sifariş #%d yaradıldı!\n\n" +
                    "📦 Məhsul: %s\n" +
                    "📏 Miqdar: %.0f kq\n" +
                    "💰 Cəmi: %.2f ₼\n\n" +
                    "Dashboard-da ödənişi tamamlayın.",
                    order.orderId(), order.productName(), order.quantity(),
                    order.totalPrice().doubleValue()), "ORDER_PLACED", order);
        } catch (Exception e) {
            String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            return reply("❌ Sifariş zamanı xəta: " + msg, null, null);
        }
    }

    // ── Fallback: Farmer state machine ───────────────────────────────────────

    private ChatDtos.ChatResponse handleFarmer(Session s, String token, String msg, UserAccount user) {
        String firstName = user.getFullName().split(" ")[0];

        if (s.state == State.IDLE) {
            if (!msg.isBlank()) {
                s.data.put("name", capitalise(msg));
                s.state = State.F_CATEGORY;
                return reply("Salam " + firstName + "! 👋 **" + s.data.get("name") + "** — hansı kateqoriyaya aiddir?\n\n(məs. Tərəvəz, Meyvə, Taxıl, Süd məhsulları, Ət)", null, null);
            }
            s.state = State.F_NAME;
            return reply("Salam " + firstName + "! 👋 Yeni elan yaratmağa hazıram.\n\nHansı məhsulu satmaq istəyirsiniz?", null, null);
        }
        if (s.state == State.F_NAME) {
            if (msg.isBlank()) return reply("Məhsulun adını yazın.", null, null);
            s.data.put("name", capitalise(msg));
            s.state = State.F_CATEGORY;
            return reply("**" + s.data.get("name") + "** — hansı kateqoriyaya aiddir?\n\n(məs. Tərəvəz, Meyvə, Taxıl)", null, null);
        }
        if (s.state == State.F_CATEGORY) {
            if (msg.isBlank()) return reply("Kateqoriya adını yazın.", null, null);
            s.data.put("category", capitalise(msg));
            s.state = State.F_AVAILABILITY;
            return reply("Bu məhsul hazırda mövcuddur yoxsa yığımı gözlənilir?\n\nYazın: `indi` / `gözlənilir`", null, null);
        }
        if (s.state == State.F_AVAILABILITY) {
            boolean upcoming = msg.toLowerCase().contains("gözl") || msg.toLowerCase().contains("upcom");
            s.data.put("availability", upcoming ? "UPCOMING_HARVEST" : "AVAILABLE_NOW");
            s.state = State.F_QUANTITY;
            return reply("Neçə **kilogram** məhsulunuz var?", null, null);
        }
        if (s.state == State.F_QUANTITY) {
            Double qty = parseDouble(msg);
            if (qty == null || qty <= 0) return reply("Düzgün rəqəm daxil edin (məs. `500`).", null, null);
            s.data.put("quantity", String.valueOf(qty));
            s.state = State.F_MIN_ORDER;
            return reply("Minimum sifariş miqdarı neçə kg-dır?", null, null);
        }
        if (s.state == State.F_MIN_ORDER) {
            Double min = parseDouble(msg);
            if (min == null || min <= 0) return reply("Düzgün rəqəm daxil edin (məs. `20`).", null, null);
            s.data.put("minOrder", String.valueOf(min));
            s.state = State.F_PRICE;
            return reply("Qiymət nə qədərdir? **USD/kg** (yalnız rəqəm yazın)", null, null);
        }
        if (s.state == State.F_PRICE) {
            Double price = parseDouble(msg);
            if (price == null || price <= 0) return reply("Düzgün qiymət daxil edin (məs. `2.50`).", null, null);
            s.data.put("price", String.valueOf(price));
            s.state = State.F_DESCRIPTION;
            return reply(String.format("Fermer qiyməti: **%.2f ₼/kq** → Restoran qiyməti: **%.2f ₼/kq**\n\nMəhsul haqqında qısa məlumat yazın:", price, price * 1.15), null, null);
        }
        if (s.state == State.F_DESCRIPTION) {
            if (msg.isBlank()) return reply("Qısa da olsa təsvir yazın.", null, null);
            s.data.put("description", msg);
            s.state = State.F_PHOTO;
            return reply("Foto URL (istəyə bağlı — birbaşa Enter ilə keçin)", null, null);
        }
        if (s.state == State.F_PHOTO) {
            s.data.put("photoUrl", msg.startsWith("http") ? msg : "");
            s.state = State.F_CONFIRM;
            return reply(buildFarmerSummary(s.data), null, null);
        }
        if (s.state == State.F_CONFIRM) {
            if (msg.toLowerCase().startsWith("b") || msg.toLowerCase().startsWith("y") || msg.toLowerCase().startsWith("ok")) {
                try {
                    ProductDtos.CreateProductRequest req = buildCreateRequest(s.data);
                    ProductDtos.ProductResponse product = productService.createProduct(user, req);
                    s.state = State.IDLE; s.data.clear();
                    return reply("✅ Elan uğurla yaradıldı!\n\n**" + product.name() + "** marketpleysdə dərc edildi!\n\n---\nBaşqa elan yaratmaq istəyirsiniz? Yeni məhsulun adını yazın.", "LISTING_CREATED", product);
                } catch (Exception e) {
                    s.state = State.IDLE;
                    return reply("❌ Xəta: " + e.getMessage(), null, null);
                }
            } else {
                s.state = State.IDLE; s.data.clear();
                return reply("Ləğv edildi. Yeni elan üçün sadəcə yazın.", null, null);
            }
        }
        return reply("Anlamadım. Yeni elan yaratmaq üçün məhsulun adını yazın.", null, null);
    }

    // ── Fallback: Restaurant state machine ───────────────────────────────────

    private ChatDtos.ChatResponse handleRestaurant(Session s, String token, String msg, UserAccount user) {
        String firstName = user.getFullName().split(" ")[0];

        if (s.state == State.IDLE) {
            s.state = State.R_SEARCH;
            if (!msg.isBlank()) return handleRestaurant(s, token, msg, user);
            return reply("Salam " + firstName + "! 🍽️ Hansı məhsulu axtarırsınız?\n\n(məs. *pomidor*, *alma*, *yumurta*)", null, null);
        }
        if (s.state == State.R_SEARCH) {
            if (msg.isBlank()) return reply("Axtardığınız məhsulun adını yazın.", null, null);
            List<ProductDtos.ProductResponse> all = productService.getAllProducts();
            String query = msg.toLowerCase(Locale.ROOT);
            s.searchResults = new ArrayList<>(all.stream()
                    .filter(p -> p.name().toLowerCase().contains(query)
                            || p.category().toLowerCase().contains(query)
                            || (p.description() != null && p.description().toLowerCase().contains(query)))
                    .limit(5).toList());
            if (s.searchResults.isEmpty())
                return reply("**\"" + msg + "\"** üçün heç bir nəticə tapılmadı. Başqa axtarın.", null, null);
            StringBuilder sb = new StringBuilder("Tapdım! **" + s.searchResults.size() + " nəticə** **\"" + msg + "\"** üçün:\n\n");
            for (int i = 0; i < s.searchResults.size(); i++) {
                ProductDtos.ProductResponse p = s.searchResults.get(i);
                sb.append(String.format("**%d.** %s — %.2f ₼/kq (min. %.0f kq)\n   📍 %s | ⭐ %.1f\n\n",
                        i + 1, p.name(), p.restaurantPrice().doubleValue(), p.minimumOrderAmount(),
                        p.farmer().farmLocation(), p.farmer().rating()));
            }
            sb.append("Hansını seçirsiniz? (nömrə yazın)");
            s.state = State.R_PICK;
            return reply(sb.toString(), null, null);
        }
        if (s.state == State.R_PICK) {
            Integer pick = parseInt(msg);
            if (pick == null || pick < 1 || pick > s.searchResults.size())
                return reply("1 ilə " + s.searchResults.size() + " arasında nömrə yazın.", null, null);
            ProductDtos.ProductResponse chosen = s.searchResults.get(pick - 1);
            s.data.put("productId", String.valueOf(chosen.id()));
            s.data.put("productName", chosen.name());
            s.data.put("minOrder", String.valueOf(chosen.minimumOrderAmount()));
            s.state = State.R_QTY;
            return reply(String.format("Seçdiniz: **%s** — %.2f ₼/kq\n\nNeçə kq sifariş etmək istəyirsiniz? (Minimum: %.0f kq)",
                    chosen.name(), chosen.restaurantPrice().doubleValue(), chosen.minimumOrderAmount()), null, null);
        }
        if (s.state == State.R_QTY) {
            Double qty = parseDouble(msg);
            double minOrder = parseDouble(s.data.getOrDefault("minOrder", "1"));
            if (qty == null || qty < minOrder)
                return reply(String.format("Minimum %.0f kg sifariş edilməlidir.", minOrder), null, null);
            s.data.put("quantity", String.valueOf(qty));
            s.state = State.R_DELIVERY;
            return reply("Çatdırılma:\n**1.** Birbaşa fermer\n**2.** Partner logistika\n\nNömrə: `1` / `2`", null, null);
        }
        if (s.state == State.R_DELIVERY) {
            boolean logistics = msg.toLowerCase().contains("2") || msg.toLowerCase().contains("partner");
            String delivery = logistics ? "PARTNER_LOGISTICS" : "DIRECT_CONTACT";
            s.data.put("delivery", delivery);
            s.state = State.R_CONFIRM;
            try {
                long pid = Long.parseLong(s.data.get("productId"));
                double qty = parseDouble(s.data.get("quantity"));
                DeliveryChoice dc = DeliveryChoice.valueOf(delivery);
                OrderDtos.PricePreviewResponse preview = orderService.previewPrice(new OrderDtos.PricePreviewRequest(pid, qty, dc));
                return reply(String.format("💰 **Cəmi: %.2f ₼** (%.0f kq × %.2f ₼/kq)\n🚚 %s\n\nSifarişi vermək istəyirsiniz? (`bəli` / `xeyr`)",
                        preview.totalPrice().doubleValue(), qty, preview.finalUnitPrice().doubleValue(),
                        logistics ? "Partner logistika" : "Birbaşa əlaqə"), null, null);
            } catch (Exception e) {
                return reply("Qiymət hesablamasında xəta: " + e.getMessage(), null, null);
            }
        }
        if (s.state == State.R_CONFIRM) {
            String l = msg.toLowerCase();
            if (l.startsWith("b") || l.startsWith("y") || l.startsWith("ok") || l.startsWith("yes")) {
                try {
                    long pid = Long.parseLong(s.data.get("productId"));
                    double qty = parseDouble(s.data.get("quantity"));
                    DeliveryChoice dc = DeliveryChoice.valueOf(s.data.get("delivery"));
                    OrderDtos.OrderResponse order = orderService.placeOrder(user, new OrderDtos.PlaceOrderRequest(pid, qty, dc));
                    s.state = State.IDLE; s.data.clear(); s.searchResults = new ArrayList<>();
                    return reply(String.format("✅ Sifariş #%d yaradıldı!\n📦 %s — %.0f kq\n💰 %.2f ₼\n\nDashboard-da ödəniş edin.\n\n---\nBaşqa məhsul axtarırsınızsa, adını yazın.",
                            order.orderId(), order.productName(), order.quantity(), order.totalPrice().doubleValue()),
                            "ORDER_PLACED", order);
                } catch (Exception e) {
                    s.state = State.IDLE;
                    return reply("❌ Xəta: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()), null, null);
                }
            } else {
                s.state = State.IDLE; s.data.clear(); s.searchResults = new ArrayList<>();
                return reply("Sifariş ləğv edildi.", null, null);
            }
        }
        return reply("Anlamadım. Axtardığınız məhsulun adını yazın.", null, null);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private ChatDtos.ChatResponse reply(String text, String actionType, Object actionData) {
        return new ChatDtos.ChatResponse(text, actionType, actionData);
    }

    private String buildFarmerSummary(Map<String, String> data) {
        boolean upcoming = "UPCOMING_HARVEST".equals(data.get("availability"));
        return "📋 **Elan xülasəsi:**\n\n" +
                "🌿 Məhsul: **" + data.get("name") + "**\n" +
                "📂 Kateqoriya: " + data.get("category") + "\n" +
                "✅ Status: " + (upcoming ? "Yığım gözlənilir" : "İndi mövcuddur") + "\n" +
                "⚧  Miqdar: " + data.get("quantity") + " kq\n" +
                "📦 Min. sifariş: " + data.get("minOrder") + " kq\n" +
                String.format("💰 Qiymət: %s ₼/kq", data.get("price")) + "\n\n" +
                "Elanı dərc etmək istəyirsiniz? (`bəli` / `xeyr`)";
    }

    private ProductDtos.CreateProductRequest buildCreateRequest(Map<String, String> data) {
        boolean upcoming = "UPCOMING_HARVEST".equals(data.get("availability"));
        String photo = data.getOrDefault("photoUrl", "");
        if (photo.isBlank()) photo = "https://images.unsplash.com/photo-1542838132-92c53300491e?w=800";
        return new ProductDtos.CreateProductRequest(
                data.get("name"), data.get("category"),
                upcoming ? ProductAvailability.UPCOMING_HARVEST : ProductAvailability.AVAILABLE_NOW,
                parseDouble(data.get("quantity")), parseDouble(data.get("minOrder")),
                BigDecimal.valueOf(parseDouble(data.get("price"))).setScale(2, java.math.RoundingMode.HALF_UP),
                data.get("description"), photo,
                upcoming ? LocalDate.now().plusWeeks(3) : null);
    }

    private double toDouble(Object v) {
        if (v instanceof Number n) return n.doubleValue();
        if (v instanceof String s) return Double.parseDouble(s.replaceAll("[^0-9.]", ""));
        throw new IllegalArgumentException("Cannot convert to double: " + v);
    }

    private long toLong(Object v) {
        if (v instanceof Number n) return n.longValue();
        if (v instanceof String s) return Long.parseLong(s.replaceAll("[^0-9]", ""));
        throw new IllegalArgumentException("Cannot convert to long: " + v);
    }

    private Double parseDouble(String s) {
        if (s == null) return null;
        try { return Double.parseDouble(s.replaceAll("[^0-9.]", "").trim()); }
        catch (NumberFormatException e) { return null; }
    }

    private Integer parseInt(String s) {
        if (s == null) return null;
        try { return Integer.parseInt(s.replaceAll("[^0-9]", "").trim()); }
        catch (NumberFormatException e) { return null; }
    }

    private String capitalise(String s) {
        if (s == null || s.isBlank()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
