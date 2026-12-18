const CATEGORIES = [
    "All", "Music", "Programming", "Entertainment", "Gaming", "Podcasts", "Science", "Live", "General"
];

const state = {
    token: localStorage.getItem("yt_token") || null,
    user: null,
    activeView: "home",
    activeCategory: "All",
    searchQuery: "",
    videos: [],
    currentVideo: null,
    watchLaterIds: JSON.parse(localStorage.getItem("yt_watch_later") || "[]")
};

// ---------------- API Helper ----------------
async function api(path, options = {}) {
    const headers = new Headers(options.headers || {});
    if (state.token) {
        headers.set("Authorization", `Bearer ${state.token}`);
    }
    if (!(options.body instanceof FormData) && options.body && !headers.has("Content-Type")) {
        headers.set("Content-Type", "application/json");
    }
    const res = await fetch(path, { ...options, headers });
    if (res.status === 204) return null;
    const data = await res.json().catch(() => null);
    if (!res.ok) {
        throw new Error((data && data.error) || `Request failed (${res.status})`);
    }
    return data;
}

// ---------------- Formatting Helpers ----------------
function formatViews(n) {
    if (n >= 1_000_000) return `${(n / 1_000_000).toFixed(1)}M`;
    if (n >= 1_000) return `${(n / 1_000).toFixed(1).replace(/\.0$/, "")}K`;
    return `${n}`;
}

function formatSubs(n) {
    if (n >= 1_000_000) return `${(n / 1_000_000).toFixed(1)}M subscribers`;
    if (n >= 1_000) return `${(n / 1_000).toFixed(1)}K subscribers`;
    return `${n} ${n === 1 ? "subscriber" : "subscribers"}`;
}

function formatDuration(sec) {
    if (!sec || sec <= 0) return "0:00";
    const h = Math.floor(sec / 3600);
    const m = Math.floor((sec % 3600) / 60);
    const s = sec % 60;
    const pad = (v) => String(v).padStart(2, "0");
    return h > 0 ? `${h}:${pad(m)}:${pad(s)}` : `${m}:${pad(s)}`;
}

function durationBadgeHtml(sec) {
    return `<span class="duration-badge">${formatDuration(sec)}</span>`;
}

function timeAgo(iso) {
    if (!iso) return "";
    const seconds = Math.floor((Date.now() - new Date(iso).getTime()) / 1000);
    if (seconds < 60) return "just now";
    const intervals = [
        [31536000, "y"],
        [2592000, "mo"],
        [86400, "d"],
        [3600, "h"],
        [60, "m"]
    ];
    for (const [unitSec, label] of intervals) {
        const count = Math.floor(seconds / unitSec);
        if (count >= 1) return `${count}${label} ago`;
    }
    return "just now";
}

function formatBytes(bytes) {
    if (!bytes || bytes <= 0) return "0 B";
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

function escapeHtml(str) {
    return String(str ?? "")
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;");
}

function initials(name) {
    return (name || "?").trim().charAt(0).toUpperCase();
}

let toastTimer;
function showToast(msg) {
    const el = document.getElementById("toast");
    el.textContent = msg;
    el.classList.remove("hidden");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.add("hidden"), 2800);
}

function toggleWatchLater(videoId) {
    const idx = state.watchLaterIds.indexOf(videoId);
    if (idx >= 0) {
        state.watchLaterIds.splice(idx, 1);
        showToast("Removed from Watch later");
    } else {
        state.watchLaterIds.unshift(videoId);
        showToast("Saved to Watch later");
    }
    localStorage.setItem("yt_watch_later", JSON.stringify(state.watchLaterIds));
}

// ---------------- Auth & User UI ----------------
async function loadCurrentUser() {
    if (!state.token) {
        state.user = null;
        renderAuthArea();
        renderSidebarSubs([]);
        return;
    }
    try {
        state.user = await api("/api/auth/me");
        renderAuthArea();
        const subs = await api("/api/subscriptions");
        renderSidebarSubs(subs);
    } catch {
        state.token = null;
        state.user = null;
        localStorage.removeItem("yt_token");
        renderAuthArea();
        renderSidebarSubs([]);
    }
}

function renderAuthArea() {
    const area = document.getElementById("authArea");
    if (!state.user) {
        area.innerHTML = `<button id="openAuthBtn" class="btn btn-signin">Sign in</button>`;
        document.getElementById("openAuthBtn").onclick = () => openModal("authModal");
    } else {
        area.innerHTML = `
            <div class="user-menu">
                <button id="myChannelBtn" class="avatar avatar-sm" style="background:${escapeHtml(state.user.avatarColor)};border:none;cursor:pointer" title="${escapeHtml(state.user.displayName)} (Click for channel)">
                    ${escapeHtml(initials(state.user.displayName))}
                </button>
                <button id="logoutBtn" class="icon-btn" title="Sign out">
                    <svg viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" y1="12" x2="9" y2="12"/></svg>
                </button>
            </div>
        `;
        document.getElementById("myChannelBtn").onclick = () => openChannel(state.user.id);
        document.getElementById("logoutBtn").onclick = () => {
            state.token = null;
            state.user = null;
            localStorage.removeItem("yt_token");
            renderAuthArea();
            renderSidebarSubs([]);
            showToast("Signed out");
            loadHome();
        };
    }
}

function renderSidebarSubs(subs) {
    const list = document.getElementById("sidebarSubsList");
    if (!subs || subs.length === 0) {
        list.innerHTML = "";
        return;
    }
    list.innerHTML = subs.map(ch => `
        <div class="sub-channel-item" data-channel-id="${ch.id}">
            <span class="avatar avatar-xs" style="background:${escapeHtml(ch.avatarColor)}">${escapeHtml(initials(ch.displayName))}</span>
            <span class="sub-channel-name">${escapeHtml(ch.displayName)}</span>
            <span class="sub-dot"></span>
        </div>
    `).join("");
    list.querySelectorAll(".sub-channel-item").forEach(el => {
        el.onclick = () => openChannel(Number(el.dataset.channelId));
    });
}

// ---------------- Views & Navigation (Browser Back/Forward History) ----------------
function pushRoute(url, skipPush) {
    if (skipPush) return;
    if (window.location.pathname + window.location.search !== url) {
        history.pushState({}, "", url);
    }
}

let activeYtPlayer = null;
let activeYtTimer = null;

function stopActivePlayer() {
    clearInterval(activeYtTimer);
    activeYtTimer = null;
    if (activeYtPlayer) {
        try { activeYtPlayer.destroy(); } catch {}
        activeYtPlayer = null;
    }
    const watchEl = document.getElementById("watchView");
    if (watchEl) {
        const vid = watchEl.querySelector("video");
        if (vid) vid.pause();
        const iframe = watchEl.querySelector("iframe");
        if (iframe) iframe.src = "";
    }
}

function showOnlyView(viewId) {
    if (viewId !== "watchView") stopActivePlayer();
    ["feedView", "watchView", "channelView"].forEach(id => {
        document.getElementById(id).classList.toggle("hidden", id !== viewId);
    });
    document.getElementById("categoryBarWrap").classList.toggle(
        "hidden",
        viewId !== "feedView" || (state.activeView !== "home" && state.activeView !== "popular")
    );
}

function setSidebarActive(view) {
    state.activeView = view;
    document.querySelectorAll(".side-item").forEach(btn => {
        btn.classList.toggle("active", btn.dataset.view === view);
    });
}

