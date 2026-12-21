/* =========================================================
   Homepage interactions and live product catalog.
   Product cards are loaded from GET /api/products.
   ========================================================= */
(function forwardVnpayCallbackIfPresent() {
    const qs = new URLSearchParams(window.location.search);
    if (qs.has('vnp_SecureHash') || qs.has('vnp_ResponseCode')) {
        window.location.replace('payment-result.html' + window.location.search);
    }
})();

/* ---------- hero slider ---------- */
const slider = document.querySelector('.slider');
const track = document.querySelector('.slide-track');
const dotsBox = document.querySelector('.dots');
const total = track ? track.children.length : 0;

if (slider && track && dotsBox && total > 0) {
    for (let i = 0; i < total; i++) {
        const dot = document.createElement('button');
        dot.type = 'button';
        dot.className = 'dot';
        dot.setAttribute('aria-label', `Go to slide ${i + 1}`);
        dot.addEventListener('click', () => { goTo(i); restartAuto(); });
        dotsBox.appendChild(dot);
    }
    const dots = dotsBox.querySelectorAll('.dot');
    track.appendChild(track.children[0].cloneNode(true));

    let index = 0;
    let timer;

    function updateDots() {
        dots.forEach(dot => dot.classList.remove('active'));
        if (dots[index % total]) dots[index % total].classList.add('active');
    }
    function goTo(nextIndex) {
        track.style.transition = 'transform 2.0s ease';
        index = nextIndex;
        track.style.transform = `translateX(-${index * 100}%)`;
        updateDots();
    }
    function next() {
        if (index < total) goTo(index + 1);
    }
    function prev() {
        if (index === 0) {
            track.style.transition = 'none';
            index = total;
            track.style.transform = `translateX(-${index * 100}%)`;
            track.offsetWidth;
        }
        goTo(index - 1);
    }
    track.addEventListener('transitionend', event => {
        if (event.target === track && index === total) {
            track.style.transition = 'none';
            index = 0;
            track.style.transform = 'translateX(0)';
            updateDots();
        }
    });
    function startAuto() { stopAuto(); timer = setInterval(next, 10000); }
    function stopAuto() { clearInterval(timer); }
    function restartAuto() { startAuto(); }

    const nextButton = document.querySelector('.next');
    const prevButton = document.querySelector('.prev');
    if (nextButton) nextButton.addEventListener('click', () => { next(); restartAuto(); });
    if (prevButton) prevButton.addEventListener('click', () => { prev(); restartAuto(); });
    slider.addEventListener('mouseenter', stopAuto);
    slider.addEventListener('mouseleave', startAuto);
    updateDots();
    startAuto();
}

/* ---------- product page links ---------- */
const slug = value => String(value || '').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/(^-|-$)/g, '');

function productUrl(item) {
    const id = String(item.id || slug(item.name));
    const isBackendProduct = /^\d+$/.test(id);
    const isKnownDemoProduct = typeof PRODUCTS !== 'undefined' &&
        Object.prototype.hasOwnProperty.call(PRODUCTS, id);

    // Do not route promotional placeholders to a made-up product page.
    // Unknown static names lead to the actual backend-powered catalog instead.
    if (!isBackendProduct && !isKnownDemoProduct) return 'site.html#featured';

    const query = new URLSearchParams({ id, name: item.name || 'Product' });
    ['price', 'rating', 'img'].forEach(key => {
        if (item[key] != null && item[key] !== '') query.set(key, item[key]);
    });
    return 'products/products.html?' + query.toString();
}

/* =========================================================
   PRODUCT CARDS - live backend data only.
   ========================================================= */
const PRICE_SPLIT = 500000;
const productGrid = document.querySelector('.product-grid');
const money = value => new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 }).format(Number(value) || 0);
const esc = value => String(value ?? '').replace(/[&<>"']/g, char => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
}[char]));

function averageRating(product) {
    const ratings = Array.isArray(product.ratings) ? product.ratings : [];
    if (!ratings.length) return 0;
    return ratings.reduce((sum, rating) => sum + (Number(rating.rating) || 0), 0) / ratings.length;
}

function imageFromBackend(url, product) {
    if (typeof resolveProductImage === 'function') {
        return resolveProductImage(url, product && product.title, product && product.brand);
    }
    if (!url) return 'product_images/default-card.webp';
    if (/^(https?:|data:|\/)/i.test(url)) return url;
    return url.startsWith('product_images/') ? url : 'product_images/' + url;
}

