"use strict";

/* Pagefold frontend: plain JavaScript, no build step.
   Talks to the Spring Boot REST API under /api and signs requests with a JWT. */

const API = "/api";
const PAGE_SIZE = 12;
const COVER_COLORS = ["#0b6e5f", "#5b2a86", "#1f3a8a", "#a31d3b", "#7a4b00", "#334155", "#4d6016", "#8e1b8f"];
const NEXT_STATUS = { PLACED: ["SHIPPED", "CANCELLED"], SHIPPED: ["DELIVERED"], DELIVERED: [], CANCELLED: [] };
const STATUS_ACTION = { SHIPPED: "Mark shipped", DELIVERED: "Mark delivered", CANCELLED: "Cancel order" };

const $ = (selector) => document.querySelector(selector);
const money = new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", maximumFractionDigits: 0 });
const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

/* ---------- Storage (can be blocked, so every call is guarded) ---------- */

const store = {
    get(key, fallback) {
        try {
            const raw = localStorage.getItem(key);
            return raw ? JSON.parse(raw) : fallback;
        } catch (error) {
            return fallback;
        }
    },
    set(key, value) {
        try { localStorage.setItem(key, JSON.stringify(value)); } catch (error) { /* ignore */ }
    },
    remove(key) {
        try { localStorage.removeItem(key); } catch (error) { /* ignore */ }
    }
};

const state = {
    token: store.get("pagefold.token", null),
    user: store.get("pagefold.user", null),
    cart: store.get("pagefold.cart", []),
    shop: { search: "", category: "", sort: "title:asc", page: 0 },
    admin: { tab: "overview", bookPage: 0, orderPage: 0 },
    editingBook: null,
    bookToDelete: null,
    pendingRoute: null,
    authMode: "login"
};

/* ---------- Small helpers ---------- */

// Builds DOM nodes with textContent only, so book titles or names can never inject HTML (XSS-safe).
function el(tag, props = {}, ...children) {
    const node = document.createElement(tag);
    for (const [key, value] of Object.entries(props)) {
        if (value === undefined || value === null || value === false) continue;
        if (key === "class") node.className = value;
        else if (key === "text") node.textContent = value;
        else if (key === "color") node.style.setProperty("--c", value);
        else if (key === "css") for (const [name, v] of Object.entries(value)) node.style.setProperty(name, v);
        else if (key.startsWith("on")) node.addEventListener(key.slice(2), value);
        else node.setAttribute(key, value === true ? "" : value);
    }
    for (const child of children.flat()) {
        if (child !== null && child !== undefined && child !== false) node.append(child);
    }
    return node;
}

function hashOf(text) {
    let hash = 0;
    for (const ch of String(text)) hash = (hash * 31 + ch.charCodeAt(0)) >>> 0;
    return hash;
}

const colorFor = (text) => COVER_COLORS[hashOf(text) % COVER_COLORS.length];

function formatDateTime(iso) {
    return new Date(iso).toLocaleString("en-IN", { day: "numeric", month: "short", year: "numeric", hour: "numeric", minute: "2-digit" });
}

function toast(message, kind = "success") {
    const node = el("div", { class: `toast ${kind}`, role: kind === "error" ? "alert" : "status", text: message });
    $("#toasts").append(node);
    setTimeout(() => node.remove(), kind === "error" ? 6000 : 3200);
}

function pill(status) {
    return el("span", { class: `pill pill-${status.toLowerCase()}`, text: status.charAt(0) + status.slice(1).toLowerCase() });
}

function emptyState(title, text, actionLabel, action) {
    return el("div", { class: "empty" },
        el("h2", { class: "empty-title", text: title }),
        el("p", { class: "empty-text", text }),
        actionLabel ? el("button", { class: "btn btn-primary", type: "button", text: actionLabel, onclick: action }) : null);
}

/* ---------- API ---------- */

class ApiError extends Error {
    constructor(status, message) {
        super(message);
        this.status = status;
    }
}