function renderCategories() {
    const bar = document.getElementById("categoryBar");
    bar.innerHTML = CATEGORIES.map(cat => `
        <button class="pill ${state.activeCategory === cat ? "active" : ""}" data-cat="${cat}">${cat}</button>
    `).join("");
    bar.querySelectorAll(".pill").forEach(btn => {
        btn.onclick = () => {
            state.activeCategory = btn.dataset.cat;
            state.searchQuery = "";
            document.getElementById("searchInput").value = "";
            renderCategories();
            loadHome();
        };
    });
}

async function loadHome(sort = "latest", skipPush = false) {
    setSidebarActive(sort === "popular" ? "popular" : "home");
    showOnlyView("feedView");
    const params = new URLSearchParams();
    if (state.searchQuery) {
        params.set("q", state.searchQuery);
    } else if (state.activeCategory && state.activeCategory !== "All") {
        params.set("category", state.activeCategory);
    }
    params.set("sort", sort);

    const routeParams = new URLSearchParams();
    if (state.searchQuery) routeParams.set("q", state.searchQuery);
    else if (state.activeCategory && state.activeCategory !== "All") routeParams.set("category", state.activeCategory);
    if (sort === "popular") routeParams.set("view", "popular");
    const qs = routeParams.toString();
    pushRoute(qs ? `/?${qs}` : "/", skipPush);

    const videos = await api(`/api/videos?${params.toString()}`);
    state.videos = videos;
    const header = document.getElementById("feedHeader");
    if (state.searchQuery) {
        header.textContent = `Search results for "${state.searchQuery}"`;
        header.classList.remove("hidden");
    } else if (sort === "popular") {
        header.textContent = "Trending";
        header.classList.remove("hidden");
    } else {
        header.classList.add("hidden");
    }
    renderVideoGrid(videos, "No videos found. Try another search or click + Create to upload!");
}

async function loadAuthFeed(view, endpoint, title, emptyMsg, skipPush = false) {
    if (!state.user) {
        openModal("authModal");
        showToast("Please sign in to view " + title);
        return;
    }
    setSidebarActive(view);
    showOnlyView("feedView");
    pushRoute(`/?view=${encodeURIComponent(view)}`, skipPush);
    const header = document.getElementById("feedHeader");
    header.textContent = title;
    header.classList.remove("hidden");
    const videos = await api(endpoint);
    renderVideoGrid(videos, emptyMsg);
}

async function loadWatchLater(skipPush = false) {
    setSidebarActive("watchlater");
    showOnlyView("feedView");
    pushRoute("/?view=watchlater", skipPush);
    const header = document.getElementById("feedHeader");
    header.textContent = "Watch later";
    header.classList.remove("hidden");
    const all = await api("/api/videos");
    const saved = all.filter(v => state.watchLaterIds.includes(v.id));
    renderVideoGrid(saved, "Click the ⋮ menu on any video card to save it to Watch later.");
}

function renderVideoGrid(videos, emptyMsg) {
    const grid = document.getElementById("videoGrid");
    if (!videos || videos.length === 0) {
        grid.innerHTML = `<div class="empty-state" style="grid-column:1/-1"><h3>Nothing here yet</h3><p>${escapeHtml(emptyMsg)}</p></div>`;
        return;
    }
    grid.innerHTML = videos.map(v => `
        <article class="video-card" data-video-id="${v.id}">
            <div class="thumb-wrap">
                <img src="${escapeHtml(v.thumbnailUrl)}" alt="${escapeHtml(v.title)}" loading="lazy">
                ${durationBadgeHtml(v.durationSeconds)}
            </div>
            <div class="card-meta">
                <span class="avatar" data-channel-id="${v.channelId}" style="background:${escapeHtml(v.channelAvatarColor)}">${escapeHtml(initials(v.channelName))}</span>
                <div class="card-text">
                    <div class="card-title-row">
                        <div class="card-title">${escapeHtml(v.title)}</div>
                        <button class="card-dots" data-watch-later="${v.id}" title="Save to Watch later">⋮</button>
                    </div>
                    <div class="card-channel" data-channel-id="${v.channelId}">${escapeHtml(v.channelName)}</div>
                    <div class="card-stats">${formatViews(v.viewsCount)} views • ${timeAgo(v.createdAt)}</div>
                </div>
            </div>
        </article>
    `).join("");

    grid.querySelectorAll(".video-card").forEach(card => {
        card.onclick = () => openWatch(Number(card.dataset.videoId));
    });
    grid.querySelectorAll("[data-channel-id]").forEach(el => {
        el.onclick = (e) => {
            e.stopPropagation();
            openChannel(Number(el.dataset.channelId));
        };
    });
    grid.querySelectorAll("[data-watch-later]").forEach(btn => {
        btn.onclick = (e) => {
            e.stopPropagation();
            const vid = videos.find(v => v.id === Number(btn.dataset.watchLater));
            if (vid) openCardContextMenu(e, vid, () => loadHome());
        };
    });
}

// ---------------- Floating Three-Dot Context Menu ----------------
function closeCardContextMenu() {
    document.getElementById("cardContextMenu").classList.add("hidden");
}

function openCardContextMenu(event, video, onMutate) {
    const menu = document.getElementById("cardContextMenu");
    const isOwner = state.user && state.user.id === video.channelId;
    const isSaved = state.watchLaterIds.includes(video.id);

    menu.innerHTML = `
        ${isOwner ? `
            <button class="context-item" data-action="edit">
                <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M12 20h9"/><path d="M16.5 3.5a2.12 2.12 0 1 1 3 3L7 19l-4 1 1-4 12.5-12.5z"/></svg>
                <span>Edit video</span>
            </button>
            <button class="context-item danger" data-action="delete">
                <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.8"><polyline points="3 6 5 6 21 6"/><path d="M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6"/><path d="M10 11v6M14 11v6M9 6V4a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2"/></svg>
                <span>Delete video</span>
            </button>
            <hr class="context-divider">
        ` : ""}
        <button class="context-item" data-action="watchlater">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.8"><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 3"/></svg>
            <span>${isSaved ? "Remove from Watch later" : "Save to Watch later"}</span>
        </button>
        <button class="context-item" data-action="download">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" y1="15" x2="12" y2="3"/></svg>
            <span>Download</span>
        </button>
        <button class="context-item" data-action="share">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M4 12v7a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-7"/><polyline points="16 6 12 2 8 6"/><line x1="12" y1="2" x2="12" y2="15"/></svg>
            <span>Share</span>
        </button>
    `;

    menu.classList.remove("hidden");
    const rect = event.currentTarget.getBoundingClientRect();
    const menuW = 220;
    const menuH = menu.offsetHeight || 200;
    let left = rect.right - menuW;
    if (left < 12) left = 12;
    let top = rect.bottom + 6;
    if (top + menuH > window.innerHeight - 12) {
        top = Math.max(12, rect.top - menuH - 6);
    }
    menu.style.left = `${left}px`;
    menu.style.top = `${top}px`;

    menu.querySelectorAll(".context-item").forEach(item => {
        item.onclick = async (e) => {
            e.stopPropagation();
            closeCardContextMenu();
            const action = item.dataset.action;
            if (action === "edit") {
                openEditModal(video, onMutate);
            } else if (action === "delete") {
                if (!confirm(`Delete "${video.title}" permanently?`)) return;
                try {
                    await api(`/api/videos/${video.id}`, { method: "DELETE" });
                    showToast("Video deleted");
                    if (onMutate) onMutate();
                } catch (ex) {
                    showToast(ex.message);
                }
            } else if (action === "watchlater") {
                toggleWatchLater(video.id);
            } else if (action === "download") {
                window.open(video.streamUrl, "_blank");
            } else if (action === "share") {
                const url = `${window.location.origin}/?v=${video.id}`;
                navigator.clipboard?.writeText(url).then(
                    () => showToast("Link copied to clipboard"),
                    () => showToast(url)
                );
            }
        };
    });
}