function skuPriceBounds(product) {
    const basePrice = Number(product.price) || 0;
    const baseDisc = Number(product.discountedPrice) > 0 ? Number(product.discountedPrice) : basePrice;
    const skus = Array.isArray(product.skus) ? product.skus : [];
    const availableSkus = skus.filter(sku => Number(sku.quantity) > 0);
    const pool = availableSkus.length ? availableSkus : skus;

    if (!pool.length) {
        return {
            minPrice: baseDisc,
            maxPrice: baseDisc,
            minBase: basePrice || baseDisc,
            maxBase: basePrice || baseDisc
        };
    }

    const discPrices = pool.map(sku => Number(sku.discountedPrice) > 0 ? Number(sku.discountedPrice) : (Number(sku.price) || baseDisc));
    const basePrices = pool.map(sku => Number(sku.price) > 0 ? Number(sku.price) : (Number(sku.discountedPrice) || basePrice));
    return {
        minPrice: Math.min(...discPrices),
        maxPrice: Math.max(...discPrices),
        minBase: Math.min(...basePrices),
        maxBase: Math.max(...basePrices)
    };
}

function priceRangeText(product) {
    const { minPrice, maxPrice } = skuPriceBounds(product);
    return minPrice === maxPrice ? money(minPrice) : `${money(minPrice)} ~ ${money(maxPrice)}`;
}

function fromBackend(product) {
    if (!product || product.id == null) throw new Error('The backend returned a product without an ID.');
    const bounds = skuPriceBounds(product);
    const category = product.category && product.category.name
        ? String(product.category.name)
        : '';
    const parentCategory = product.category && product.category.parentCategory
        ? String(product.category.parentCategory.name || '')
        : '';
    return {
        id: product.id,
        name: product.title || 'Untitled product',
        price: Number.isFinite(bounds.minPrice) ? bounds.minPrice : 0,
        maxPrice: Number.isFinite(bounds.maxPrice) ? bounds.maxPrice : 0,
        priceText: priceRangeText(product),
        rating: averageRating(product),
        img: imageFromBackend(product.imageUrl, product),
        category,
        parentCategory
    };
}

let allCatalogRaw = [];
let allProducts = [];
let activeFilter = 'suggested';
let searchText = '';

let catalogPromise = null;
function fetchCatalog(force = false) {
    if (!catalogPromise || force) {
        catalogPromise = apiFetch('/api/products?pageNumber=0&pageSize=100')
            .then(page => {
                if (!page || !Array.isArray(page.content)) {
                    throw new Error('Unexpected response from /api/products. Expected a paginated response with a content array.');
                }
                allCatalogRaw = page.content;
                return page.content;
            })
            .catch(err => {
                catalogPromise = null;
                throw err;
            });
    }
    return catalogPromise;
}

if (productGrid) {
    const notice = document.createElement('p');
    notice.style.cssText = 'text-align:center; margin-bottom:16px; font-size:14px;';
    productGrid.before(notice);

    function renderProducts(list) {
        productGrid.innerHTML = list.map(product => `
            <a href="${esc(productUrl(product))}" class="product-card">
                <img src="${esc(product.img)}" alt="${esc(product.name)}" onerror="this.onerror=null;this.src='product_images/default-card.webp'">
                <div class="product-info">
                    <h4>${esc(product.name)}</h4>
                    <p class="price">${esc(product.priceText || money(product.price))}</p>
                    <div class="stars" style="--rating: ${Number(product.rating) || 0}">★★★★★</div>
                </div>
            </a>
        `).join('');
    }

    async function loadProducts(force = false) {
        productGrid.innerHTML = '<p class="no-results">Loading products...</p>';
        notice.textContent = '';

        try {
            const rawProducts = await fetchCatalog(force);
            allProducts = rawProducts.map(fromBackend);
        } catch (error) {
            console.error('Could not load products from the backend:', error);
            allProducts = [];
            notice.style.color = '#ff7a6b';
            notice.innerHTML = `${esc(error.message)} <button type="button" class="retry-products">Retry</button>`;
            const retry = notice.querySelector('.retry-products');
            if (retry) retry.addEventListener('click', () => loadProducts(true));
        }
        showProducts();
    }

    function showProducts() {
        let list = searchText
            ? allProducts.filter(product => String(product.name).toLowerCase().includes(searchText))
            : allProducts.filter(product =>
                product.category !== 'Vouchers'
                && product.parentCategory !== 'Digital Services');

        if (activeFilter === 'under') {
            list = list.filter(product => product.price < PRICE_SPLIT);
        } else if (activeFilter === 'above') {
            list = list.filter(product => (product.maxPrice || product.price) >= PRICE_SPLIT);
        } else if (activeFilter === 'low') {
            list = [...list].sort((a, b) => a.price - b.price);
        } else if (activeFilter === 'top') {
            list = list.filter(product => product.rating >= 4).sort((a, b) => b.rating - a.rating);
        }

        if (!list.length) {
            productGrid.innerHTML = '<p class="no-results">No cards found.</p>';
            return;
        }
        renderProducts(list);
    }

    const sortSelect = document.getElementById('sort-select');
    if (sortSelect) sortSelect.addEventListener('change', event => {
        activeFilter = event.target.value;
        showProducts();
    });

    const searchInput = document.querySelector('.search-box input');
    const initialQuery = new URLSearchParams(window.location.search).get('q');
    if (initialQuery) {
        searchText = initialQuery.toLowerCase().trim();
        if (searchInput) searchInput.value = initialQuery;
    }
    if (searchInput) searchInput.addEventListener('input', event => {
        searchText = event.target.value.toLowerCase().trim();
        showProducts();
    });

    loadProducts();
}