async function api(path, { method = "GET", body } = {}) {
    const headers = {};
    if (body !== undefined) headers["Content-Type"] = "application/json";
    if (state.token) headers.Authorization = "Bearer " + state.token;

    let response;
    try {
        response = await fetch(API + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
    } catch (error) {
        throw new ApiError(0, "Cannot reach the server. Check that the application is running.");
    }

    if (!response.ok) {
        let message = "Something went wrong. Try again.";
        try {
            const data = await response.json();
            if (data.message) message = data.message;
        } catch (error) { /* keep the default message */ }
        // A 401 while holding a token means it expired or is no longer valid
        if (response.status === 401 && state.token) signOut(true);
        throw new ApiError(response.status, message);
    }
    return response.status === 204 ? null : response.json();
}

/* ---------- Session ---------- */

const isAdmin = () => state.user && state.user.role === "ADMIN";

function startSession(auth) {
    state.token = auth.token;
    state.user = { name: auth.name, email: auth.email, role: auth.role };
    store.set("pagefold.token", state.token);
    store.set("pagefold.user", state.user);
    renderChrome();
}

function signOut(expired = false) {
    state.token = null;
    state.user = null;
    store.remove("pagefold.token");
    store.remove("pagefold.user");
    renderChrome();
    toast(expired ? "Your session ended. Sign in again." : "Signed out", expired ? "error" : "success");
    const path = location.hash.slice(1);
    if (path.startsWith("/orders") || path.startsWith("/admin")) location.hash = "#/";
    else route();
}

/* ---------- Header ---------- */

function renderChrome() {
    const path = location.hash.slice(1) || "/";
    const links = [["#/", "Shop", path === "/" || path === ""]];
    if (state.user) links.push(["#/orders", "My orders", path.startsWith("/orders")]);
    if (isAdmin()) links.push(["#/admin", "Admin", path.startsWith("/admin")]);
    $("#nav").replaceChildren(...links.map(([href, label, current]) =>
        el("a", { href, text: label, "aria-current": current ? "page" : false })));

    $("#account").replaceChildren(...(state.user
        ? [el("span", { class: "who", text: state.user.name }),
           el("button", { class: "btn btn-secondary btn-sm", type: "button", text: "Sign out", onclick: () => signOut() })]
        : [el("button", { class: "btn btn-secondary", type: "button", text: "Sign in", onclick: () => openAuth("login") })]));

    updateCartBadge();
}

function updateCartBadge() {
    const count = state.cart.reduce((sum, line) => sum + line.quantity, 0);
    const badge = $("#cart-count");
    badge.textContent = String(count);
    badge.classList.toggle("has-items", count > 0);
    $("#cart-btn").setAttribute("aria-label", `Open cart, ${count} ${count === 1 ? "item" : "items"}`);
}

/* ---------- Router ---------- */

function route() {
    const path = location.hash.slice(1) || "/";

    if (path.startsWith("/orders") || path.startsWith("/admin")) {
        const allowed = path.startsWith("/admin") ? isAdmin() : Boolean(state.user);
        if (!allowed) {
            state.pendingRoute = location.hash;
            location.hash = "#/";
            if (!state.user) openAuth("login");
            else toast("Only admins can open that page", "error");
            return;
        }
    }

    renderChrome();
    if (path.startsWith("/orders")) renderOrders();
    else if (path.startsWith("/admin")) renderAdmin();
    else renderShop();
}

window.addEventListener("hashchange", () => { route(); window.scrollTo(0, 0); });

/* ---------- Covers ---------- */

function cover(book, size = "") {
    return el("div", { class: `cover ${size}`.trim(), color: colorFor(book.title), "aria-hidden": "true" },
        el("span", { class: "cover-title", text: book.title }),
        el("span", { class: "cover-author", text: book.author }));
}

function stockBadge(stock) {
    if (stock === 0) return el("span", { class: "stock out", text: "Out of stock" });
    if (stock <= 5) return el("span", { class: "stock low", text: `Only ${stock} left` });
    return el("span", { class: "stock", text: "In stock" });
}

/* ---------- Shop ---------- */

let searchTimer;
let shelfBuilt = false;

function renderShop() {
    shelfBuilt = false;
    const search = el("input", {
        id: "shop-search", class: "control", type: "search", value: state.shop.search,
        placeholder: "Search by title or author", autocomplete: "off", "aria-label": "Search books"
    });
    search.value = state.shop.search;
    search.addEventListener("input", () => {
        clearTimeout(searchTimer);
        searchTimer = setTimeout(() => {
            state.shop.search = search.value.trim();
            state.shop.page = 0;
            loadBooks();
        }, 300);
    });

    const sort = el("select", { id: "shop-sort", class: "control", "aria-label": "Sort books" },
        ...[["title:asc", "Title, A to Z"], ["price:asc", "Price, low to high"], ["price:desc", "Price, high to low"],
            ["publishedYear:desc", "Newest first"], ["author:asc", "Author, A to Z"]]
            .map(([value, label]) => el("option", { value, text: label })));
    sort.value = state.shop.sort;
    sort.addEventListener("change", () => {
        state.shop.sort = sort.value;
        state.shop.page = 0;
        loadBooks();
    });

    $("#view").replaceChildren(
        el("section", { "aria-labelledby": "hero-title" },
            el("h1", { id: "hero-title", class: "hero-title", text: "Find your next read" }),
            el("p", { class: "hero-sub", text: "Pick a shelf below, or search the whole catalogue." }),
            el("div", { class: "search-wrap" }, search),
            el("div", { id: "shelf", class: "shelf", role: "group", "aria-label": "Categories" })),
        el("div", { class: "toolbar" },
            el("p", { id: "result-count", class: "result-count", "aria-live": "polite" }),
            sort),
        el("div", { id: "grid", class: "grid" }),
        el("div", { id: "shop-empty" }),
        el("div", { id: "pager", class: "pager", hidden: true },
            el("button", { id: "prev", class: "btn btn-secondary btn-sm", type: "button", text: "Previous" }),
            el("span", { id: "page-label", class: "page-label" }),
            el("button", { id: "next", class: "btn btn-secondary btn-sm", type: "button", text: "Next" })));

    $("#prev").addEventListener("click", () => { state.shop.page -= 1; loadBooks(); });
    $("#next").addEventListener("click", () => { state.shop.page += 1; loadBooks(); });

    loadCategories();
    loadBooks();
}

async function loadCategories() {
    try {
        const categories = await api("/books/categories");
        buildShelf(categories);
        $("#category-options").replaceChildren(...categories.map((c) => el("option", { value: c.name })));
    } catch (error) {
        toast(error.message, "error");
    }
}

function buildShelf(categories) {
    const shelf = $("#shelf");
    if (!shelf) return;
    const total = categories.reduce((sum, c) => sum + c.count, 0);
    const entries = [{ name: "", label: "All books", count: total }, ...categories.map((c) => ({ name: c.name, label: c.name, count: c.count }))];

    shelf.classList.toggle("intro", !shelfBuilt && !reduceMotion);
    shelf.replaceChildren(...entries.map((entry, index) => el("button", {
        // Colour by position so neighbouring shelves never look the same ("All books" is ink-dark)
        class: "spine", type: "button", color: index === 0 ? "#0f1f1a" : COVER_COLORS[(index - 1) % COVER_COLORS.length],
        css: { "--h": `${128 + (hashOf(entry.label) % 5) * 16}px`, "--i": String(index) },
        "aria-pressed": String(state.shop.category === entry.name),
        "aria-label": `${entry.label}, ${entry.count} ${entry.count === 1 ? "book" : "books"}`,
        onclick: () => {
            state.shop.category = state.shop.category === entry.name ? "" : entry.name;
            state.shop.page = 0;
            shelf.querySelectorAll(".spine").forEach((spine, i) =>
                spine.setAttribute("aria-pressed", String(state.shop.category === entries[i].name)));
            loadBooks();
        }
    }, el("span", { class: "spine-name", text: entry.label }), el("span", { class: "spine-count", "aria-hidden": "true", text: String(entry.count) }))));
    shelfBuilt = true;
}

function skeletons() {
    return Array.from({ length: 8 }, () => el("div", { class: "skeleton" }));
}

async function loadBooks() {
    const grid = $("#grid");
    if (!grid) return;
    grid.replaceChildren(...skeletons());

    const [sortBy, direction] = state.shop.sort.split(":");
    const params = new URLSearchParams({
        search: state.shop.search, category: state.shop.category,
        page: state.shop.page, size: PAGE_SIZE, sortBy, direction
    });

    try {
        const data = await api("/books?" + params.toString());
        if (!$("#grid")) return; // the user navigated away while loading

        $("#grid").replaceChildren(...data.content.map(bookCard));
        $("#result-count").textContent = data.totalElements === 0 ? ""
            : `${data.totalElements} ${data.totalElements === 1 ? "book" : "books"}`;

        const filtered = Boolean(state.shop.search || state.shop.category);
        $("#shop-empty").replaceChildren(data.content.length > 0 ? "" : emptyState(
            filtered ? "No books match" : "The shelves are empty",
            filtered ? "Try another search, or clear the filters to see every book." : "Books will appear here once an admin adds them.",
            filtered ? "Clear filters" : null,
            () => { state.shop.search = ""; state.shop.category = ""; state.shop.page = 0; renderShop(); }));

        $("#pager").hidden = data.totalPages <= 1;
        $("#page-label").textContent = `Page ${data.page + 1} of ${data.totalPages}`;
        $("#prev").disabled = data.page <= 0;
        $("#next").disabled = data.page + 1 >= data.totalPages;
    } catch (error) {
        if ($("#grid")) $("#grid").replaceChildren();
        toast(error.message, "error");
    }
}

function bookCard(book) {
    return el("article", { class: "card" },
        el("button", { class: "card-cover", type: "button", "aria-label": `View details for ${book.title}`, onclick: () => openBook(book) }, cover(book)),
        el("div", {},
            el("h3", { class: "card-title", text: book.title }),
            el("p", { class: "card-author", text: book.author })),
        el("div", { class: "card-foot" },
            el("span", { class: "price", text: money.format(Number(book.price)) }),
            book.stock === 0
                ? stockBadge(0)
                : el("button", { class: "btn btn-primary btn-sm", type: "button", text: "Add to cart", "aria-label": `Add ${book.title} to cart`, onclick: () => addToCart(book) })));
}

function openBook(book) {
    const dialog = $("#book-dialog");
    const buy = el("div", { class: "buy-row" },
        el("span", { class: "price", text: money.format(Number(book.price)) }),
        stockBadge(book.stock),
        book.stock > 0 ? el("button", { class: "btn btn-primary", type: "button", text: "Add to cart", onclick: () => { addToCart(book); dialog.close(); } }) : null);

    $("#book-content").replaceChildren(el("div", { class: "book-detail" },
        el("button", { class: "icon-close", type: "button", "aria-label": "Close", onclick: () => dialog.close() }, "×"),
        cover(book, "big"),
        el("div", { class: "book-info" },
            el("span", { class: "chip", text: book.category }),
            el("h2", { id: "book-title", text: book.title }),
            el("p", { class: "book-meta", text: `${book.author}, ${book.publishedYear}` }),
            el("p", { class: "book-desc", text: book.description || "No description yet." }),
            buy)));
    dialog.showModal();
}

/* ---------- Cart ---------- */

function saveCart() {
    store.set("pagefold.cart", state.cart);
    updateCartBadge();
}

function addToCart(book, quantity = 1) {
    const limit = Math.min(book.stock, 20);
    const line = state.cart.find((l) => l.id === book.id);
    if (line) {
        if (line.quantity >= limit) { toast("You already have every available copy", "error"); return; }
        line.quantity = Math.min(line.quantity + quantity, limit);
        line.stock = book.stock;
    } else {
        state.cart.push({ id: book.id, title: book.title, author: book.author, price: Number(book.price), stock: book.stock, quantity: Math.min(quantity, limit) });
    }
    saveCart();
    toast(`Added "${book.title}" to your cart`);
    if ($("#cart-dialog").open) renderCart();
}

function changeQuantity(id, delta) {
    const line = state.cart.find((l) => l.id === id);
    if (!line) return;
    line.quantity += delta;
    if (line.quantity <= 0) state.cart = state.cart.filter((l) => l.id !== id);
    saveCart();
    renderCart();
}

function renderCart() {
    const body = $("#cart-body");
    const foot = $("#cart-foot");

    if (state.cart.length === 0) {
        body.replaceChildren(emptyState("Your cart is empty", "Add a few books and they will show up here.", "Keep browsing", () => { $("#cart-dialog").close(); location.hash = "#/"; }));
        foot.replaceChildren();
        return;
    }

    body.replaceChildren(...state.cart.map((line) => {
        const limit = Math.min(line.stock, 20);
        return el("div", { class: "cart-line" },
            cover({ title: line.title, author: line.author }, "tiny"),
            el("div", {},
                el("h3", { text: line.title }),
                el("p", { class: "muted", text: line.author }),
                el("div", { class: "cart-line-foot" },
                    el("div", { class: "stepper" },
                        el("button", { type: "button", "aria-label": `Remove one copy of ${line.title}`, onclick: () => changeQuantity(line.id, -1) }, "−"),
                        el("output", { text: String(line.quantity), "aria-label": `Quantity ${line.quantity}` }),
                        el("button", { type: "button", "aria-label": `Add one copy of ${line.title}`, disabled: line.quantity >= limit, onclick: () => changeQuantity(line.id, 1) }, "+")),
                    el("span", { class: "price", text: money.format(line.price * line.quantity) }))));
    }));

    const total = state.cart.reduce((sum, l) => sum + l.price * l.quantity, 0);
    const address = el("textarea", { id: "ship-address", class: "control", rows: "2", maxlength: "300", placeholder: "House number, street, city and PIN code", "aria-label": "Shipping address" });
    address.value = foot.dataset.address || "";
    address.addEventListener("input", () => { foot.dataset.address = address.value; });
    const error = el("p", { id: "cart-error", class: "form-error", role: "alert", hidden: true });

    foot.replaceChildren(
        el("div", { class: "total-row" }, el("span", { class: "muted", text: "Total" }), el("span", { class: "price", text: money.format(total) })),
        state.user ? address : null,
        error,
        state.user
            ? el("button", { id: "checkout-btn", class: "btn btn-primary wide", type: "button", text: "Place order", onclick: checkout })
            : el("button", { class: "btn btn-primary wide", type: "button", text: "Sign in to check out", onclick: () => { $("#cart-dialog").close(); openAuth("login"); } }));
}

async function checkout() {
    const error = $("#cart-error");
    const address = $("#ship-address").value.trim();
    error.hidden = true;
    if (address.length < 10) {
        error.textContent = "Enter your full shipping address (at least 10 characters).";
        error.hidden = false;
        return;
    }

    const button = $("#checkout-btn");
    button.disabled = true;
    try {
        await api("/orders", { method: "POST", body: { shippingAddress: address, items: state.cart.map((l) => ({ bookId: l.id, quantity: l.quantity })) } });
        state.cart = [];
        saveCart();
        $("#cart-foot").dataset.address = "";
        $("#cart-dialog").close();
        toast("Order placed");
        location.hash = "#/orders";
        route();
    } catch (err) {
        error.textContent = err.message;
        error.hidden = false;
        button.disabled = false;
    }
}

/* ---------- Auth dialog ---------- */

function openAuth(mode) {
    setAuthMode(mode);
    $("#auth-form").reset();
    $("#auth-error").hidden = true;
    $("#auth-dialog").showModal();
}

function setAuthMode(mode) {
    state.authMode = mode;
    const register = mode === "register";
    $("#auth-title").textContent = register ? "Create account" : "Sign in";
    $("#auth-submit").textContent = register ? "Create account" : "Sign in";
    $("#tab-login").setAttribute("aria-selected", String(!register));
    $("#tab-register").setAttribute("aria-selected", String(register));
    $("#name-field").hidden = !register;
    $("#password-hint").hidden = !register;
    $("#demo-box").hidden = register;
    $("#a-password").setAttribute("autocomplete", register ? "new-password" : "current-password");
    $("#auth-error").hidden = true;
}

$("#tab-login").addEventListener("click", () => setAuthMode("login"));
$("#tab-register").addEventListener("click", () => setAuthMode("register"));

document.querySelectorAll("[data-demo]").forEach((button) => {
    button.addEventListener("click", () => {
        const admin = button.dataset.demo === "admin";
        $("#a-email").value = admin ? "admin@pagefold.com" : "reader@pagefold.com";
        $("#a-password").value = admin ? "Admin@123" : "Reader@123";
    });
});

$("#auth-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const register = state.authMode === "register";
    const email = $("#a-email").value.trim();
    const password = $("#a-password").value;
    const name = $("#a-name").value.trim();
    const error = $("#auth-error");

    const problem = !email ? "Enter your email."
        : !password ? "Enter your password."
        : register && !name ? "Enter your name."
        : register && password.length < 8 ? "Password must be at least 8 characters."
        : "";
    if (problem) { error.textContent = problem; error.hidden = false; return; }

    const submit = $("#auth-submit");
    submit.disabled = true;
    try {
        const auth = await api(register ? "/auth/register" : "/auth/login", { method: "POST", body: register ? { name, email, password } : { email, password } });
        startSession(auth);
        $("#auth-dialog").close();
        toast(`Signed in as ${auth.name}`);
        if (state.pendingRoute) {
            const target = state.pendingRoute;
            state.pendingRoute = null;
            location.hash = target;
        }
        route();
    } catch (err) {
        error.textContent = err.message;
        error.hidden = false;
    } finally {
        submit.disabled = false;
    }
});

