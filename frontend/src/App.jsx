import { useEffect, useMemo, useRef, useState, useCallback } from 'react'

const Logo = '/logo.jpeg'

const API_URL = 'http://localhost:8080/api'

const categoryTiles = [
  { title: 'Təzə məhsullar', subtitle: 'Available now', icon: '🌱', filter: 'AVAILABLE_NOW' },
  { title: 'Yığım gözləyir', subtitle: 'Upcoming harvest', icon: '🍇', filter: 'UPCOMING_HARVEST' },
  { title: 'Fermer məhsulları', subtitle: 'Direct from farm', icon: '🚜', filter: null },
  { title: 'Partner logistika', subtitle: 'Delivery support', icon: '🚚', filter: null },
  { title: 'Sertifikatlar', subtitle: 'Verified profiles', icon: '✅', filter: null },
  { title: 'AI Chatbot', subtitle: 'Chat to list/order', icon: '💬', filter: 'CHAT' },
]

const EMPTY_FARMER = {
  email: '', password: '', phone: '', voen: '',
  name: '', surname: '', farmLocation: '', soilInformation: '', certificates: '',
}

const EMPTY_RESTAURANT = {
  email: '', password: '', phone: '',
  businessName: '', contactName: '', location: '',
}

const EMPTY_PRODUCT = {
  name: '', category: '', availability: 'AVAILABLE_NOW',
  quantity: 100, minimumOrderAmount: 10, price: 2.5,
  description: '', photoUrl: '', expectedHarvestDate: '',
}

async function api(path, options = {}, token) {
  const response = await fetch(`${API_URL}${path}`, {
    method: options.method ?? 'GET',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { 'X-Auth-Token': token } : {}),
      ...(options.headers ?? {}),
    },
    body: options.body ? JSON.stringify(options.body) : undefined,
  })

  if (!response.ok) {
    const message = await response.text()
    throw new Error(message || 'Request failed')
  }

  return response.status === 204 ? null : response.json()
}

// ─── Sub-components ──────────────────────────────────────────────────────────

function Field({ label, children }) {
  return (
    <div className="field">
      <label className="field__label">{label}</label>
      {children}
    </div>
  )
}

function StatusBanner({ message, onClose }) {
  if (!message) return null
  return (
    <div className="status-banner">
      <span>{message}</span>
      <button type="button" className="btn btn--icon" onClick={onClose} aria-label="Dismiss">✕</button>
    </div>
  )
}

/** Renders **bold** and newlines from bot messages */
function MarkdownText({ text }) {
  if (!text) return null
  const lines = text.split('\n')
  return (
    <span>
      {lines.map((line, li) => {
        const parts = line.split(/(\*\*[^*]+\*\*)/g)
        return (
          <span key={li}>
            {li > 0 && <br />}
            {parts.map((part, pi) =>
              part.startsWith('**') && part.endsWith('**')
                ? <strong key={pi}>{part.slice(2, -2)}</strong>
                : <span key={pi}>{part}</span>
            )}
          </span>
        )
      })}
    </span>
  )
}

// ─── Main App ────────────────────────────────────────────────────────────────