function extractYoutubeId(url) {
    if (!url) return null;
    const match = url.match(/(?:youtube\.com\/(?:watch\?.*v=|embed\/|shorts\/)|youtu\.be\/)([A-Za-z0-9_-]{11})/);
    return match ? match[1] : null;
}

// ---------------- Watch Page ----------------
async function openWatch(videoId, skipPush = false) {
    showOnlyView("watchView");
    pushRoute(`/?v=${videoId}`, skipPush);
    const [video, comments, allVideos] = await Promise.all([
        api(`/api/videos/${videoId}`),
        api(`/api/videos/${videoId}/comments`),
        api("/api/videos")
    ]);
    state.currentVideo = video;
    const related = allVideos.filter(v => v.id !== video.id).slice(0, 10);
    stopActivePlayer();
    const ytId = extractYoutubeId(video.streamUrl);
    const mediaHtml = ytId
        ? `<div id="ytIframeMount" style="width:100%;height:100%"></div><div class="yt-iframe-click-layer" id="ytClickLayer"></div>`
        : `<video id="videoPlayer" playsinline src="${escapeHtml(video.streamUrl)}" poster="${escapeHtml(video.thumbnailUrl)}"></video>`;

    const playerHtml = `
        ${mediaHtml}
        <div class="yt-speed-menu hidden" id="ytSpeedMenu">
            ${[0.5, 0.75, 1, 1.25, 1.5, 2].map(s => `
                <button class="yt-speed-item ${s === 1 ? "active" : ""}" data-speed="${s}">
                    <span>${s === 1 ? "Normal" : s + "x"}</span>
                    <span>${s === 1 ? "✓" : ""}</span>
                </button>
            `).join("")}
        </div>
        <div class="yt-controls" id="ytControls">
            <div class="yt-progress-wrap" id="ytProgressWrap">
                <div class="yt-progress-track">
                    <div class="yt-progress-fill" id="ytProgressFill"></div>
                    <div class="yt-progress-thumb" id="ytProgressThumb"></div>
                </div>
            </div>
            <div class="yt-controls-row">
                <div class="yt-ctrl-left">
                    <button class="yt-play-circle" id="ytPlayBtn" title="Play / Pause (k)" aria-label="Play or Pause">
                        <svg id="ytPlayIcon" viewBox="0 0 24 24" width="20" height="20" fill="currentColor"><polygon points="7,5 19,12 7,19"/></svg>
                    </button>
                    <div class="yt-pill-group">
                        <button class="yt-ctrl-btn" id="ytPrevBtn" title="Previous video">
                            <svg viewBox="0 0 24 24" width="18" height="18" fill="currentColor"><rect x="5" y="6" width="2.2" height="12"/><polygon points="18,6 9,12 18,18"/></svg>
                        </button>
                        <button class="yt-ctrl-btn" id="ytNextBtn" title="Next video">
                            <svg viewBox="0 0 24 24" width="18" height="18" fill="currentColor"><polygon points="6,6 15,12 6,18"/><rect x="16.8" y="6" width="2.2" height="12"/></svg>
                        </button>
                    </div>
                    <div class="yt-vol-wrap">
                        <button class="yt-ctrl-btn" id="ytMuteBtn" title="Mute (m)">
                            <svg id="ytVolIcon" viewBox="0 0 24 24" width="19" height="19" fill="currentColor"><path d="M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z"/></svg>
                        </button>
                        <input id="ytVolSlider" class="yt-vol-slider" type="range" min="0" max="1" step="0.05" value="1">
                    </div>
                    <div class="yt-pill-group yt-time-pill">
                        <span class="yt-time" id="ytTimeLabel">0:00 / ${formatDuration(video.durationSeconds)}</span>
                    </div>
                </div>
                <div class="yt-ctrl-right">
                    <div class="yt-pill-group">
                        <button class="yt-ctrl-btn" id="ytCcBtn" title="Subtitles/closed captions">
                            <svg viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" stroke-width="1.8"><rect x="3" y="5" width="18" height="14" rx="2"/><path d="M10 10.5a1.5 1.5 0 1 0 0 3M16 10.5a1.5 1.5 0 1 0 0 3"/></svg>
                        </button>
                        <button class="yt-ctrl-btn" id="ytSettingsBtn" title="Playback speed">
                            <svg viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" stroke-width="1.8"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-4 0v-.09a1.65 1.65 0 0 0-1-1.51 1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1 0-4h.09a1.65 1.65 0 0 0 1.51-1 1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33h.01a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82v.01a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"/></svg>
                        </button>
                        <button class="yt-ctrl-btn" id="ytFsBtn" title="Full screen">
                            <svg viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M15 4h5v5M20 4l-6 6M9 20H4v-5M4 20l6-6"/></svg>
                        </button>
                    </div>
                </div>
            </div>
        </div>
    `;

    const watchEl = document.getElementById("watchView");
    watchEl.innerHTML = `
        <div class="watch-layout">
            <div>
                <div class="player-container">
                    ${playerHtml}
                </div>
                <h1 class="watch-title">${escapeHtml(video.title)}</h1>
                <div class="watch-actions-bar">
                    <div class="channel-info">
                        <span class="avatar channel-link" id="watchChannelAvatar" style="background:${escapeHtml(video.channelAvatarColor)}">${escapeHtml(initials(video.channelName))}</span>
                        <div class="channel-link" id="watchChannelText">
                            <div class="channel-name">${escapeHtml(video.channelName)}</div>
                            <div class="channel-subs" id="watchSubCount">${formatSubs(video.channelSubscribers)}</div>
                        </div>
                        ${!video.owner ? `
                            <button id="watchSubBtn" class="btn ${video.subscribed ? "btn-subscribed" : "btn-primary"}">
                                ${video.subscribed ? "Subscribed" : "Subscribe"}
                            </button>
                        ` : ""}
                    </div>
                    <div class="action-pills">
                        <div class="reaction-group">
                            <button id="likeBtn" class="reaction-btn ${video.userReaction === "LIKE" ? "active" : ""}">
                                <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M7 22H4a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2h3"/><path d="M14 9V5a3 3 0 0 0-3-3l-4 9v11h11.28a2 2 0 0 0 2-1.7l1.38-9a2 2 0 0 0-2-2.3H14z"/></svg>
                                <span id="likeCount">${video.likesCount}</span>
                            </button>
                            <span class="reaction-sep"></span>
                            <button id="dislikeBtn" class="reaction-btn ${video.userReaction === "DISLIKE" ? "active" : ""}">
                                <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M17 2h3a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-3"/><path d="M10 15v4a3 3 0 0 0 3 3l4-9V2H5.72a2 2 0 0 0-2 1.7l-1.38 9a2 2 0 0 0 2 2.3H10z"/></svg>
                                <span id="dislikeCount">${video.dislikesCount}</span>
                            </button>
                        </div>
                        <button id="shareVideoBtn" class="btn btn-secondary">
                            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M4 12v7a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-7"/><polyline points="16 6 12 2 8 6"/><line x1="12" y1="2" x2="12" y2="15"/></svg>
                            <span>Share</span>
                        </button>
                        <button id="askVideoBtn" class="btn btn-secondary">
                            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9L12 3z"/></svg>
                            <span>Ask</span>
                        </button>
                        <button id="saveLaterBtn" class="btn btn-secondary">
                            <svg viewBox="0 0 24 24" width="18" height="18" fill="${state.watchLaterIds.includes(video.id) ? "currentColor" : "none"}" stroke="currentColor" stroke-width="1.8"><path d="M19 21l-7-5-7 5V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2z"/></svg>
                            <span id="saveLaterLabel">${state.watchLaterIds.includes(video.id) ? "Saved" : "Save"}</span>
                        </button>
                        ${video.owner ? `
                            <button id="watchMoreBtn" class="icon-btn" style="background:var(--bg-hover)" title="More actions">⋯</button>
                        ` : ""}
                    </div>
                </div>
                <div class="description-box">
                    <div class="description-meta" style="display:flex;flex-wrap:wrap;align-items:center;gap:8px">
                        <span>${formatViews(video.viewsCount)} views • ${timeAgo(video.createdAt)} • #${escapeHtml(video.category)}</span>
                        ${video.storageType === "ORACLE_BFILE"
                            ? `<button id="inspectLobBtn" type="button" class="lob-badge" title="Click to inspect Oracle External LOB (BFILE)">Oracle BFILE • ${escapeHtml(video.lobDirectory || "YT_VIDEOS_DIR")} • ${formatBytes(video.lobFileSize)}</button>`
                            : `<span class="lob-badge external-url">External URL</span>`}
                    </div>
                    <div>${escapeHtml(video.description || "No description provided.")}</div>
                </div>
                <div class="comments-section">
                    <h3 id="commentsHeading">${comments.length} Comments</h3>
                    <form id="commentForm" class="comment-form">
                        <input id="commentInput" type="text" placeholder="${state.user ? "Add a comment..." : "Sign in to add a comment..."}" required maxlength="2000">
                        <button type="submit" class="btn btn-primary">Comment</button>
                    </form>
                    <div id="commentsList"></div>
                </div>
            </div>

            <aside class="related-list">
                ${related.map(r => `
                    <div class="related-card" data-video-id="${r.id}">
                        <div class="related-thumb">
                            <img src="${escapeHtml(r.thumbnailUrl)}" alt="${escapeHtml(r.title)}" loading="lazy">
                            ${durationBadgeHtml(r.durationSeconds)}
                        </div>
                        <div class="related-info">
                            <div class="related-title">${escapeHtml(r.title)}</div>
                            <div class="card-channel">${escapeHtml(r.channelName)}</div>
                            <div class="card-stats">${formatViews(r.viewsCount)} views • ${timeAgo(r.createdAt)}</div>
                        </div>
                    </div>
                `).join("")}
            </aside>
        </div>
    `;

    renderComments(comments);
    initCustomVideoPlayer(related, ytId);

    document.getElementById("watchChannelAvatar").onclick = () => openChannel(video.channelId);
    document.getElementById("watchChannelText").onclick = () => openChannel(video.channelId);

    document.getElementById("shareVideoBtn").onclick = () => {
        const url = `${window.location.origin}/?v=${video.id}`;
        navigator.clipboard?.writeText(url).then(
            () => showToast("Link copied to clipboard"),
            () => showToast(url)
        );
    };

    document.getElementById("askVideoBtn").onclick = () => {
        const input = document.getElementById("commentInput");
        input.focus();
        input.scrollIntoView({ behavior: "smooth", block: "center" });
        showToast("Ask a question about this video in the comments!");
    };

    document.getElementById("saveLaterBtn").onclick = () => {
        toggleWatchLater(video.id);
        const saved = state.watchLaterIds.includes(video.id);
        document.getElementById("saveLaterLabel").textContent = saved ? "Saved" : "Save";
        const svg = document.querySelector("#saveLaterBtn svg");
        if (svg) svg.setAttribute("fill", saved ? "currentColor" : "none");
    };

    const watchMoreBtn = document.getElementById("watchMoreBtn");
    if (watchMoreBtn) {
        watchMoreBtn.onclick = (e) => {
            e.stopPropagation();
            openCardContextMenu(e, video, () => loadHome());
        };
    }

    const inspectLobBtn = document.getElementById("inspectLobBtn");
    if (inspectLobBtn) {
        inspectLobBtn.onclick = async () => {
            try {
                const info = await api(`/api/videos/${video.id}/lob-info`);
                showToast(`BFILE ${info.directoryAlias}/${info.fileName} — ${formatBytes(info.fileSizeBytes)} (${info.fileExists ? "EXISTS" : "MISSING"})`);
            } catch (ex) {
                showToast(ex.message);
            }
        };
    }

    const subBtn = document.getElementById("watchSubBtn");
    if (subBtn) {
        subBtn.onclick = async () => {
            if (!state.user) return openModal("authModal");
            const res = await api(`/api/channels/${video.channelId}/subscribe`, { method: "POST" });
            subBtn.textContent = res.subscribed ? "Subscribed" : "Subscribe";
            subBtn.className = `btn ${res.subscribed ? "btn-subscribed" : "btn-primary"}`;
            document.getElementById("watchSubCount").textContent = formatSubs(res.subscriberCount);
            const subs = await api("/api/subscriptions");
            renderSidebarSubs(subs);
            showToast(res.subscribed ? "Subscription added" : "Subscription removed");
        };
    }

    const handleReaction = async (type) => {
        if (!state.user) return openModal("authModal");
        const res = await api(`/api/videos/${video.id}/react`, {
            method: "POST",
            body: JSON.stringify({ type })
        });
        document.getElementById("likeCount").textContent = res.likesCount;
        document.getElementById("dislikeCount").textContent = res.dislikesCount;
        document.getElementById("likeBtn").classList.toggle("active", res.userReaction === "LIKE");
        document.getElementById("dislikeBtn").classList.toggle("active", res.userReaction === "DISLIKE");
    };
    document.getElementById("likeBtn").onclick = () => handleReaction("LIKE");
    document.getElementById("dislikeBtn").onclick = () => handleReaction("DISLIKE");

    document.getElementById("commentForm").onsubmit = async (e) => {
        e.preventDefault();
        if (!state.user) return openModal("authModal");
        const input = document.getElementById("commentInput");
        const content = input.value.trim();
        if (!content) return;
        await api(`/api/videos/${video.id}/comments`, {
            method: "POST",
            body: JSON.stringify({ content })
        });
        input.value = "";
        const updated = await api(`/api/videos/${video.id}/comments`);
        renderComments(updated);
        document.getElementById("commentsHeading").textContent = `${updated.length} Comments`;
    };

    watchEl.querySelectorAll(".related-card").forEach(el => {
        el.onclick = () => openWatch(Number(el.dataset.videoId));
    });

    window.scrollTo({ top: 0, behavior: "smooth" });
}