/* ---------- My orders ---------- */

async function renderOrders() {
    const view = $("#view");
    view.replaceChildren(el("h1", { class: "view-title", text: "Your orders" }), el("p", { class: "view-sub", text: "Loading your orders..." }));
    try {
        const orders = await api("/orders/mine");
        if (!$("#view").querySelector(".view-title")) return;
        view.replaceChildren(
            el("h1", { class: "view-title", text: "Your orders" }),
            orders.length === 0
                ? emptyState("No orders yet", "When you place an order it will show up here.", "Browse books", () => { location.hash = "#/"; })
                : el("div", { class: "orders" }, ...orders.map(orderCard)));
    } catch (error) {
        toast(error.message, "error");
    }
}

function orderCard(order) {
    return el("article", { class: "order" },
        el("div", { class: "order-head" },
            el("div", {}, el("h2", { text: `Order #${order.id}` }), el("p", { class: "order-date", text: formatDateTime(order.createdAt) })),
            pill(order.status)),
        el("ul", { class: "order-items" }, ...order.items.map((item) => el("li", {},
            cover({ title: item.title, author: "" }, "tiny"),
            el("div", { class: "grow" }, el("div", { class: "cell-title", text: item.title }), el("div", { class: "qty", text: `${item.quantity} × ${money.format(Number(item.unitPrice))}` })),
            el("span", { class: "price", text: money.format(Number(item.subtotal)) })))),
        el("div", { class: "order-foot" },
            el("p", { class: "order-address", text: `Ships to ${order.shippingAddress}` }),
            order.status === "PLACED" ? el("button", { class: "btn btn-secondary btn-sm", type: "button", text: "Cancel order", onclick: () => cancelOrder(order) }) : null,
            el("span", { class: "price", text: money.format(Number(order.total)) })));
}