/* ---------- deal countdown ---------- */
function endOfWeek() {
    const date = new Date();
    date.setHours(23, 59, 59, 0);
    date.setDate(date.getDate() + (7 - date.getDay()) % 7);
    return date;
}

function tickCountdown() {
    const days = document.getElementById('cd-days');
    const hours = document.getElementById('cd-hours');
    const minutes = document.getElementById('cd-mins');
    const seconds = document.getElementById('cd-secs');
    if (!days || !hours || !minutes || !seconds) return;

    const diff = Math.max(0, endOfWeek() - new Date());
    const pad = value => String(value).padStart(2, '0');
    days.textContent = pad(Math.floor(diff / 86400000));
    hours.textContent = pad(Math.floor(diff / 3600000) % 24);
    minutes.textContent = pad(Math.floor(diff / 60000) % 60);
    seconds.textContent = pad(Math.floor(diff / 1000) % 60);
}
tickCountdown();
setInterval(tickCountdown, 1000);

async function loadLimitedTimeOffers() {
    const grid = document.querySelector('.deal-grid');
    if (!grid) return;

    try {
        const products = await fetchCatalog();
        if (!products.length) return;

        const shuffled = [...products];
        for (let i = shuffled.length - 1; i > 0; i--) {
            const randomIndex = Math.floor(Math.random() * (i + 1));
            [shuffled[i], shuffled[randomIndex]] = [shuffled[randomIndex], shuffled[i]];
        }

        const offers = shuffled.slice(0, 3).map(product => {
            const bounds = skuPriceBounds(product);
            const discountPercent = bounds.minBase > bounds.minPrice
                ? Math.round((1 - bounds.minPrice / bounds.minBase) * 100)
                : 0;
            const oldText = bounds.minBase === bounds.maxBase
                ? money(bounds.minBase)
                : `${money(bounds.minBase)} ~ ${money(bounds.maxBase)}`;
            const newText = priceRangeText(product);
            return { product, oldText, newText, discountPercent };
        });

        grid.innerHTML = offers.map(({ product, oldText, newText, discountPercent }) => `
            <a href="products/products.html?id=${encodeURIComponent(product.id)}&name=${encodeURIComponent(product.title)}"
               class="deal-card">
                ${discountPercent > 0 ? `<span class="deal-badge">-${discountPercent}%</span>` : ''}
                <img src="${esc(imageFromBackend(product.imageUrl, product))}" alt="${esc(product.title)}"
                     onerror="this.onerror=null;this.src='product_images/default-card.webp'">
                <div class="deal-info">
                    <h4>${esc(product.title)}</h4>
                    <p>${discountPercent > 0 ? `<span class="old">${esc(oldText)}</span> ` : ''}<span class="new">${esc(newText)}</span></p>
                </div>
            </a>
        `).join('');
    } catch (error) {
        console.warn('Could not load limited-time offers:', error.message);
    }
}
loadLimitedTimeOffers();

async function loadVoucherProducts() {
    const voucherGrid = document.querySelector('.voucher-grid');
    if (!voucherGrid) return;

    try {
        const products = await fetchCatalog();
        const categoryNames = {
            'Food & Drink': ['Starbucks Voucher', 'KFC Voucher', 'Highlands Coffee Voucher'],
            'Travel': ['Grab Voucher', 'Agoda Voucher', 'Traveloka Voucher'],
            'Entertainment': ['CGV Cinema Voucher', 'Lotte Cinema Voucher', 'Karaoke Voucher']
        };

        const rendered = Object.entries(categoryNames).map(([categoryName, names]) => {
            const items = names.map(name => products.find(product =>
                String(product.title).toLowerCase() === name.toLowerCase())).filter(Boolean);
            return { categoryName, items };
        });

        if (!rendered.some(group => group.items.length > 0)) return;

        voucherGrid.innerHTML = rendered.map(({ categoryName, items }) => `
            <div class="voucher-panel">
                <div class="panel-head">
                    <h3>${esc(categoryName)}</h3>
                    <a href="#vouchers" class="view-more">View more</a>
                </div>
                ${items.map(product => `
                    <a href="products/products.html?id=${encodeURIComponent(product.id)}&name=${encodeURIComponent(product.title)}"
                       class="voucher-item" style="text-decoration:none;color:inherit">
                        <img src="${esc(imageFromBackend(product.imageUrl, product))}" alt="${esc(product.title)}"
                             onerror="this.onerror=null;this.src='product_images/default-card.webp'">
                        <div class="info">
                            <h4>${esc(product.title)}</h4>
                            <p class="price">${esc(priceRangeText(product))}</p>
                            <div class="stars" style="--rating: ${Number(averageRating(product)) || 5}">★★★★★</div>
                        </div>
                    </a>
                `).join('')}
            </div>
        `).join('');
    } catch (error) {
        console.warn('Could not load vouchers:', error.message);
    }
}
loadVoucherProducts();