function initCustomVideoPlayer(related, ytId) {
    const container = document.querySelector("#watchView .player-container");
    if (!container) return;

    const playBtn = document.getElementById("ytPlayBtn");
    const playIcon = document.getElementById("ytPlayIcon");
    const progressWrap = document.getElementById("ytProgressWrap");
    const progressFill = document.getElementById("ytProgressFill");
    const progressThumb = document.getElementById("ytProgressThumb");
    const timeLabel = document.getElementById("ytTimeLabel");
    const muteBtn = document.getElementById("ytMuteBtn");
    const volSlider = document.getElementById("ytVolSlider");
    const speedMenu = document.getElementById("ytSpeedMenu");

    const setPlayUi = (playing) => {
        container.classList.toggle("playing", playing);
        playIcon.innerHTML = playing
            ? `<rect x="6" y="5" width="4" height="14" rx="1"/><rect x="14" y="5" width="4" height="14" rx="1"/>`
            : `<polygon points="7,5 19,12 7,19"/>`;
    };

    const setTimeUi = (cur, dur) => {
        const pct = dur > 0 ? (cur / dur) * 100 : 0;
        progressFill.style.width = `${pct}%`;
        progressThumb.style.left = `${pct}%`;
        timeLabel.textContent = `${formatDuration(Math.floor(cur || 0))} / ${formatDuration(Math.floor(dur || 0))}`;
    };

    let adapter;

    if (ytId) {
        let isPlaying = false;
        let ytReady = false;
        let pendingPlay = false;

        const mountYt = () => {
            if (!window.YT || !window.YT.Player) {
                setTimeout(mountYt, 100);
                return;
            }
            activeYtPlayer = new window.YT.Player("ytIframeMount", {
                videoId: ytId,
                width: "100%",
                height: "100%",
                playerVars: { autoplay: 1, controls: 0, rel: 0, modestbranding: 1, playsinline: 1, iv_load_policy: 3, origin: window.location.origin },
                events: {
                    onReady: (ev) => {
                        ytReady = true;
                        setTimeUi(0, ev.target.getDuration());
                        activeYtTimer = setInterval(() => {
                            if (activeYtPlayer?.getCurrentTime) {
                                setTimeUi(activeYtPlayer.getCurrentTime(), activeYtPlayer.getDuration());
                            }
                        }, 300);
                        ev.target.playVideo();
                    },
                    onStateChange: (ev) => {
                        isPlaying = ev.data === window.YT.PlayerState.PLAYING || ev.data === window.YT.PlayerState.BUFFERING;
                        setPlayUi(isPlaying);
                    }
                }
            });
        };
        mountYt();

        adapter = {
            togglePlay: () => {
                if (!ytReady || !activeYtPlayer || typeof activeYtPlayer.playVideo !== "function") {
                    pendingPlay = !pendingPlay;
                    setPlayUi(pendingPlay);
                    return;
                }
                if (isPlaying) {
                    activeYtPlayer.pauseVideo();
                    isPlaying = false;
                    setPlayUi(false);
                } else {
                    activeYtPlayer.playVideo();
                    isPlaying = true;
                    setPlayUi(true);
                }
            },
            seekRatio: (r) => {
                if (!ytReady) return;
                const dur = activeYtPlayer?.getDuration?.() || 0;
                if (dur > 0) activeYtPlayer.seekTo(r * dur, true);
            },
            getTime: () => (ytReady ? (activeYtPlayer?.getCurrentTime?.() || 0) : 0),
            restart: () => { if (ytReady) activeYtPlayer?.seekTo?.(0, true); },
            toggleMute: () => {
                if (!ytReady || !activeYtPlayer) return;
                if (activeYtPlayer.isMuted()) {
                    activeYtPlayer.unMute();
                    volSlider.value = (activeYtPlayer.getVolume() || 100) / 100;
                } else {
                    activeYtPlayer.mute();
                    volSlider.value = 0;
                }
            },
            setVolume: (v) => {
                if (!ytReady || !activeYtPlayer) return;
                activeYtPlayer.setVolume(Math.round(v * 100));
                if (v === 0) activeYtPlayer.mute();
                else activeYtPlayer.unMute();
            },
            setSpeed: (s) => { if (ytReady) activeYtPlayer?.setPlaybackRate?.(s); }
        };

        document.getElementById("ytClickLayer").onclick = () => adapter.togglePlay();
    } else {
        const player = document.getElementById("videoPlayer");
        const syncPlay = () => setPlayUi(!player.paused && !player.ended);
        const syncTime = () => setTimeUi(player.currentTime, player.duration);
        player.onplay = syncPlay;
        player.onpause = syncPlay;
        player.onended = syncPlay;
        player.ontimeupdate = syncTime;
        player.onloadedmetadata = syncTime;

        adapter = {
            togglePlay: () => (player.paused ? player.play().catch(() => {}) : player.pause()),
            seekRatio: (r) => { if (player.duration) player.currentTime = r * player.duration; },
            getTime: () => player.currentTime || 0,
            restart: () => { player.currentTime = 0; },
            toggleMute: () => {
                player.muted = !player.muted;
                volSlider.value = player.muted ? 0 : player.volume;
            },
            setVolume: (v) => {
                player.volume = v;
                player.muted = v === 0;
            },
            setSpeed: (s) => { player.playbackRate = s; }
        };

        player.onclick = () => adapter.togglePlay();
        player.play().catch(() => {});
    }

    playBtn.onclick = () => adapter.togglePlay();

    progressWrap.onclick = (e) => {
        const rect = progressWrap.getBoundingClientRect();
        const ratio = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
        adapter.seekRatio(ratio);
    };

    document.getElementById("ytPrevBtn").onclick = () => {
        if (adapter.getTime() > 3) adapter.restart();
        else if (related.length) openWatch(related[related.length - 1].id);
    };
    document.getElementById("ytNextBtn").onclick = () => {
        if (related.length) openWatch(related[0].id);
    };

    muteBtn.onclick = () => adapter.toggleMute();
    volSlider.oninput = () => adapter.setVolume(Number(volSlider.value));

    document.getElementById("ytCcBtn").onclick = (e) => {
        e.currentTarget.classList.toggle("active");
        showToast(e.currentTarget.classList.contains("active") ? "Captions enabled" : "Captions off");
    };

    document.getElementById("ytSettingsBtn").onclick = (e) => {
        e.stopPropagation();
        speedMenu.classList.toggle("hidden");
        container.classList.toggle("controls-open", !speedMenu.classList.contains("hidden"));
    };

    speedMenu.querySelectorAll(".yt-speed-item").forEach(item => {
        item.onclick = (e) => {
            e.stopPropagation();
            const spd = Number(item.dataset.speed);
            adapter.setSpeed(spd);
            speedMenu.querySelectorAll(".yt-speed-item").forEach(btn => {
                const active = Number(btn.dataset.speed) === spd;
                btn.classList.toggle("active", active);
                btn.lastElementChild.textContent = active ? "✓" : "";
            });
            speedMenu.classList.add("hidden");
            container.classList.remove("controls-open");
            showToast(`Playback speed: ${spd === 1 ? "Normal" : spd + "x"}`);
        };
    });

    document.getElementById("ytFsBtn").onclick = () => {
        if (!document.fullscreenElement) container.requestFullscreen?.();
        else document.exitFullscreen?.();
    };
}