async function cancelOrder(order) {
    try {
        await api(`/orders/${order.id}/cancel`, { method: "POST" });
        toast(`Order #${order.id} cancelled`);
        renderOrders();
    } catch (error) {
        toast(error.message, "error");
        renderOrders();
    }
}

/* ---------- Admin ---------- */

function renderAdmin() {
    const tabs = [["overview", "Overview"], ["books", "Books"], ["orders", "Orders"]];
    $("#view").replaceChildren(
        el("h1", { class: "view-title", text: "Admin" }),
        el("p", { class: "view-sub", text: "Sales, stock and orders at a glance." }),
        el("div", { class: "admin-tabs", role: "tablist", "aria-label": "Admin sections" }, ...tabs.map(([key, label]) =>
            el("button", {
                class: "tab", type: "button", role: "tab", "aria-selected": String(state.admin.tab === key), text: label,
                onclick: () => { state.admin.tab = key; renderAdmin(); }
            }))),
        el("div", { id: "admin-body" }));

    if (state.admin.tab === "books") loadAdminBooks();
    else if (state.admin.tab === "orders") loadAdminOrders();
    else loadOverview();
}

async function loadOverview() {
    try {
        const stats = await api("/admin/stats");
        const body = $("#admin-body");
        if (!body) return;

        const maxStatus = Math.max(1, ...Object.values(stats.ordersByStatus));
        body.replaceChildren(
            el("dl", { class: "figures" },
                figure("Revenue", money.format(Number(stats.revenue))),
                figure("Orders", String(stats.totalOrders)),
                figure("Books", String(stats.totalBooks)),
                figure("Customers", String(stats.totalUsers))),
            el("div", { class: "panels" },
                el("section", { class: "panel" }, el("h2", { text: "Orders by status" }),
                    el("div", { class: "orders-bars", style: "display:grid;gap:10px" }, ...Object.entries(stats.ordersByStatus).map(([status, count]) =>
                        el("div", { class: "bar-row" },
                            el("span", { text: status.charAt(0) + status.slice(1).toLowerCase() }),
                            el("div", { class: "bar-track" }, el("div", { class: "bar-fill", style: `width:${(count / maxStatus) * 100}%` })),
                            el("span", { class: "bar-num", text: String(count) }))))),
                el("section", { class: "panel" }, el("h2", { text: "Top sellers" }),
                    stats.topBooks.length === 0 ? el("p", { class: "muted", text: "Sales will appear here after the first order." })
                        : el("ol", {}, ...stats.topBooks.map((b) => el("li", {}, el("span", { text: b.title }), el("span", { class: "price", text: `${b.copies} sold` }))))),
                el("section", { class: "panel" }, el("h2", { text: "Running low" }),
                    stats.lowStock.length === 0 ? el("p", { class: "muted", text: "Every book has plenty of stock." })
                        : el("ul", {}, ...stats.lowStock.map((b) => el("li", {},
                            el("span", { text: b.title }),
                            el("span", { style: "display:flex;align-items:center;gap:8px" }, stockBadge(b.stock),
                                el("button", { class: "btn btn-ghost", type: "button", text: "Restock", "aria-label": `Edit ${b.title}`, onclick: () => openEditor(b) }))))))));
    } catch (error) {
        toast(error.message, "error");
    }
}