function App() {
  // View routing: 'marketplace' | 'product' | 'auth' | 'dashboard' | 'cart'
  const [view, setView] = useState('marketplace')

  // Auth
  const [authTab, setAuthTab] = useState('login')
  const [registerRole, setRegisterRole] = useState('FARMER')
  const [loginForm, setLoginForm] = useState({ email: '', password: '' })
  const [farmerForm, setFarmerForm] = useState(EMPTY_FARMER)
  const [restaurantForm, setRestaurantForm] = useState(EMPTY_RESTAURANT)
  const [productForm, setProductForm] = useState(EMPTY_PRODUCT)
  const [searchQuery, setSearchQuery] = useState('')
  const [categoryFilter, setCategoryFilter] = useState(null)

  // Chat state
  const [chatMessages, setChatMessages] = useState([])
  const [chatInput, setChatInput] = useState('')
  const [chatLoading, setChatLoading] = useState(false)
  const chatEndRef = useRef(null)

  const [session, setSession] = useState(() => {
    try { return JSON.parse(localStorage.getItem('agrolink-session')) } catch { return null }
  })

  const [products, setProducts] = useState([])
  const [orders, setOrders] = useState([])
  const [notifications, setNotifications] = useState([])
  const [selectedProduct, setSelectedProduct] = useState(null)
  const [quantity, setQuantity] = useState(10)
  const [deliveryChoice, setDeliveryChoice] = useState('DIRECT_CONTACT')
  const [pricePreview, setPricePreview] = useState(null)
  const [cart, setCart] = useState([])
  const [statusMsg, setStatusMsg] = useState('')
  const [loading, setLoading] = useState(false)
  const [selectedOrder, setSelectedOrder] = useState(null)

  const filteredProducts = useMemo(() => {
    let list = products
    if (categoryFilter) {
      list = list.filter((p) => p.availability === categoryFilter)
    }
    const query = searchQuery.trim().toLowerCase()
    if (!query) return list

    return products.filter((product) => {
      return [product.name, product.category, product.description, product.farmer?.fullName, product.farmer?.farmLocation]
        .filter(Boolean)
        .some((value) => String(value).toLowerCase().includes(query))
    })
  }, [products, searchQuery, categoryFilter])

  // ── Data loaders ────────────────────────────────────────────────────────────

  const loadMarketplace = useCallback(async () => {
    const data = await api('/products')
    setProducts(data)
  }, [])

  const loadRoleData = useCallback(async (s = session) => {
    if (!s?.token) return
    const [notifData, orderData] = await Promise.all([
      api('/notifications/my', {}, s.token),
      s.role === 'RESTAURANT'
        ? api('/orders/my', {}, s.token)
        : api('/orders/farmer', {}, s.token),
    ])
    setNotifications(notifData)
    setOrders(orderData)
    // Sync the inspection panel with updated order data
    setSelectedOrder((prev) => prev ? (orderData.find((o) => o.orderId === prev.orderId) ?? null) : null)
  }, [session])

  useEffect(() => {
    loadMarketplace().catch((e) => setStatusMsg(e.message))
  }, [loadMarketplace])

  useEffect(() => {
    if (session?.token) loadRoleData().catch((e) => setStatusMsg(e.message))
  }, [session])

  // Auto-fetch price preview whenever product/qty/delivery changes
  useEffect(() => {
    if (!selectedProduct) { setPricePreview(null); return }
    const qty = Math.max(quantity || 1, selectedProduct.minimumOrderAmount)
    api('/orders/preview', {
      method: 'POST',
      body: { productId: selectedProduct.id, quantity: qty, deliveryChoice },
    })
      .then(setPricePreview)
      .catch(() => setPricePreview(null))
  }, [selectedProduct, quantity, deliveryChoice])

  // ── Session helpers ─────────────────────────────────────────────────────────

  function saveSession(authRes) {
    localStorage.setItem('agrolink-session', JSON.stringify(authRes))
    setSession(authRes)
    setStatusMsg(`Welcome back, ${authRes.fullName}!`)
    setView('marketplace')
  }

  function logout() {
    localStorage.removeItem('agrolink-session')
    setSession(null)
    setOrders([])
    setNotifications([])
    setCart([])
    setView('marketplace')
    setStatusMsg('Logged out successfully.')
  }

  // ── Auth handlers ────────────────────────────────────────────────────────────

  async function handleLogin(e) {
    e.preventDefault()
    setLoading(true)
    try {
      const data = await api('/auth/login', { method: 'POST', body: loginForm })
      saveSession(data)
    } catch (err) {
      setStatusMsg(err.message)
    } finally {
      setLoading(false)
    }
  }

  async function handleRegister(e) {
    e.preventDefault()
    setLoading(true)
    try {
      const endpoint = registerRole === 'FARMER' ? '/auth/register/farmer' : '/auth/register/restaurant'
      const body = registerRole === 'FARMER' ? farmerForm : restaurantForm
      const data = await api(endpoint, { method: 'POST', body })
      saveSession(data)
    } catch (err) {
      setStatusMsg(err.message)
    } finally {
      setLoading(false)
    }
  }

  // ── Cart / Order handlers ────────────────────────────────────────────────────

  function addToCart() {
    if (!selectedProduct || !pricePreview) return
    setCart((prev) => [
      ...prev,
      {
        id: `${selectedProduct.id}-${Date.now()}`,
        productId: selectedProduct.id,
        productName: selectedProduct.name,
        quantity: Number(pricePreview.quantity),
        deliveryChoice: pricePreview.deliveryChoice,
        totalPrice: Number(pricePreview.totalPrice),
      },
    ])
    setStatusMsg(`"${selectedProduct.name}" added to cart.`)
  }

  async function checkout() {
    if (!session || session.role !== 'RESTAURANT' || cart.length === 0) return
    setLoading(true)
    try {
      const created = []
      for (const item of cart) {
        const order = await api('/orders', {
          method: 'POST',
          body: { productId: item.productId, quantity: item.quantity, deliveryChoice: item.deliveryChoice },
        }, session.token)
        created.push(order)
      }
      setOrders((prev) => [...created, ...prev])
      setCart([])
      setView('dashboard')
      setStatusMsg('Orders placed! Proceed to pay each order to notify the farmer.')
    } catch (err) {
      setStatusMsg(err.message)
    } finally {
      setLoading(false)
    }
  }

  async function payOrder(orderId) {
    setLoading(true)
    try {
      await api(`/orders/${orderId}/pay`, { method: 'POST' }, session.token)
      await loadRoleData()
      setStatusMsg(`Order #${orderId} paid. Farmer has been notified.`)
    } catch (err) {
      setStatusMsg(err.message)
    } finally {
      setLoading(false)
    }
  }

  async function buyNow() {
    if (!session || session.role !== 'RESTAURANT' || !selectedProduct || !pricePreview) return
    setLoading(true)
    try {
      const order = await api('/orders', {
        method: 'POST',
        body: { productId: selectedProduct.id, quantity, deliveryChoice },
      }, session.token)
      await api(`/orders/${order.orderId}/pay`, { method: 'POST' }, session.token)
      await loadRoleData()
      setStatusMsg(`✅ Sifariş verildi! #${order.orderId} — ${selectedProduct.name} (${quantity} kq) — ${order.totalPrice.toFixed(2)} ₼`)
      setView('dashboard')
    } catch (err) {
      setStatusMsg(err.message)
    } finally {
      setLoading(false)
    }
  }

  async function markReady(orderId) {
    setLoading(true)
    try {
      await api(`/orders/${orderId}/ready`, { method: 'POST' }, session.token)
      await loadRoleData()
      setStatusMsg(`Order #${orderId} marked ready for pickup.`)
    } catch (err) {
      setStatusMsg(err.message)
    } finally {
      setLoading(false)
    }
  }

  async function markInDelivery(orderId) {
    setLoading(true)
    try {
      await api(`/orders/${orderId}/in-delivery`, { method: 'POST' }, session.token)
      await loadRoleData()
      setStatusMsg(`Order #${orderId} is now in delivery.`)
    } catch (err) {
      setStatusMsg(err.message)
    } finally {
      setLoading(false)
    }
  }

  async function markDelivered(orderId) {
    setLoading(true)
    try {
      await api(`/orders/${orderId}/delivered`, { method: 'POST' }, session.token)
      await loadRoleData()
      setSelectedOrder(null)
      setStatusMsg(`Order #${orderId} marked as delivered! ✅`)
    } catch (err) {
      setStatusMsg(err.message)
    } finally {
      setLoading(false)
    }
  }

  // ── Farmer listing handlers ──────────────────────────────────────────────────

  async function handleCreateListing(e) {
    e.preventDefault()
    setLoading(true)
    try {
      await api('/products', { method: 'POST', body: productForm }, session.token)
      setProductForm(EMPTY_PRODUCT)
      await loadMarketplace()
      setStatusMsg('New listing published to marketplace.')
    } catch (err) {
      setStatusMsg(err.message)
    } finally {
      setLoading(false)
    }
  }

  async function handleWhatsAppListing() {
    if (!chatMessage.trim()) return
    setLoading(true)
    try {
      await api('/chatbot/whatsapp/simulate', { method: 'POST', body: { message: chatInput } }, session.token)
      await loadMarketplace()
      setStatusMsg('WhatsApp bot created a new listing.')
    } catch (err) {
      setStatusMsg(err.message)
    } finally {
      setLoading(false)
    }
  }

  // ── Chat handler ──────────────────────────────────────────────────────────────

  async function sendChat(e) {
    e?.preventDefault()
    const text = chatInput.trim()
    if (!text || !session) return

    const userMsg = { role: 'user', content: text }
    setChatMessages((prev) => [...prev, userMsg])
    setChatInput('')
    setChatLoading(true)

    // Auto-scroll
    setTimeout(() => chatEndRef.current?.scrollIntoView({ behavior: 'smooth' }), 50)

    try {
      const data = await api('/chatbot/message', { method: 'POST', body: { message: text } }, session.token)
      const botMsg = { role: 'bot', content: data.reply }
      setChatMessages((prev) => [...prev, botMsg])

      // Handle side effects
      if (data.actionType === 'LISTING_CREATED') {
        setView('marketplace')
        setStatusMsg('✅ Yeni elan marketpleysdə dərc edildi!')
        loadMarketplace() // non-blocking refresh so nav is instant
      } else if (data.actionType === 'ORDER_PLACED') {
        await loadRoleData()
        setStatusMsg('✅ Order placed via chatbot!')
      }
    } catch (err) {
      setChatMessages((prev) => [...prev, { role: 'bot', content: '❌ ' + err.message }])
    } finally {
      setChatLoading(false)
      setTimeout(() => chatEndRef.current?.scrollIntoView({ behavior: 'smooth' }), 100)
    }
  }

  function openChat() {
    // Send initial greeting (empty message triggers IDLE→greeting)
    if (session && chatMessages.length === 0) {
      const greet = { role: 'user', content: '' }
      setChatMessages([greet])
      setChatLoading(true)
      api('/chatbot/message', { method: 'POST', body: { message: '' } }, session.token)
        .then((data) => {
          setChatMessages([{ role: 'bot', content: data.reply }])
        })
        .catch(() => {})
        .finally(() => setChatLoading(false))
    }
    setView('chat')
  }

  // ── Navigation helper ─────────────────────────────────────────────────────────

  function openProduct(product) {
    setSelectedProduct(product)
    setQuantity(product.minimumOrderAmount)
    setPricePreview(null)
    setView('product')
  }

  const cartTotal = cart.reduce((s, i) => s + i.totalPrice, 0)

  // ─────────────────────────────────────────────────────────────────────────────
  // RENDER
  // ─────────────────────────────────────────────────────────────────────────────

  return (
    <div className="shell">

      {/* ── Top strip ── */}
      <div className="top-strip">
        <span>Fermerlər üçün məhsul satışını və sifariş idarəsini vahid platformada edin</span>
        <div className="top-strip-chips">
          <span className="chip">Partner logistics</span>
          <span className="chip">SMS alerts</span>
          <span className="chip">WhatsApp bot</span>
        </div>
      </div>

      {/* ── Header ── */}
      <header className="site-header">
        <button type="button" className="brand-block" onClick={() => setView('marketplace')}>
          <img src={Logo} alt="AgroLink" className="brand-logo" />
          <div>
            <p className="brand-name">AgroLink</p>
            <p className="brand-sub">Farm-to-restaurant marketplace</p>
          </div>
        </button>

        <div className="search-wrap">
          <span className="search-icon">⌕</span>
          <input
            className="search-input"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            onFocus={() => setView('marketplace')}
            placeholder="Search products, farmers…"
          />
          {searchQuery && (
            <button type="button" className="btn btn--icon" onClick={() => setSearchQuery('')}>✕</button>
          )}
        </div>

        <nav className="header-nav">
          <button
            type="button"
            className={`nav-tab${view === 'marketplace' ? ' nav-tab--active' : ''}`}
            onClick={() => { setView('marketplace'); loadMarketplace() }}
          >
            Marketplace
          </button>
          {session ? (
            <>
              <button
                type="button"
                className={`nav-tab${view === 'dashboard' ? ' nav-tab--active' : ''}`}
                onClick={() => { setView('dashboard'); loadRoleData() }}
              >
                {session.role === 'FARMER' ? 'My Farm' : 'My Orders'}
                {notifications.filter((n) => !n.read).length > 0 && (
                  <span className="badge">{notifications.filter((n) => !n.read).length}</span>
                )}
              </button>
              {session.role === 'RESTAURANT' && (
                <button
                  type="button"
                  className={`nav-tab${view === 'cart' ? ' nav-tab--active' : ''}`}
                  onClick={() => setView('cart')}
                >
                  Cart {cart.length > 0 && <span className="badge">{cart.length}</span>}
                </button>
              )}
              <button
                type="button"
                className={`nav-tab nav-tab--chat${view === 'chat' ? ' nav-tab--active' : ''}`}
                onClick={openChat}
              >
                💬 {session.role === 'FARMER' ? 'Elan Bot' : 'Sifariş Bot'}
              </button>
              <button type="button" className="btn btn--ghost btn--sm" onClick={logout}>
                {session.fullName} · Logout
              </button>
            </>
          ) : (
            <button
              type="button"
              className={`btn btn--primary btn--sm${view === 'auth' ? ' btn--active' : ''}`}
              onClick={() => setView('auth')}
            >
              Login / Register
            </button>
          )}
        </nav>
      </header>

      <StatusBanner message={statusMsg} onClose={() => setStatusMsg('')} />

      {/* ══════════════════════════════════════════════
          VIEW: MARKETPLACE
      ══════════════════════════════════════════════ */}
      {view === 'marketplace' && (
        <div className="view-marketplace">
          {/* Category tiles */}
          <section className="category-row">
            {categoryTiles.map((tile) => (
              <button
                key={tile.title}
                type="button"
                className={`category-card${categoryFilter === tile.filter && tile.filter && tile.filter !== 'CHAT' ? ' category-card--active' : ''}`}
                onClick={() => {
                  if (tile.filter === 'CHAT') {
                    if (session) openChat()
                    else setView('auth')
                  } else if (tile.filter) {
                    setCategoryFilter((f) => (f === tile.filter ? null : tile.filter))
                  }
                }}
              >
                <span className="category-icon">{tile.icon}</span>
                <div>
                  <p className="category-title">{tile.title}</p>
                  <p className="category-sub">{tile.subtitle}</p>
                </div>
              </button>
            ))}
          </section>

          {/* Promo banner */}
          <section className="promo-banner">
            <div className="promo-phones">
              <div className="phone phone-l" />
              <div className="phone phone-c" />
              <div className="phone phone-r" />
            </div>
            <div className="promo-copy">
              <p className="label">Yığcam · Sürətli · Etibarlı</p>
              <h2>Ham sürətli, həm də rahat!</h2>
              <p>Fermerlər listings yaradır — restoranlar real final qiyməti görür və birbaşa sifariş verir.</p>
              {!session && (
                <button type="button" className="btn btn--primary" onClick={() => setView('auth')}>
                  Get started →
                </button>
              )}
            </div>
          </section>

          {/* Product grid */}
          <section className="marketplace-section">
            <div className="section-head">
              <div>
                <p className="label">Marketplace</p>
                <h2>Fresh Products</h2>
              </div>
              <span className="count">{filteredProducts.length} products</span>
            </div>

            {filteredProducts.length === 0 ? (
              <p className="empty-msg">No products found. {categoryFilter && <button type="button" className="link-btn" onClick={() => setCategoryFilter(null)}>Clear filter</button>}</p>
            ) : (
              <div className="product-grid">
                {filteredProducts.map((product) => (
                  <article
                    key={product.id}
                    className="product-card"
                    onClick={() => openProduct(product)}
                    role="button"
                    tabIndex={0}
                    onKeyDown={(e) => e.key === 'Enter' && openProduct(product)}
                  >
                    <div className="product-card__img-wrap">
                      <img
                        src={product.photoUrl || '/logo.jpeg'}
                        alt={product.name}
                        onError={(e) => { e.currentTarget.src = '/logo.jpeg' }}
                      />
                      <span className={`pill pill--${product.availability === 'AVAILABLE_NOW' ? 'green' : 'amber'}`}>
                        {product.availability === 'AVAILABLE_NOW' ? 'Available now' : 'Upcoming harvest'}
                      </span>
                    </div>
                    <div className="product-card__body">
                      <h3>{product.name}</h3>
                      <p className="product-card__desc">{product.description}</p>
                      <div className="product-card__footer">
                        <span className="product-card__loc">📍 {product.farmer?.farmLocation}</span>
                        <strong className="product-card__price">
                          {Number(product.restaurantPrice).toFixed(2)} ₼ / kq
                        </strong>
                      </div>
                    </div>
                  </article>
                ))}
              </div>
            )}
          </section>
        </div>
      )}

      {/* ══════════════════════════════════════════════
          VIEW: PRODUCT DETAIL
      ══════════════════════════════════════════════ */}
      {view === 'product' && selectedProduct && (
        <div className="view-product">
          <button type="button" className="back-btn" onClick={() => setView('marketplace')}>
            ← Back to marketplace
          </button>

          <div className="product-detail">
            <div className="product-detail__gallery">
              <img
                src={selectedProduct.photoUrl || '/logo.jpeg'}
                alt={selectedProduct.name}
                onError={(e) => { e.currentTarget.src = '/logo.jpeg' }}
              />
              <span className={`pill pill--lg pill--${selectedProduct.availability === 'AVAILABLE_NOW' ? 'green' : 'amber'}`}>
                {selectedProduct.availability === 'AVAILABLE_NOW' ? 'Available now' : 'Upcoming harvest'}
              </span>
            </div>

            <div className="product-detail__info">
              <div className="product-detail__header">
                <div>
                  <p className="label">Product detail</p>
                  <h1>{selectedProduct.name}</h1>
                  <p className="product-detail__category">{selectedProduct.category}</p>
                </div>
                <div className="rating-chip">★ {selectedProduct.farmer?.rating?.toFixed(1) ?? '—'}</div>
              </div>

              <p className="product-detail__desc">{selectedProduct.description}</p>

              <div className="specs-grid">
                <div className="spec">
                  <span>Farmer</span>
                  <strong>{selectedProduct.farmer?.fullName}</strong>
                </div>
                <div className="spec">
                  <span>VOEN</span>
                  <strong>{selectedProduct.farmer?.voen}</strong>
                </div>
                <div className="spec">
                  <span>Farm location</span>
                  <strong>{selectedProduct.farmer?.farmLocation}</strong>
                </div>
                <div className="spec">
                  <span>Soil type</span>
                  <strong>{selectedProduct.farmer?.soilInformation || '—'}</strong>
                </div>
                <div className="spec">
                  <span>Farmer price</span>
                  <strong>{Number(selectedProduct.price).toFixed(2)} ₼ / kq</strong>
                </div>
                <div className="spec">
                  <span>Min. order</span>
                  <strong>{selectedProduct.minimumOrderAmount} kg</strong>
                </div>
                {selectedProduct.expectedHarvestDate && (
                  <div className="spec">
                    <span>Expected harvest</span>
                    <strong>{selectedProduct.expectedHarvestDate}</strong>
                  </div>
                )}
              </div>

              {/* Price calculator — visible to everyone */}
              <div className="price-calculator">
                <p className="label">Price calculator</p>
                <div className="qty-row">
                  <button
                    type="button"
                    className="btn btn--outline btn--icon-sq"
                    onClick={() => setQuantity((q) => Math.max(selectedProduct.minimumOrderAmount, q - 1))}
                  >−</button>
                  <input
                    type="number"
                    className="qty-input"
                    min={selectedProduct.minimumOrderAmount}
                    value={quantity}
                    onChange={(e) => setQuantity(Number(e.target.value))}
                  />
                  <button
                    type="button"
                    className="btn btn--outline btn--icon-sq"
                    onClick={() => setQuantity((q) => q + 1)}
                  >+</button>
                  <span className="qty-unit">kg</span>
                </div>

                <Field label="Delivery option">
                  <select
                    className="form-select"
                    value={deliveryChoice}
                    onChange={(e) => setDeliveryChoice(e.target.value)}
                  >
                    <option value="DIRECT_CONTACT">Direct contact with farmer</option>
                    <option value="PARTNER_LOGISTICS">Partner logistics (+fee)</option>
                  </select>
                </Field>

                {pricePreview && (
                  <div className="price-breakdown">
                    <div className="price-row">
                      <span>Farmer price</span>
                      <strong>{Number(pricePreview.farmerUnitPrice).toFixed(2)} ₼ / kq</strong>
                    </div>
                    <div className="price-row">
                      <span>Platform commission (15%)</span>
                      <strong>{Number(pricePreview.commissionUnitPrice).toFixed(2)} ₼ / kq</strong>
                    </div>
                    <div className="price-row">
                      <span>Logistics fee</span>
                      <strong>{Number(pricePreview.logisticsUnitPrice).toFixed(2)} ₼ / kq</strong>
                    </div>
                    <div className="price-row price-row--final">
                      <span>Final unit price</span>
                      <strong>{Number(pricePreview.finalUnitPrice).toFixed(2)} ₼ / kq</strong>
                    </div>
                    <div className="price-row price-row--total">
                      <span>Cəmi ({quantity} kq)</span>
                      <strong>{Number(pricePreview.totalPrice).toFixed(2)} ₼</strong>
                    </div>
                  </div>
                )}

                {session?.role === 'RESTAURANT' ? (
                  <div className="action-col">
                    <div className="action-row">
                      <button
                        type="button"
                        className="btn btn--primary btn--full"
                        onClick={buyNow}
                        disabled={loading || !pricePreview}
                      >
                        {loading ? 'Gözləyin…' : `⚡ İndi al — ${pricePreview ? Number(pricePreview.totalPrice).toFixed(2) : '…'} ₼`}
                      </button>
                    </div>
                    <div className="action-row">
                      <button type="button" className="btn btn--secondary btn--full" onClick={addToCart} disabled={!pricePreview}>
                        🛒 Add to cart
                      </button>
                      <button type="button" className="btn btn--ghost btn--full" onClick={() => setView('cart')}>
                        View cart ({cart.length})
                      </button>
                    </div>
                    <p className="buy-hint">⚡ Buy Now = place order + pay instantly. Farmer gets notified immediately.</p>
                  </div>
                ) : !session ? (
                  <p className="auth-nudge">
                    <button type="button" className="link-btn" onClick={() => setView('auth')}>
                      Login as a restaurant
                    </button>{' '}
                    to place orders.
                  </p>
                ) : null}
              </div>
            </div>
          </div>
        </div>
      )}

      {/* ══════════════════════════════════════════════
          VIEW: AUTH
      ══════════════════════════════════════════════ */}
      {view === 'auth' && !session && (
        <div className="view-auth">
          <div className="auth-card">
            <div className="auth-card__head">
              <h2>Welcome to AgroLink</h2>
              <p className="auth-card__sub">Demo: farmer@agrolink.io / demo123 · restaurant@agrolink.io / demo123</p>
            </div>

            <div className="tab-row">
              <button
                type="button"
                className={`tab-btn${authTab === 'login' ? ' tab-btn--active' : ''}`}
                onClick={() => setAuthTab('login')}
              >Login</button>
              <button
                type="button"
                className={`tab-btn${authTab === 'register' ? ' tab-btn--active' : ''}`}
                onClick={() => setAuthTab('register')}
              >Register</button>
            </div>

            {/* LOGIN */}
            {authTab === 'login' && (
              <form className="auth-form" onSubmit={handleLogin} noValidate>
                <Field label="Email address">
                  <input
                    type="email"
                    className="form-input"
                    value={loginForm.email}
                    onChange={(e) => setLoginForm((f) => ({ ...f, email: e.target.value }))}
                    placeholder="you@example.com"
                    required
                    autoComplete="email"
                  />
                </Field>
                <Field label="Password">
                  <input
                    type="password"
                    className="form-input"
                    value={loginForm.password}
                    onChange={(e) => setLoginForm((f) => ({ ...f, password: e.target.value }))}
                    placeholder="••••••••"
                    required
                    autoComplete="current-password"
                  />
                </Field>
                <button type="submit" className="btn btn--primary btn--full" disabled={loading}>
                  {loading ? 'Logging in…' : 'Login'}
                </button>
              </form>
            )}

            {/* REGISTER */}
            {authTab === 'register' && (
              <>
                <div className="tab-row tab-row--sm">
                  <button
                    type="button"
                    className={`tab-btn${registerRole === 'FARMER' ? ' tab-btn--active' : ''}`}
                    onClick={() => setRegisterRole('FARMER')}
                  >Farmer</button>
                  <button
                    type="button"
                    className={`tab-btn${registerRole === 'RESTAURANT' ? ' tab-btn--active' : ''}`}
                    onClick={() => setRegisterRole('RESTAURANT')}
                  >Restaurant</button>
                </div>

                {registerRole === 'FARMER' ? (
                  <form className="auth-form" onSubmit={handleRegister} noValidate>
                    <div className="form-grid">
                      <Field label="Email">
                        <input type="email" className="form-input" value={farmerForm.email} onChange={(e) => setFarmerForm((f) => ({ ...f, email: e.target.value }))} placeholder="Email" required />
                      </Field>
                      <Field label="Password">
                        <input type="password" className="form-input" value={farmerForm.password} onChange={(e) => setFarmerForm((f) => ({ ...f, password: e.target.value }))} placeholder="Password" required />
                      </Field>
                      <Field label="Phone">
                        <input type="tel" className="form-input" value={farmerForm.phone} onChange={(e) => setFarmerForm((f) => ({ ...f, phone: e.target.value }))} placeholder="+994…" required />
                      </Field>
                      <Field label="VOEN (Tax ID)">
                        <input className="form-input" value={farmerForm.voen} onChange={(e) => setFarmerForm((f) => ({ ...f, voen: e.target.value }))} placeholder="1234567890" required />
                      </Field>
                      <Field label="First name">
                        <input className="form-input" value={farmerForm.name} onChange={(e) => setFarmerForm((f) => ({ ...f, name: e.target.value }))} placeholder="Əli" required />
                      </Field>
                      <Field label="Last name">
                        <input className="form-input" value={farmerForm.surname} onChange={(e) => setFarmerForm((f) => ({ ...f, surname: e.target.value }))} placeholder="Həsənov" required />
                      </Field>
                      <Field label="Farm location">
                        <input className="form-input" value={farmerForm.farmLocation} onChange={(e) => setFarmerForm((f) => ({ ...f, farmLocation: e.target.value }))} placeholder="Göygöl, Azerbaijan" required />
                      </Field>
                      <Field label="Soil information">
                        <input className="form-input" value={farmerForm.soilInformation} onChange={(e) => setFarmerForm((f) => ({ ...f, soilInformation: e.target.value }))} placeholder="Chernozem, pH 6.5" required />
                      </Field>
                    </div>
                    <Field label="Certificates (optional)">
                      <textarea className="form-textarea" value={farmerForm.certificates} onChange={(e) => setFarmerForm((f) => ({ ...f, certificates: e.target.value }))} placeholder="GlobalG.A.P, organic cert…" />
                    </Field>
                    <button type="submit" className="btn btn--primary btn--full" disabled={loading}>
                      {loading ? 'Creating account…' : 'Create farmer account'}
                    </button>
                  </form>
                ) : (
                  <form className="auth-form" onSubmit={handleRegister} noValidate>
                    <div className="form-grid">
                      <Field label="Email">
                        <input type="email" className="form-input" value={restaurantForm.email} onChange={(e) => setRestaurantForm((f) => ({ ...f, email: e.target.value }))} placeholder="Email" required />
                      </Field>
                      <Field label="Password">
                        <input type="password" className="form-input" value={restaurantForm.password} onChange={(e) => setRestaurantForm((f) => ({ ...f, password: e.target.value }))} placeholder="Password" required />
                      </Field>
                      <Field label="Phone">
                        <input type="tel" className="form-input" value={restaurantForm.phone} onChange={(e) => setRestaurantForm((f) => ({ ...f, phone: e.target.value }))} placeholder="+994…" required />
                      </Field>
                      <Field label="Business name">
                        <input className="form-input" value={restaurantForm.businessName} onChange={(e) => setRestaurantForm((f) => ({ ...f, businessName: e.target.value }))} placeholder="Çinar Restaurant" required />
                      </Field>
                      <Field label="Contact person">
                        <input className="form-input" value={restaurantForm.contactName} onChange={(e) => setRestaurantForm((f) => ({ ...f, contactName: e.target.value }))} placeholder="Full name" required />
                      </Field>
                      <Field label="Location">
                        <input className="form-input" value={restaurantForm.location} onChange={(e) => setRestaurantForm((f) => ({ ...f, location: e.target.value }))} placeholder="Baku, Azerbaijan" required />
                      </Field>
                    </div>
                    <button type="submit" className="btn btn--primary btn--full" disabled={loading}>
                      {loading ? 'Creating account…' : 'Create restaurant account'}
                    </button>
                  </form>
                )}
              </>
            )}
          </div>
        </div>
      )}

      {/* ══════════════════════════════════════════════
          VIEW: CART
      ══════════════════════════════════════════════ */}
      {view === 'cart' && session?.role === 'RESTAURANT' && (
        <div className="view-dashboard">
          <button type="button" className="back-btn" onClick={() => setView('marketplace')}>
            ← Back to marketplace
          </button>
          <div className="dash-section">
            <div className="section-head">
              <h2>Cart</h2>
              <span className="count">{cart.length} items</span>
            </div>
            {cart.length === 0 ? (
              <p className="empty-msg">
                Your cart is empty.{' '}
                <button type="button" className="link-btn" onClick={() => setView('marketplace')}>Browse products</button>
              </p>
            ) : (
              <>
                <div className="data-table">
                  <div className="data-table__head">
                    <span>Product</span>
                    <span>Qty</span>
                    <span>Delivery</span>
                    <span>Total</span>
                    <span></span>
                  </div>
                  {cart.map((item) => (
                    <div className="data-table__row" key={item.id}>
                      <span>{item.productName}</span>
                      <span>{item.quantity} kg</span>
                      <span>{item.deliveryChoice === 'PARTNER_LOGISTICS' ? 'Partner logistics' : 'Direct contact'}</span>
                      <strong>{item.totalPrice.toFixed(2)} ₼</strong>
                      <button
                        type="button"
                        className="btn btn--ghost btn--sm"
                        onClick={() => setCart((c) => c.filter((i) => i.id !== item.id))}
                      >Remove</button>
                    </div>
                  ))}
                </div>
                <div className="cart-summary">
                  <strong className="cart-total">Cəmi: {cartTotal.toFixed(2)} ₼</strong>
                  <button type="button" className="btn btn--primary" onClick={checkout} disabled={loading}>
                    {loading ? 'Placing orders…' : 'Place all orders →'}
                  </button>
                </div>
              </>
            )}
          </div>
        </div>
      )}

      {/* ══════════════════════════════════════════════
          VIEW: DASHBOARD
      ══════════════════════════════════════════════ */}
      {view === 'dashboard' && session && (
        <div className="view-dashboard">
          <div className="dash-header">
            <div>
              <p className="label">{session.role === 'FARMER' ? 'Farmer dashboard' : 'Restaurant dashboard'}</p>
              <h2>
                {session.fullName}{' '}
                <span className={`role-badge role-badge--${session.role.toLowerCase()}`}>
                  {session.role === 'FARMER' ? '🌾 Farmer' : '🍽️ Restaurant'}
                </span>
              </h2>
            </div>
            <button type="button" className="btn btn--ghost" onClick={() => loadRoleData()}>↻ Refresh</button>
          </div>

          {/* FARMER: create listing + whatsapp bot */}
          {session.role === 'FARMER' && (
            <>
              <div className="dash-section">
                <div className="section-head">
                  <h2>Create new listing</h2>
                  <button type="button" className="btn btn--secondary btn--sm" onClick={openChat}>
                    💬 Use AI bot instead
                  </button>
                </div>
                <form className="auth-form" onSubmit={handleCreateListing} noValidate>
                  <div className="form-grid">
                    <Field label="Product name">
                      <input className="form-input" value={productForm.name} onChange={(e) => setProductForm((f) => ({ ...f, name: e.target.value }))} placeholder="Tomatoes" required />
                    </Field>
                    <Field label="Category">
                      <input className="form-input" value={productForm.category} onChange={(e) => setProductForm((f) => ({ ...f, category: e.target.value }))} placeholder="Vegetables" required />
                    </Field>
                    <Field label="Availability">
                      <select className="form-select" value={productForm.availability} onChange={(e) => setProductForm((f) => ({ ...f, availability: e.target.value }))}>
                        <option value="AVAILABLE_NOW">Available now</option>
                        <option value="UPCOMING_HARVEST">Upcoming harvest</option>
                      </select>
                    </Field>
                    <Field label="Stock quantity (kg)">
                      <input type="number" min="1" className="form-input" value={productForm.quantity} onChange={(e) => setProductForm((f) => ({ ...f, quantity: Number(e.target.value) }))} required />
                    </Field>
                    <Field label="Minimum order (kg)">
                      <input type="number" min="1" className="form-input" value={productForm.minimumOrderAmount} onChange={(e) => setProductForm((f) => ({ ...f, minimumOrderAmount: Number(e.target.value) }))} required />
                    </Field>
                    <Field label="Farm price ($ / kg)">
                      <input type="number" min="0.01" step="0.01" className="form-input" value={productForm.price} onChange={(e) => setProductForm((f) => ({ ...f, price: Number(e.target.value) }))} required />
                    </Field>
                    <Field label="Photo URL (optional)">
                      <input className="form-input" value={productForm.photoUrl} onChange={(e) => setProductForm((f) => ({ ...f, photoUrl: e.target.value }))} placeholder="https://…" />
                    </Field>
                    <Field label="Expected harvest date">
                      <input type="date" className="form-input" value={productForm.expectedHarvestDate} onChange={(e) => setProductForm((f) => ({ ...f, expectedHarvestDate: e.target.value }))} />
                    </Field>
                  </div>
                  <Field label="Description">
                    <textarea className="form-textarea" value={productForm.description} onChange={(e) => setProductForm((f) => ({ ...f, description: e.target.value }))} placeholder="Describe your product, growing methods, certifications…" required />
                  </Field>
                  <button type="submit" className="btn btn--primary" disabled={loading}>
                    {loading ? 'Publishing…' : 'Publish listing'}
                  </button>
                </form>
              </div>

              <div className="dash-section">
                <div className="section-head">
                  <div>
                    <h2>💬 Elan Botu</h2>
                    <p className="muted">
                      Chatbot ilə məhsulunuzu natural dillə əlavə edin.{' '}
                      <button type="button" className="link-btn" onClick={openChat}>Botu aç →</button>
                    </p>
                  </div>
                </div>
              </div>
            </>
          )}

          {/* RESTAURANT: AI bot shortcut */}
          {session.role === 'RESTAURANT' && (
            <div className="dash-section dash-section--highlight">
              <div className="section-head">
                <div>
                  <h2>🍽️ Sifariş Botu</h2>
                  <p className="muted">
                    AI ilə məhsul tapın, qiymət öyrənin və sifariş verin — natural dillə.
                  </p>
                </div>
                <button type="button" className="btn btn--primary" onClick={openChat}>
                  💬 Botu aç →
                </button>
              </div>
            </div>
          )}

          {/* ORDERS */}
          <div className="dash-section">
            <div className="section-head">
              <h2>{session.role === 'RESTAURANT' ? 'My orders' : 'Incoming orders'}</h2>
              <span className="count">{orders.length} orders</span>
            </div>
            {orders.length === 0 ? (
              <p className="empty-msg">No orders yet.</p>
            ) : (
              <div className="data-table">
                <div className="data-table__head">
                  <span>#</span>
                  <span>Product</span>
                  <span>Qty</span>
                  <span>Delivery</span>
                  <span>Status</span>
                  <span>Total</span>
                  <span>Actions</span>
                </div>
                {orders.map((order) => (
                  <div className={`data-table__row${selectedOrder?.orderId === order.orderId ? ' data-table__row--selected' : ''}`} key={order.orderId}>
                    <span className="muted">#{order.orderId}</span>
                    <span>{order.productName}</span>
                    <span>{order.quantity} kg</span>
                    <span className="muted">{order.deliveryChoice === 'PARTNER_LOGISTICS' ? 'Partner' : 'Direct'}</span>
                    <span>
                      <span className={`status-chip status-chip--${order.status.toLowerCase()}`}>
                        {order.status.replace(/_/g, ' ')}
                      </span>
                    </span>
                    <strong>{Number(order.totalPrice).toFixed(2)} ₼</strong>
                    <span className="order-actions">
                      <button
                        type="button"
                        className="btn btn--ghost btn--sm"
                        onClick={() => setSelectedOrder(selectedOrder?.orderId === order.orderId ? null : order)}
                      >
                        {selectedOrder?.orderId === order.orderId ? 'Close' : 'Inspect'}
                      </button>
                      {session.role === 'RESTAURANT' && order.status === 'PENDING_PAYMENT' && (
                        <button type="button" className="btn btn--primary btn--sm" onClick={() => payOrder(order.orderId)} disabled={loading}>
                          Pay
                        </button>
                      )}
                      {session.role === 'FARMER' && order.status === 'PAID' && (
                        <button type="button" className="btn btn--secondary btn--sm" onClick={() => markReady(order.orderId)} disabled={loading}>
                          Mark Ready
                        </button>
                      )}
                      {session.role === 'FARMER' && order.status === 'READY_FOR_PICKUP' && (
                        <button type="button" className="btn btn--secondary btn--sm" onClick={() => markInDelivery(order.orderId)} disabled={loading}>
                          In Delivery
                        </button>
                      )}
                      {session.role === 'FARMER' && order.status === 'IN_DELIVERY' && (
                        <button type="button" className="btn btn--primary btn--sm" onClick={() => markDelivered(order.orderId)} disabled={loading}>
                          ✓ Delivered
                        </button>
                      )}
                      {order.status === 'DELIVERED' && <span className="muted">✅ Complete</span>}
                    </span>
                  </div>
                ))}
              </div>
            )}

            {/* Order inspection panel */}
            {selectedOrder && (
              <div className="order-inspect-panel">
                <div className="inspect-panel__head">
                  <h3>Order #{selectedOrder.orderId} — {selectedOrder.productName}</h3>
                  <button type="button" className="btn btn--icon" onClick={() => setSelectedOrder(null)}>✕</button>
                </div>
                <div className="inspect-grid">
                  <div className="inspect-field"><span>Product</span><strong>{selectedOrder.productName}</strong></div>
                  <div className="inspect-field"><span>Quantity</span><strong>{selectedOrder.quantity} kg</strong></div>
                  <div className="inspect-field"><span>Vahid qiymət</span><strong>{Number(selectedOrder.finalUnitPrice).toFixed(2)} ₼ / kq</strong></div>
                  <div className="inspect-field"><span>Cəmi qiymət</span><strong>{Number(selectedOrder.totalPrice).toFixed(2)} ₼</strong></div>
                  <div className="inspect-field"><span>Delivery</span><strong>{selectedOrder.deliveryChoice === 'PARTNER_LOGISTICS' ? 'Partner logistics' : 'Direct contact'}</strong></div>
                  <div className="inspect-field"><span>Farmer phone</span><strong>{selectedOrder.farmerPhone}</strong></div>
                  <div className="inspect-field inspect-field--wide">
                    <span>Status</span>
                    <span className={`status-chip status-chip--${selectedOrder.status.toLowerCase()}`}>{selectedOrder.status.replace(/_/g, ' ')}</span>
                  </div>
                </div>

                {/* Order status timeline */}
                <div className="status-timeline">
                  {['PENDING_PAYMENT', 'PAID', 'READY_FOR_PICKUP', 'IN_DELIVERY', 'DELIVERED'].map((s) => {
                    const statusOrder = ['PENDING_PAYMENT','PAID','READY_FOR_PICKUP','IN_DELIVERY','DELIVERED']
                    const currentIdx = statusOrder.indexOf(selectedOrder.status)
                    const thisIdx = statusOrder.indexOf(s)
                    return (
                      <div key={s} className={`timeline-step${thisIdx <= currentIdx ? ' timeline-step--done' : ''}${thisIdx === currentIdx ? ' timeline-step--current' : ''}`}>
                        <div className="timeline-dot" />
                        <span>{s.replace(/_/g, ' ')}</span>
                      </div>
                    )
                  })}
                </div>

                {/* Finish order actions */}
                <div className="inspect-actions">
                  {session.role === 'RESTAURANT' && selectedOrder.status === 'PENDING_PAYMENT' && (
                    <button type="button" className="btn btn--primary" onClick={() => payOrder(selectedOrder.orderId)} disabled={loading}>
                      💳 Ödə — {Number(selectedOrder.totalPrice).toFixed(2)} ₼
                    </button>
                  )}
                  {session.role === 'FARMER' && selectedOrder.status === 'PAID' && (
                    <button type="button" className="btn btn--secondary" onClick={() => markReady(selectedOrder.orderId)} disabled={loading}>
                      📦 Mark Ready for Pickup
                    </button>
                  )}
                  {session.role === 'FARMER' && selectedOrder.status === 'READY_FOR_PICKUP' && (
                    <button type="button" className="btn btn--secondary" onClick={() => markInDelivery(selectedOrder.orderId)} disabled={loading}>
                      🚚 Mark In Delivery
                    </button>
                  )}
                  {session.role === 'FARMER' && selectedOrder.status === 'IN_DELIVERY' && (
                    <button type="button" className="btn btn--primary" onClick={() => markDelivered(selectedOrder.orderId)} disabled={loading}>
                      ✅ Finish — Mark as Delivered
                    </button>
                  )}
                  {selectedOrder.status === 'DELIVERED' && (
                    <p className="inspect-complete">✅ Order complete. Thank you!</p>
                  )}
                  {session.role === 'RESTAURANT' && selectedOrder.status !== 'PENDING_PAYMENT' && selectedOrder.status !== 'DELIVERED' && (
                    <p className="muted inspect-waiting">Waiting for farmer to fulfill order…</p>
                  )}
                </div>
              </div>
            )}
          </div>

          {/* NOTIFICATIONS */}
          <div className="dash-section">
            <div className="section-head">
              <h2>Notifications</h2>
              <span className="count">{notifications.length}</span>
            </div>
            {notifications.length === 0 ? (
              <p className="empty-msg">No notifications yet.</p>
            ) : (
              <div className="notif-list">
                {notifications.map((n) => (
                  <div className="notif-card" key={n.id}>
                    <span className="notif-channel">{n.channel}</span>
                    <p>{n.message}</p>
                    <time className="muted">{new Date(n.createdAt).toLocaleString()}</time>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {/* Redirect unauthenticated users who land on protected views */}
      {view === 'dashboard' && !session && (
        <div className="view-auth">
          <div className="auth-card">
            <h2>Please log in first</h2>
            <button type="button" className="btn btn--primary btn--full" onClick={() => setView('auth')}>
              Go to login →
            </button>
          </div>
        </div>
      )}

      {/* ══════════════════════════════════════════════
          VIEW: CHAT BOT
      ══════════════════════════════════════════════ */}
      {view === 'chat' && session && (
        <div className="view-chat">
          <div className="chat-card">
            <div className="chat-card__head">
              <div>
                <p className="label">AI Assistant</p>
                <h2>
                  {session.role === 'FARMER'
                    ? '🌾 Elan Botu — yeni məhsul əlavə et'
                    : '🍽️ Sifariş Botu — məhsul tap və sifariş ver'}
                </h2>
                <p className="muted">
                  {session.role === 'FARMER'
                    ? 'Chatbot sizi addım-addım yeni listing yaratmaqda kömək edir.'
                    : 'Axtardığınız məhsulu yazın — bot tapacaq, qiymət göstərəcək, sifariş verəcək.'}
                </p>
              </div>
              <button
                type="button"
                className="btn btn--ghost btn--sm"
                onClick={async () => {
                  setChatMessages([])
                  setChatLoading(true)
                  try {
                    const data = await api('/chatbot/message', { method: 'POST', body: { message: 'yenidən başla' } }, session.token)
                    setChatMessages([{ role: 'bot', content: data.reply }])
                  } catch (e) {
                    setChatMessages([{ role: 'bot', content: '👋 Yenidən başladıq!' }])
                  } finally {
                    setChatLoading(false)
                  }
                }}
              >↺ Yenidən başla</button>
            </div>

            <div className="chat-messages">
              {chatMessages.length === 0 && (
                <div className="chat-empty">
                  <p>Bot ilə söhbəti başlatmaq üçün aşağıya yazın.</p>
                </div>
              )}
              {chatMessages.map((msg, i) => (
                <div key={i} className={`chat-bubble chat-bubble--${msg.role}`}>
                  <div className="chat-bubble__inner">
                    <MarkdownText text={msg.content} />
                  </div>
                </div>
              ))}
              {chatLoading && (
                <div className="chat-bubble chat-bubble--bot">
                  <div className="chat-bubble__inner chat-typing">
                    <span /><span /><span />
                  </div>
                </div>
              )}
              <div ref={chatEndRef} />
            </div>

            <form className="chat-input-row" onSubmit={sendChat}>
              <input
                className="chat-input"
                value={chatInput}
                onChange={(e) => setChatInput(e.target.value)}
                placeholder={session.role === 'FARMER' ? 'Məhsulun adını yazın…' : 'Nə axtarırsınız?…'}
                disabled={chatLoading}
                autoFocus
              />
              <button type="submit" className="btn btn--primary" disabled={chatLoading || !chatInput.trim()}>
                {chatLoading ? '…' : 'Göndər'}
              </button>
            </form>
          </div>
        </div>
      )}

      {view === 'chat' && !session && (
        <div className="view-auth">
          <div className="auth-card">
            <h2>Chatbotdan istifadə üçün daxil olun</h2>
            <button type="button" className="btn btn--primary btn--full" onClick={() => setView('auth')}>
              Login →
            </button>
          </div>
        </div>
      )}

      {/* Redirect unauthenticated users who land on protected views */}
      {view === 'dashboard' && !session && (
        <div className="view-auth">
          <div className="auth-card">
            <h2>Please log in first</h2>
            <button type="button" className="btn btn--primary btn--full" onClick={() => setView('auth')}>
              Go to login →
            </button>
          </div>
        </div>
      )}

      <footer className="site-footer">
        <p>AgroLink — Farm to restaurant marketplace · Azerbaijan · 2026</p>
      </footer>
    </div>
  )
}

export default App