function renderComments(comments) {
    const list = document.getElementById("commentsList");
    if (!comments.length) {
        list.innerHTML = `<p style="color:var(--text-muted);font-size:0.9rem">No comments yet. Be the first to comment!</p>`;
        return;
    }
    list.innerHTML = comments.map(c => `
        <div class="comment-item">
            <span class="avatar avatar-sm" style="background:${escapeHtml(c.avatarColor)}">${escapeHtml(initials(c.displayName))}</span>
            <div class="comment-body">
                <div class="comment-header">
                    <span class="comment-author">@${escapeHtml(c.username)}</span>
                    <span class="comment-time">${timeAgo(c.createdAt)}</span>
                    ${c.owner ? `<button class="comment-delete" data-comment-id="${c.id}">Delete</button>` : ""}
                </div>
                <div class="comment-text">${escapeHtml(c.content)}</div>
            </div>
        </div>
    `).join("");

    list.querySelectorAll(".comment-delete").forEach(btn => {
        btn.onclick = async () => {
            await api(`/api/comments/${btn.dataset.commentId}`, { method: "DELETE" });
            const updated = await api(`/api/videos/${state.currentVideo.id}/comments`);
            renderComments(updated);
            document.getElementById("commentsHeading").textContent = `${updated.length} Comments`;
        };
    });
}