function figure(label, value) {
    return el("div", { class: "figure" }, el("dt", { text: label }), el("dd", { text: value }));
}

async function loadAdminBooks() {
    try {
        const data = await api(`/books?page=${state.admin.bookPage}&size=10&sortBy=title&direction=asc`);
        const body = $("#admin-body");
        if (!body) return;
        body.replaceChildren(
            el("div", { class: "admin-bar" },
                el("p", { class: "muted", text: `${data.totalElements} books` }),
                el("button", { class: "btn btn-primary", type: "button", text: "Add book", onclick: () => openEditor(null) })),
            el("div", { class: "table-wrap" }, el("table", { class: "stack" },
                el("thead", {}, el("tr", {}, ...["Book", "Category", "Price", "Stock", ""].map((h, i) =>
                    el("th", { scope: "col", class: i === 2 || i === 3 ? "num" : "" }, i === 4 ? el("span", { class: "visually-hidden", text: "Actions" }) : h)))),
                el("tbody", {}, ...data.content.map((book) => el("tr", {},
                    el("td", {}, el("div", { class: "cell-title", text: book.title }), el("div", { class: "cell-sub", text: book.author })),
                    el("td", { text: book.category }),
                    el("td", { class: "num", text: money.format(Number(book.price)) }),
                    el("td", { class: "num" }, stockBadge(book.stock)),
                    el("td", { class: "actions-cell" }, el("div", { class: "row-actions" },
                        el("button", { class: "btn btn-ghost", type: "button", text: "Edit", "aria-label": `Edit ${book.title}`, onclick: () => openEditor(book) }),
                        el("button", { class: "btn btn-ghost danger", type: "button", text: "Delete", "aria-label": `Delete ${book.title}`, onclick: () => askDelete(book) })))))))),
            adminPager(data, "bookPage", loadAdminBooks));
    } catch (error) {
        toast(error.message, "error");
    }
}

