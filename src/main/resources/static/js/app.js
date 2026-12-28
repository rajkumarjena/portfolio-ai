// app.js - core, site-wide behaviour loaded once in the master layout
// (CONSISTENCY.md 3): mobile sidebar toggle, Lucide icon rendering, logout,
// active-link highlighting and a session-expiry safety net.
(function () {
    'use strict';

    // Render any <i data-lucide="..."> placeholders (layout + page content).
    function renderIcons() {
        if (window.lucide && typeof window.lucide.createIcons === 'function') {
            window.lucide.createIcons();
        }
    }

    // Highlight the sidebar link for the page currently open.
    function markActiveLink() {
        var here = window.location.pathname || '/';
        document.querySelectorAll('.sidebar-nav .nav-link').forEach(function (link) {
            var target = link.getAttribute('href');
            var active = target === here;
            link.classList.toggle('active', active);
            // ADMIN_V3: links now live inside collapsible tree groups -
            // expand the group that contains the current page, otherwise
            // the highlighted link would be hidden.
            // FIX_INCOME_V3: open every tree above the link, including the
            // Fixed Income parent of the EPF / PPF sub-trees.
            if (active && link.closest) {
                var group = link.closest('.nav-tree');
                while (group) {
                    if (!group.open) group.open = true;
                    group = group.parentElement
                        ? group.parentElement.closest('.nav-tree') : null;
                }
            }
        });
    }

    // BACKUP.md 4/5: the site-wide maintenance warning. Every page (signed-in
    // and signed-out screens alike) polls the public status endpoint, so the
    // banner appears the moment an admin starts a backup/refresh and vanishes
    // by itself when the process is over.
    var maintenanceTimer = null;

    function applyMaintenance(state) {
        var banner = document.getElementById('maintBanner');
        if (!banner) return;
        var visible = !!(state && state.active);
        banner.classList.toggle('visible', visible);
        var text = document.getElementById('maintBannerText');
        if (text && state && state.message) {
            text.textContent = state.message;
        }
        // Keep the sticky topbar/sidebar below the banner while it shows.
        document.documentElement.style.setProperty('--maint-banner-h',
            visible ? (banner.offsetHeight || 0) + 'px' : '0px');
    }

    function pollMaintenance() {
        return fetch('/api/maintenance/status', { cache: 'no-store' })
            .then(function (res) { return res.ok ? res.json() : null; })
            .then(function (state) { if (state) applyMaintenance(state); return state; })
            .catch(function () { /* transient failure - keep the last state */ return null; });
    }

    function startMaintenancePolling() {
        if (maintenanceTimer) return;
        pollMaintenance();
        maintenanceTimer = setInterval(pollMaintenance, 3000);
        window.addEventListener('resize', function () {
            var banner = document.getElementById('maintBanner');
            if (banner && banner.classList.contains('visible')) {
                document.documentElement.style.setProperty('--maint-banner-h',
                    (banner.offsetHeight || 0) + 'px');
            }
        });
    }

    async function logout() {
        try {
            await fetch('/logout', { method: 'POST' });
        } finally {
            window.invalidateCsrfToken && window.invalidateCsrfToken();
            window.location.href = '/login.html?logout=1';
        }
    }

    // AUTH: 5-minute inactivity auto-logout (keep in sync with
    // IdleTimeoutFilter.java). Activity means a real user action on an open
    // page (mouse, keyboard, touch, scroll). Background status polls do not
    // count. While the user is active the page pings the server, so a long
    // form entry does not look idle on the server. Tabs share the last
    // activity time, so an idle tab does not sign out an active one.
    var IDLE_TIMEOUT_MS = 5 * 60 * 1000;
    var ACTIVITY_PING_MS = 30 * 1000; // tell the server at most every 30 s
    var ACTIVITY_KEY = 'portfolio.lastActivityAt';
    var lastActivityAt = 0;
    var lastPingAt = 0;
    var signingOut = false;

    function readSharedActivity() {
        try {
            var value = Number(window.localStorage.getItem(ACTIVITY_KEY));
            return isFinite(value) ? value : 0;
        } catch (e) {
            return 0;
        }
    }

    function writeSharedActivity(at) {
        try {
            window.localStorage.setItem(ACTIVITY_KEY, String(at));
        } catch (e) {
            // Storage blocked - this tab still tracks its own activity.
        }
    }

    function onIdleTimeout() {
        if (signingOut) return;
        signingOut = true;
        fetch('/logout', { method: 'POST' })
            .catch(function () { /* session may already be gone */ })
            .finally(function () {
                window.invalidateCsrfToken && window.invalidateCsrfToken();
                window.location.href = '/login.html?timeout=1';
            });
    }

    function pingServer() {
        var now = Date.now();
        if (now - lastPingAt < ACTIVITY_PING_MS) return;
        lastPingAt = now;
        fetch('/api/auth/activity', { cache: 'no-store' })
            .then(function (res) {
                if (res.status === 401) {
                    window.location.href = '/login.html?expired=1&next='
                        + encodeURIComponent(window.location.pathname + window.location.search);
                }
            })
            .catch(function () { /* network trouble is not a logout */ });
    }

    function checkIdle() {
        if (signingOut) return;
        var shared = readSharedActivity();
        if (shared > lastActivityAt) lastActivityAt = shared;
        if (Date.now() - lastActivityAt >= IDLE_TIMEOUT_MS) {
            onIdleTimeout();
        }
    }

    function noteUserActivity() {
        if (signingOut) return;
        var now = Date.now();
        // Throttle the storage write only; the activity itself always counts.
        if (now - lastActivityAt >= 1000) {
            lastActivityAt = now;
            writeSharedActivity(now);
        }
        pingServer();
    }

    function startIdleLogout() {
        if (!window.APP_USER_ROLE) return; // guest screens have no session
        var now = Date.now();
        lastActivityAt = now;
        lastPingAt = now;
        writeSharedActivity(now);
        ['mousemove', 'mousedown', 'keydown', 'touchstart', 'scroll', 'click', 'input']
            .forEach(function (name) {
                document.addEventListener(name, noteUserActivity, { passive: true });
            });
        setInterval(checkIdle, 5000);
        document.addEventListener('visibilitychange', function () {
            if (!document.hidden) checkIdle();
        });
    }

    // BONDBP_V6 v6.1: widget tiles zoom with `transform: scale(2)`
    // (components.css). Keep the zoomed tile inside the widget panel by
    // picking its transform-origin from where it currently sits: the
    // rightmost tile must grow leftwards, otherwise it would overflow the
    // page horizontally. Runs on delegation, so every widget card - the
    // Bonds tile today, the FD/MF/Shares tiles next - gets it for free.
    var WIDGET_ZOOM = 2; // keep in sync with .widget-card:hover scale()

    function setWidgetOrigin(tile) {
        var panel = tile.closest && tile.closest('.widget-panel');
        if (!panel) return;
        var r = tile.getBoundingClientRect();
        var p = panel.getBoundingClientRect();
        var grown = r.width * WIDGET_ZOOM;
        var origin = 'left';
        if (r.left + grown > p.right + 1) {
            origin = (r.right - grown >= p.left - 1) ? 'right' : 'center';
        }
        tile.style.transformOrigin = origin + ' top';
    }

    function widgetTileOf(event) {
        var target = event.target;
        return target && target.closest ? target.closest('.widget-card') : null;
    }

    document.addEventListener('mouseover', function (event) {
        var tile = widgetTileOf(event);
        if (tile) setWidgetOrigin(tile);
    });

    document.addEventListener('focusin', function (event) {
        var tile = widgetTileOf(event);
        if (tile) setWidgetOrigin(tile);
    });

    document.addEventListener('DOMContentLoaded', function () {
        var toggle = document.getElementById('menuToggle');
        var sidebar = document.getElementById('sidebar');
        if (toggle && sidebar) {
            toggle.addEventListener('click', function () {
                sidebar.classList.toggle('open');
            });
        }

        var topbarTitle = document.querySelector('.topbar-title');
        if (topbarTitle) {
            topbarTitle.textContent = document.title.replace(/\s*\|\s*Portfolio\s*$/, '');
        }

        markActiveLink();
        renderIcons();
        startMaintenancePolling();
        startIdleLogout();
    });

    // MFR_V10 4: numbered page controls for a table that shows one page at a
    // time. `container` is the .pagination element, `onGo(page)` receives the
    // page the user asked for. Only a window around the current page is drawn,
    // so a report of hundreds of pages still fits on one line.
    function pager(container, options) {
        if (!container) return;
        var page = Math.max(1, (options && options.page) || 1);
        var pages = Math.max(1, (options && options.pages) || 1);
        var onGo = (options && options.onGo) || function () {};
        if (pages <= 1) {
            container.innerHTML = '';
            return;
        }
        var numbers = [];
        for (var n = 1; n <= pages; n++) {
            if (n === 1 || n === pages || Math.abs(n - page) <= 2) numbers.push(n);
        }
        var html = '<button type="button" data-page="' + (page - 1) + '"'
            + (page <= 1 ? ' disabled' : '') + '>Prev</button>';
        var previous = 0;
        numbers.forEach(function (n) {
            if (previous && n - previous > 1) html += '<span class="pager-gap">…</span>';
            html += '<button type="button" data-page="' + n + '"'
                + (n === page ? ' class="active"' : '') + '>' + n + '</button>';
            previous = n;
        });
        html += '<button type="button" data-page="' + (page + 1) + '"'
            + (page >= pages ? ' disabled' : '') + '>Next</button>';
        container.innerHTML = html;
        container.querySelectorAll('button[data-page]').forEach(function (button) {
            button.addEventListener('click', function () {
                var target = parseInt(button.dataset.page, 10);
                if (target >= 1 && target <= pages && target !== page) onGo(target);
            });
        });
    }

    // Expose for inline handlers in the layout / templates.
    window.App = {
        logout: logout,
        renderIcons: renderIcons,
        pollMaintenance: pollMaintenance,
        applyMaintenance: applyMaintenance,
        pager: pager
    };
})();