// ---------------- Channel Page ----------------
async function openChannel(channelId, manageMode = false, skipPush = false) {
    showOnlyView("channelView");
    pushRoute(manageMode ? `/?channel=${channelId}&manage=1` : `/?channel=${channelId}`, skipPush);
    const ch = await api(`/api/channels/${channelId}`);
    const el = document.getElementById("channelView");
    el.innerHTML = `
        <div class="channel-header">
            <span class="avatar avatar-xl" style="background:${escapeHtml(ch.avatarColor)}">${escapeHtml(initials(ch.displayName))}</span>
            <div class="channel-header-info">
                <h1>${escapeHtml(ch.displayName)}</h1>
                <div class="channel-meta-line">
                    <strong>@${escapeHtml(ch.username)}</strong> • <span id="chSubCount">${formatSubs(ch.subscriberCount)}</span> • ${ch.videos.length} ${ch.videos.length === 1 ? "video" : "videos"}
                </div>
                <p class="channel-desc">${escapeHtml(ch.description || "More about this channel")}</p>
                <div class="channel-actions">
                    ${ch.owner ? `
                        <button id="customizeChannelBtn" class="channel-pill-btn">Customize channel</button>
                        <button id="manageVideosBtn" class="channel-pill-btn ${manageMode ? "active" : ""}">Manage videos</button>
                        <button id="communityBtn" class="channel-pill-btn">Community</button>
                    ` : `
                        <button id="chSubBtn" class="btn ${ch.subscribed ? "btn-subscribed" : "btn-primary"}">
                            ${ch.subscribed ? "Subscribed" : "Subscribe"}
                        </button>
                    `}
                </div>
            </div>
        </div>

        <div class="channel-tabs">
            <button class="channel-tab ${!manageMode ? "active" : ""}" id="chTabVideos">Videos</button>
            <button class="channel-tab" id="chTabShorts">Shorts</button>
            <button class="channel-tab" id="chTabPosts">Posts</button>
        </div>

        <div id="channelBody"></div>
    `;

    const chSubBtn = document.getElementById("chSubBtn");
    if (chSubBtn) {
        chSubBtn.onclick = async () => {
            if (!state.user) return openModal("authModal");
            const res = await api(`/api/channels/${ch.id}/subscribe`, { method: "POST" });
            chSubBtn.textContent = res.subscribed ? "Subscribed" : "Subscribe";
            chSubBtn.className = `btn ${res.subscribed ? "btn-subscribed" : "btn-primary"}`;
            document.getElementById("chSubCount").textContent = formatSubs(res.subscriberCount);
            const subs = await api("/api/subscriptions");
            renderSidebarSubs(subs);
        };
    }

    if (ch.owner) {
        document.getElementById("customizeChannelBtn").onclick = () => {
            const form = document.getElementById("customizeChannelForm");
            form.displayName.value = ch.displayName || "";
            form.description.value = ch.description || "";
            document.getElementById("customizeChannelError").classList.add("hidden");
            openModal("customizeChannelModal");
        };
        document.getElementById("manageVideosBtn").onclick = () => openChannel(ch.id, !manageMode);
        document.getElementById("communityBtn").onclick = () => showToast("Community posts coming soon!");
    }

    document.getElementById("chTabVideos").onclick = () => openChannel(ch.id, false);
    document.getElementById("chTabShorts").onclick = () => {
        document.querySelectorAll(".channel-tab").forEach(t => t.classList.remove("active"));
        document.getElementById("chTabShorts").classList.add("active");
        const shorts = ch.videos.filter(v => v.durationSeconds > 0 && v.durationSeconds <= 60);
        renderChannelGrid(ch, shorts, "No Shorts under 60 seconds yet.");
    };
    document.getElementById("chTabPosts").onclick = () => {
        document.querySelectorAll(".channel-tab").forEach(t => t.classList.remove("active"));
        document.getElementById("chTabPosts").classList.add("active");
        document.getElementById("channelBody").innerHTML = `<div class="empty-state"><h3>No community posts yet</h3></div>`;
    };

    if (manageMode && ch.owner) {
        renderManageVideosTable(ch);
    } else {
        renderChannelGrid(ch, ch.videos, "No videos uploaded yet.");
    }
}

function renderChannelGrid(ch, videos, emptyMsg) {
    const body = document.getElementById("channelBody");
    if (!videos.length) {
        body.innerHTML = `<div class="empty-state"><h3>${escapeHtml(emptyMsg)}</h3></div>`;
        return;
    }
    body.innerHTML = `<div id="channelVideosGrid" class="video-grid"></div>`;
    const grid = document.getElementById("channelVideosGrid");
    grid.innerHTML = videos.map(v => `
        <article class="video-card" data-video-id="${v.id}">
            <div class="thumb-wrap">
                <img src="${escapeHtml(v.thumbnailUrl)}" alt="${escapeHtml(v.title)}" loading="lazy">
                ${durationBadgeHtml(v.durationSeconds)}
            </div>
            <div class="card-text">
                <div class="card-title-row">
                    <div class="card-title">${escapeHtml(v.title)}</div>
                    <button class="card-dots" data-menu-video-id="${v.id}" title="More actions">⋮</button>
                </div>
                <div class="card-stats">${formatViews(v.viewsCount)} views • ${timeAgo(v.createdAt)}</div>
            </div>
        </article>
    `).join("");

    grid.querySelectorAll(".video-card").forEach(card => {
        card.onclick = () => openWatch(Number(card.dataset.videoId));
    });
    grid.querySelectorAll("[data-menu-video-id]").forEach(btn => {
        btn.onclick = (e) => {
            e.stopPropagation();
            const vid = videos.find(x => x.id === Number(btn.dataset.menuVideoId));
            if (vid) openCardContextMenu(e, vid, () => openChannel(ch.id, false));
        };
    });
}