async function loadAdminOrders() {
    try {
        const data = await api(`/admin/orders?page=${state.admin.orderPage}&size=10`);
        const body = $("#admin-body");
        if (!body) return;
        body.replaceChildren(
            data.content.length === 0 ? emptyState("No orders yet", "Orders from customers will be listed here.") : el("div", { class: "table-wrap" }, el("table", { class: "stack" },
                el("thead", {}, el("tr", {}, ...["Order", "Customer", "Total", "Status", ""].map((h, i) =>
                    el("th", { scope: "col", class: i === 2 ? "num" : "" }, i === 4 ? el("span", { class: "visually-hidden", text: "Actions" }) : h)))),
                el("tbody", {}, ...data.content.map((order) => el("tr", {},
                    el("td", {}, el("div", { class: "cell-title", text: `#${order.id}` }), el("div", { class: "cell-sub", text: formatDateTime(order.createdAt) })),
                    el("td", {}, el("div", { class: "cell-title", text: order.customerName }), el("div", { class: "cell-sub", text: order.items.map((i) => `${i.quantity}× ${i.title}`).join(", ") })),
                    el("td", { class: "num", text: money.format(Number(order.total)) }),
                    el("td", {}, pill(order.status)),
                    el("td", { class: "actions-cell" }, el("div", { class: "row-actions" }, ...NEXT_STATUS[order.status].map((next) =>
                        el("button", { class: `btn btn-ghost${next === "CANCELLED" ? " danger" : ""}`, type: "button", text: STATUS_ACTION[next], onclick: () => setStatus(order, next) }))))))))),
            adminPager(data, "orderPage", loadAdminOrders));
    } catch (error) {
        toast(error.message, "error");
    }
}