/* ---------- other-services carousel ---------- */
(function initServicesCarousel() {
    const servicesTrack = document.querySelector('.services-track');
    if (!servicesTrack) return;

    async function loadServices() {
        try {
            const products = await fetchCatalog();
            const names = [
                'Netflix Gift Card', 'Spotify Premium Card', 'Disney+ Gift Card',
                'Amazon Gift Card', 'Google Play Gift Card', 'Apple Gift Card',
                'Discord Nitro', 'Telegram Premium', 'Twitch Gift Card',
                'Microsoft 365', 'Adobe Creative Cloud', 'NordVPN Subscription'
            ];
            const matching = names.map(name => products.find(product =>
                String(product.title).toLowerCase() === name.toLowerCase()));
            const items = matching.filter(Boolean);

            const groups = [
                { title: 'Streaming', items: items.filter(product => ['Netflix Gift Card', 'Spotify Premium Card', 'Disney+ Gift Card'].includes(product.title)) },
                { title: 'Shopping', items: items.filter(product => ['Amazon Gift Card', 'Google Play Gift Card', 'Apple Gift Card'].includes(product.title)) },
                { title: 'Chat & Social', items: items.filter(product => ['Discord Nitro', 'Telegram Premium', 'Twitch Gift Card'].includes(product.title)) },
                { title: 'Software', items: items.filter(product => ['Microsoft 365', 'Adobe Creative Cloud', 'NordVPN Subscription'].includes(product.title)) }
            ];

            servicesTrack.innerHTML = groups.map(group => `
                <div class="svc-panel">
                    <div class="svc-panel-head">
                        <h3>${esc(group.title)}</h3>
                        <a href="#services" class="svc-more">View more</a>
                    </div>
                    ${group.items.map(product => `
                        <a href="products/products.html?id=${encodeURIComponent(product.id)}&name=${encodeURIComponent(product.title)}" class="svc-row">
                            <img src="${esc(imageFromBackend(product.imageUrl, product))}" alt="${esc(product.title)}"
                                 onerror="this.onerror=null;this.src='product_images/default-card.webp'">
                            <div class="svc-info">
                                <h4>${esc(product.title)}</h4>
                                <p class="svc-price">${esc(priceRangeText(product))}</p>
                                <div class="stars" style="--rating: ${Number(averageRating(product)) || 5}">★★★★★</div>
                            </div>
                        </a>
                    `).join('')}
                </div>
            `).join('');
        } catch (error) {
            console.warn('Could not load other services:', error.message);
        }
    }
    loadServices();

    function slide(direction) {
        const atEnd = servicesTrack.scrollLeft + servicesTrack.clientWidth >= servicesTrack.scrollWidth - 5;
        const atStart = servicesTrack.scrollLeft <= 5;
        if (direction > 0 && atEnd) return servicesTrack.scrollTo({ left: 0, behavior: 'smooth' });
        if (direction < 0 && atStart) return servicesTrack.scrollTo({ left: servicesTrack.scrollWidth, behavior: 'smooth' });
        servicesTrack.scrollBy({ left: direction * servicesTrack.clientWidth, behavior: 'smooth' });
    }

    let serviceTimer;
    const stop = () => clearInterval(serviceTimer);
    const start = () => { stop(); serviceTimer = setInterval(() => slide(1), 6000); };
    const nextButton = document.querySelector('.svc-next');
    const previousButton = document.querySelector('.svc-prev');
    if (nextButton) nextButton.addEventListener('click', () => { slide(1); start(); });
    if (previousButton) previousButton.addEventListener('click', () => { slide(-1); start(); });
    const wrapper = document.querySelector('.services-wrap');
    if (wrapper) {
        wrapper.addEventListener('mouseenter', stop);
        wrapper.addEventListener('mouseleave', start);
    }
    start();
})();