function renderManageVideosTable(ch) {
    const body = document.getElementById("channelBody");
    if (!ch.videos.length) {
        body.innerHTML = `<div class="empty-state"><h3>No videos to manage</h3><p>Click + Create in the top bar to upload your first video.</p></div>`;
        return;
    }
    body.innerHTML = `
        <div class="manage-table">
            ${ch.videos.map(v => `
                <div class="manage-row">
                    <div class="manage-thumb" data-video-id="${v.id}">
                        <img src="${escapeHtml(v.thumbnailUrl)}" alt="${escapeHtml(v.title)}">
                    </div>
                    <div class="manage-info">
                        <div class="manage-title" data-video-id="${v.id}">${escapeHtml(v.title)}</div>
                        <div class="manage-sub">${escapeHtml(v.category)} • ${formatViews(v.viewsCount)} views • ${timeAgo(v.createdAt)}</div>
                    </div>
                    <div class="manage-btns">
                        <button class="btn btn-secondary btn-sm m-edit-btn" data-video-id="${v.id}">Edit</button>
                        <button class="btn btn-danger btn-sm m-del-btn" data-video-id="${v.id}">Delete</button>
                    </div>
                </div>
            `).join("")}
        </div>
    `;
    body.querySelectorAll(".manage-thumb, .manage-title").forEach(el => {
        el.onclick = () => openWatch(Number(el.dataset.videoId));
    });
    body.querySelectorAll(".m-edit-btn").forEach(btn => {
        btn.onclick = () => {
            const vid = ch.videos.find(x => x.id === Number(btn.dataset.videoId));
            if (vid) openEditModal(vid, () => openChannel(ch.id, true));
        };
    });
    body.querySelectorAll(".m-del-btn").forEach(btn => {
        btn.onclick = async () => {
            if (!confirm("Delete this video permanently?")) return;
            try {
                await api(`/api/videos/${btn.dataset.videoId}`, { method: "DELETE" });
                showToast("Video deleted");
                openChannel(ch.id, true);
            } catch (ex) {
                showToast(ex.message);
            }
        };
    });
}

let onEditSuccess = null;
function openEditModal(video, callback) {
    onEditSuccess = callback;
    const form = document.getElementById("editForm");
    form.videoId.value = video.id;
    form.title.value = video.title || "";
    form.description.value = video.description || "";
    form.category.value = video.category || "General";
    form.durationSeconds.value = video.durationSeconds || 0;
    const isExternal = video.streamUrl && !video.streamUrl.startsWith("/api/videos/");
    document.getElementById("editUrlWrap").classList.toggle("hidden", !isExternal);
    form.externalVideoUrl.value = isExternal ? video.streamUrl : "";
    document.getElementById("editError").classList.add("hidden");
    openModal("editModal");
}

// ---------------- Modals & Events ----------------
function openModal(id) { document.getElementById(id).classList.remove("hidden"); }
function closeModal(id) { document.getElementById(id).classList.add("hidden"); }