function adminPager(data, key, reload) {
    if (data.totalPages <= 1) return null;
    return el("div", { class: "pager" },
        el("button", { class: "btn btn-secondary btn-sm", type: "button", text: "Previous", disabled: data.page <= 0, onclick: () => { state.admin[key] -= 1; reload(); } }),
        el("span", { class: "page-label", text: `Page ${data.page + 1} of ${data.totalPages}` }),
        el("button", { class: "btn btn-secondary btn-sm", type: "button", text: "Next", disabled: data.page + 1 >= data.totalPages, onclick: () => { state.admin[key] += 1; reload(); } }));
}

async function setStatus(order, status) {
    try {
        await api(`/admin/orders/${order.id}/status`, { method: "PUT", body: { status } });
        toast(`Order #${order.id} is now ${status.toLowerCase()}`);
        loadAdminOrders();
    } catch (error) {
        toast(error.message, "error");
        loadAdminOrders();
    }
}

/* ---------- Book editor and delete (admin) ---------- */

function openEditor(book) {
    state.editingBook = book;
    $("#editor-form").reset();
    $("#editor-error").hidden = true;
    $("#editor-title").textContent = book ? "Edit book" : "Add book";
    $("#editor-save").textContent = book ? "Save changes" : "Add book";
    if (book) {
        $("#e-title").value = book.title;
        $("#e-author").value = book.author;
        $("#e-category").value = book.category;
        $("#e-description").value = book.description || "";
        $("#e-price").value = book.price;
        $("#e-stock").value = book.stock;
        $("#e-year").value = book.publishedYear;
    } else {
        $("#e-year").value = new Date().getFullYear();
    }
    $("#editor-dialog").showModal();
}