function setupEvents() {
    document.querySelectorAll("[data-close]").forEach(el => {
        el.onclick = () => closeModal(el.dataset.close);
    });

    document.getElementById("menuToggleBtn").onclick = () => {
        document.getElementById("sidebar").classList.toggle("collapsed");
    };

    document.getElementById("logoLink").onclick = (e) => {
        e.preventDefault();
        state.activeCategory = "All";
        state.searchQuery = "";
        document.getElementById("searchInput").value = "";
        renderCategories();
        loadHome();
    };

    document.getElementById("searchForm").onsubmit = (e) => {
        e.preventDefault();
        state.searchQuery = document.getElementById("searchInput").value.trim();
        loadHome();
    };

    document.getElementById("voiceSearchBtn").onclick = () => {
        const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
        if (!SpeechRecognition) {
            showToast("Voice search is not supported in this browser");
            return;
        }
        const rec = new SpeechRecognition();
        rec.lang = "en-US";
        showToast("Listening...");
        rec.onresult = (e) => {
            const text = e.results[0][0].transcript;
            document.getElementById("searchInput").value = text;
            state.searchQuery = text;
            loadHome();
        };
        rec.start();
    };

    document.getElementById("notifBtn").onclick = () => {
        showToast("All caught up! New videos appear in Subscriptions.");
    };

    document.getElementById("catScrollRight").onclick = () => {
        document.getElementById("categoryBar").scrollBy({ left: 260, behavior: "smooth" });
    };

    document.getElementById("themeToggleBtn").onclick = () => {
        const html = document.documentElement;
        html.dataset.theme = html.dataset.theme === "dark" ? "light" : "dark";
    };

    document.querySelectorAll(".side-item[data-view]").forEach(btn => {
        btn.onclick = () => {
            const view = btn.dataset.view;
            state.searchQuery = "";
            if (view === "home") loadHome("latest");
            else if (view === "popular") loadHome("popular");
            else if (view === "subscriptions") loadAuthFeed("subscriptions", "/api/subscriptions/feed", "Subscriptions", "Subscribe to channels to see their latest videos here.");
            else if (view === "history") loadAuthFeed("history", "/api/history", "Watch history", "Videos you watch will appear here.");
            else if (view === "liked") loadAuthFeed("liked", "/api/liked", "Liked videos & Playlists", "Videos you like will appear here.");
            else if (view === "watchlater") loadWatchLater();
        };
    });

    document.querySelectorAll(".side-item[data-category-jump]").forEach(btn => {
        btn.onclick = () => {
            state.activeCategory = btn.dataset.categoryJump;
            state.searchQuery = "";
            renderCategories();
            loadHome();
        };
    });

    // Auth Tabs
    const tabLogin = document.getElementById("tabLogin");
    const tabRegister = document.getElementById("tabRegister");
    const loginForm = document.getElementById("loginForm");
    const registerForm = document.getElementById("registerForm");

    tabLogin.onclick = () => {
        tabLogin.classList.add("active");
        tabRegister.classList.remove("active");
        loginForm.classList.remove("hidden");
        registerForm.classList.add("hidden");
        document.getElementById("authModalTitle").textContent = "Sign In";
    };
    tabRegister.onclick = () => {
        tabRegister.classList.add("active");
        tabLogin.classList.remove("active");
        registerForm.classList.remove("hidden");
        loginForm.classList.add("hidden");
        document.getElementById("authModalTitle").textContent = "Create Account";
    };

    document.getElementById("fillDemoBtn").onclick = () => {
        loginForm.usernameOrEmail.value = "demo";
        loginForm.password.value = "password123";
    };

    loginForm.onsubmit = async (e) => {
        e.preventDefault();
        const err = document.getElementById("loginError");
        err.classList.add("hidden");
        try {
            const res = await api("/api/auth/login", {
                method: "POST",
                body: JSON.stringify({
                    usernameOrEmail: loginForm.usernameOrEmail.value,
                    password: loginForm.password.value
                })
            });
            state.token = res.token;
            localStorage.setItem("yt_token", res.token);
            closeModal("authModal");
            await loadCurrentUser();
            showToast(`Welcome back, ${res.user.displayName}!`);
        } catch (ex) {
            err.textContent = ex.message;
            err.classList.remove("hidden");
        }
    };

    registerForm.onsubmit = async (e) => {
        e.preventDefault();
        const err = document.getElementById("registerError");
        err.classList.add("hidden");
        try {
            const res = await api("/api/auth/register", {
                method: "POST",
                body: JSON.stringify({
                    username: registerForm.username.value,
                    displayName: registerForm.displayName.value,
                    email: registerForm.email.value,
                    password: registerForm.password.value
                })
            });
            state.token = res.token;
            localStorage.setItem("yt_token", res.token);
            closeModal("authModal");
            await loadCurrentUser();
            showToast(`Account created! Welcome, ${res.user.displayName}`);
        } catch (ex) {
            err.textContent = ex.message;
            err.classList.remove("hidden");
        }
    };

    // Upload Modal
    document.getElementById("uploadOpenBtn").onclick = () => {
        if (!state.user) {
            openModal("authModal");
            showToast("Sign in to upload videos");
            return;
        }
        openModal("uploadModal");
    };

    const durStatus = document.getElementById("uploadDurationStatus");
    const durField = document.querySelector('#uploadForm input[name="durationSeconds"]');
    const titleField = document.querySelector('#uploadForm input[name="title"]');

    document.getElementById("videoFileInput").onchange = (e) => {
        const file = e.target.files[0];
        if (!file) return;
        durStatus.textContent = "Detecting duration...";
        durStatus.classList.remove("hidden");
        const tempVideo = document.createElement("video");
        tempVideo.preload = "metadata";
        tempVideo.onloadedmetadata = () => {
            URL.revokeObjectURL(tempVideo.src);
            if (!isNaN(tempVideo.duration) && tempVideo.duration > 0) {
                const sec = Math.round(tempVideo.duration);
                durField.value = sec;
                durStatus.textContent = `Detected duration: ${formatDuration(sec)}`;
            }
        };
        tempVideo.src = URL.createObjectURL(file);
    };

    const urlInput = document.querySelector('#uploadForm input[name="externalVideoUrl"]');
    let resolveTimer;
    const triggerUrlDetect = () => {
        clearTimeout(resolveTimer);
        const val = urlInput.value.trim();
        durField.value = "0";
        if (!val) {
            durStatus.classList.add("hidden");
            return;
        }
        resolveTimer = setTimeout(async () => {
            if (extractYoutubeId(val)) {
                durStatus.textContent = "Detecting video duration...";
                durStatus.classList.remove("hidden");
                try {
                    const meta = await api(`/api/videos/resolve-url?url=${encodeURIComponent(val)}`);
                    if (meta.durationSeconds > 0) {
                        durField.value = meta.durationSeconds;
                        durStatus.textContent = `Detected duration: ${formatDuration(meta.durationSeconds)}`;
                    } else {
                        durStatus.classList.add("hidden");
                    }
                    if (!titleField.value.trim() && meta.title) titleField.value = meta.title;
                } catch {
                    durStatus.classList.add("hidden");
                }
            } else if (/^https?:\/\/.+\.(mp4|webm|ogg|mov)(\?.*)?$/i.test(val)) {
                durStatus.textContent = "Detecting video duration...";
                durStatus.classList.remove("hidden");
                const tempVideo = document.createElement("video");
                tempVideo.preload = "metadata";
                tempVideo.onloadedmetadata = () => {
                    if (!isNaN(tempVideo.duration) && tempVideo.duration > 0) {
                        const sec = Math.round(tempVideo.duration);
                        durField.value = sec;
                        durStatus.textContent = `Detected duration: ${formatDuration(sec)}`;
                    }
                };
                tempVideo.onerror = () => durStatus.classList.add("hidden");
                tempVideo.src = val;
            }
        }, 250);
    };
    urlInput.oninput = triggerUrlDetect;
    urlInput.onpaste = () => setTimeout(triggerUrlDetect, 50);

    document.getElementById("uploadForm").onsubmit = async (e) => {
        e.preventDefault();
        const form = e.target;
        const err = document.getElementById("uploadError");
        const submitBtn = document.getElementById("uploadSubmitBtn");
        err.classList.add("hidden");
        submitBtn.disabled = true;
        submitBtn.textContent = "Uploading...";
        try {
            const formData = new FormData();
            formData.append("title", form.title.value.trim());
            formData.append("description", form.description.value.trim());
            formData.append("category", form.category.value);
            formData.append("durationSeconds", form.durationSeconds.value || "0");
            if (form.videoFile.files[0]) {
                formData.append("videoFile", form.videoFile.files[0]);
            }
            if (form.externalVideoUrl.value.trim()) {
                formData.append("externalVideoUrl", form.externalVideoUrl.value.trim());
            }
            if (form.thumbnailFile.files[0]) {
                formData.append("thumbnailFile", form.thumbnailFile.files[0]);
            }
            const created = await api("/api/videos", { method: "POST", body: formData });
            form.reset();
            durField.value = "0";
            durStatus.classList.add("hidden");
            closeModal("uploadModal");
            showToast("Video published!");
            if (!document.getElementById("channelView").classList.contains("hidden") && state.user) {
                openChannel(state.user.id, false, true);
            } else {
                loadHome("latest", true);
            }
        } catch (ex) {
            err.textContent = ex.message;
            err.classList.remove("hidden");
        } finally {
            submitBtn.disabled = false;
            submitBtn.textContent = "Publish Video";
        }
    };

    document.getElementById("editForm").onsubmit = async (e) => {
        e.preventDefault();
        const form = e.target;
        const err = document.getElementById("editError");
        const submitBtn = document.getElementById("editSubmitBtn");
        err.classList.add("hidden");
        submitBtn.disabled = true;
        submitBtn.textContent = "Saving...";
        try {
            const payload = {
                title: form.title.value.trim(),
                description: form.description.value.trim(),
                category: form.category.value,
                durationSeconds: Number(form.durationSeconds.value) || 0,
                externalVideoUrl: form.externalVideoUrl.value.trim() || null
            };
            await api(`/api/videos/${form.videoId.value}`, {
                method: "PUT",
                body: JSON.stringify(payload)
            });
            closeModal("editModal");
            showToast("Video updated!");
            if (onEditSuccess) onEditSuccess();
        } catch (ex) {
            err.textContent = ex.message;
            err.classList.remove("hidden");
        } finally {
            submitBtn.disabled = false;
            submitBtn.textContent = "Save Changes";
        }
    };

    document.getElementById("customizeChannelForm").onsubmit = async (e) => {
        e.preventDefault();
        const form = e.target;
        const err = document.getElementById("customizeChannelError");
        err.classList.add("hidden");
        try {
            const updated = await api("/api/channels/me", {
                method: "PUT",
                body: JSON.stringify({
                    displayName: form.displayName.value.trim(),
                    description: form.description.value.trim()
                })
            });
            closeModal("customizeChannelModal");
            await loadCurrentUser();
            showToast("Channel updated!");
            openChannel(updated.id, false);
        } catch (ex) {
            err.textContent = ex.message;
            err.classList.remove("hidden");
        }
    };

    document.addEventListener("click", () => closeCardContextMenu());
    window.addEventListener("scroll", () => closeCardContextMenu(), true);
}

// ---------------- URL Router & Init ----------------
async function routeFromUrl() {
    const params = new URLSearchParams(window.location.search);
    const videoId = params.get("v");
    const channelId = params.get("channel");
    const view = params.get("view");

    if (videoId) {
        await openWatch(Number(videoId), true);
        return;
    }
    if (channelId) {
        await openChannel(Number(channelId), params.get("manage") === "1", true);
        return;
    }
    if (view === "subscriptions") {
        await loadAuthFeed("subscriptions", "/api/subscriptions/feed", "Subscriptions", "Subscribe to channels to see their latest videos here.", true);
        return;
    }
    if (view === "history") {
        await loadAuthFeed("history", "/api/history", "Watch history", "Videos you watch will appear here.", true);
        return;
    }
    if (view === "liked") {
        await loadAuthFeed("liked", "/api/liked", "Liked videos & Playlists", "Videos you like will appear here.", true);
        return;
    }
    if (view === "watchlater") {
        await loadWatchLater(true);
        return;
    }

    state.searchQuery = params.get("q") || "";
    state.activeCategory = params.get("category") || "All";
    document.getElementById("searchInput").value = state.searchQuery;
    renderCategories();
    await loadHome(view === "popular" ? "popular" : "latest", true);
}

window.addEventListener("popstate", () => {
    closeCardContextMenu();
    routeFromUrl();
});

(async function init() {
    renderCategories();
    setupEvents();
    await loadCurrentUser();
    await routeFromUrl();
})();