$("#editor-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const editing = state.editingBook;
    const payload = {
        title: $("#e-title").value.trim(),
        author: $("#e-author").value.trim(),
        category: $("#e-category").value.trim(),
        description: $("#e-description").value.trim(),
        price: Number($("#e-price").value),
        stock: Number($("#e-stock").value),
        publishedYear: Number($("#e-year").value)
    };
    const save = $("#editor-save");
    save.disabled = true;
    try {
        await api(editing ? `/books/${editing.id}` : "/books", { method: editing ? "PUT" : "POST", body: payload });
        $("#editor-dialog").close();
        toast(editing ? "Changes saved" : "Book added");
        renderAdmin();
    } catch (error) {
        $("#editor-error").textContent = error.message;
        $("#editor-error").hidden = false;
    } finally {
        save.disabled = false;
    }
});

function askDelete(book) {
    state.bookToDelete = book;
    $("#confirm-text").textContent = `"${book.title}" will be removed from the catalogue. Past orders keep their record of it.`;
    $("#confirm-dialog").showModal();
}

$("#confirm-delete").addEventListener("click", async () => {
    const book = state.bookToDelete;
    if (!book) return;
    try {
        await api(`/books/${book.id}`, { method: "DELETE" });
        $("#confirm-dialog").close();
        // Drop it from any cart that still holds it
        state.cart = state.cart.filter((l) => l.id !== book.id);
        saveCart();
        toast("Book deleted");
        renderAdmin();
    } catch (error) {
        $("#confirm-dialog").close();
        toast(error.message, "error");
    }
});

/* ---------- Global wiring ---------- */

document.querySelectorAll("[data-close]").forEach((button) => {
    button.addEventListener("click", () => button.closest("dialog").close());
});

// Clicking the dimmed backdrop closes a dialog
document.querySelectorAll("dialog").forEach((dialog) => {
    dialog.addEventListener("click", (event) => { if (event.target === dialog) dialog.close(); });
});

$("#cart-btn").addEventListener("click", () => {
    renderCart();
    $("#cart-dialog").showModal();
});

/* ---------- Start ---------- */

renderChrome();
route();
