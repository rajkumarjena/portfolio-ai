// SHARE_V6: Review Market Price Feed (Supervisor or Admin only).
// Shows only price updates that are not accepted or rejected yet. Each row
// can be accepted (tick) or rejected (cross); Accept All and Reject All handle
// every pending row at once. Accepting updates the Market Share Price Feed for
// all clients; rejecting marks the request rejected and keeps the old price.
(function () {
    'use strict';

    const byId = id => document.getElementById(id);
    const esc = s => String(s == null ? '' : s)
        .replace(/&/g, '&amp;').replace(/</g, '&lt;')
        .replace(/>/g, '&gt;').replace(/"/g, '&quot;');

    const fmtInput = v => (v === null || v === undefined || v === '')
        ? '' : Number(v).toLocaleString('en-IN', { maximumFractionDigits: 4 });
    const fmtDate = v => {
        if (!v) return '';
        const parts = String(v).slice(0, 10).split('-');
        return parts.length === 3 ? parts[2] + '-' + parts[1] + '-' + parts[0] : String(v);
    };

    function banner(text, error) {
        const el = byId('rvBanner');
        if (!el) return;
        el.textContent = text;
        el.className = 'status-banner ' + (error ? 'banner-RED' : 'banner-GREEN');
        el.style.display = 'block';
        el.scrollIntoView({ block: 'nearest' });
    }

    function showError(text) {
        const el = byId('rvError');
        if (!el) return;
        el.textContent = text;
        el.style.display = 'block';
    }

    function clearError() {
        const el = byId('rvError');
        if (!el) return;
        el.textContent = '';
        el.style.display = 'none';
    }

    function rowHtml(row) {
        return `<tr data-isin="${esc(row.isin || '')}" data-client-id="${esc(row.clientId)}">
            <td><input class="sh-isin rv-isin" type="text" value="${esc(row.isin || '')}" disabled aria-label="ISIN"></td>
            <td><input class="sh-desc rv-desc" type="text" value="${esc(row.description || '')}" disabled title="${esc(row.description || '')}" aria-label="ISIN description"></td>
            <td><input class="sh-num rv-price" type="text" value="${esc(fmtInput(row.marketPrice))}" disabled aria-label="Updated market price"></td>
            <td class="mp-date">${esc(fmtDate(row.lastUpdateDate))}</td>
            <td class="mp-date">${esc(fmtDate(row.newDate))}</td>
            <td><button type="button" class="small good rv-accept" title="Accept" aria-label="Accept price">&#10003;</button></td>
            <td><button type="button" class="small danger rv-reject" title="Reject" aria-label="Reject price">&#10005;</button></td>
        </tr>`;
    }

    let rowCount = 0;

    function render(rows) {
        const tbody = byId('rvGrid').querySelector('tbody');
        const list = rows || [];
        rowCount = list.length;
        tbody.innerHTML = list.length
            ? list.map(rowHtml).join('')
            : '<tr class="rv-empty"><td colspan="7" class="hint">No market price updates are waiting for review.</td></tr>';
        const acceptAll = byId('rvAcceptAll');
        const rejectAll = byId('rvRejectAll');
        if (acceptAll) acceptAll.disabled = !list.length;
        if (rejectAll) rejectAll.disabled = !list.length;
        applyVisibility();
    }

    function applyVisibility() {
        const tbody = byId('rvGrid').querySelector('tbody');
        const filterEl = byId('rvFilter');
        const q = (filterEl ? filterEl.value : '').trim().toLowerCase();
        const useFilter = q.length >= 3;
        const data = Array.from(tbody.querySelectorAll('tr[data-isin]'));
        let visible = 0;
        data.forEach(tr => {
            const isin = (tr.querySelector('.rv-isin').value || '').toLowerCase();
            const desc = (tr.querySelector('.rv-desc').value || '').toLowerCase();
            const match = !useFilter || isin.includes(q) || desc.includes(q);
            tr.style.display = match ? '' : 'none';
            if (match) visible++;
        });
        let empty = tbody.querySelector('tr.rv-filter-empty');
        if (data.length && !visible) {
            if (!empty) {
                empty = document.createElement('tr');
                empty.className = 'rv-filter-empty';
                empty.innerHTML = '<td colspan="7" class="hint">No records match the filter.</td>';
                tbody.appendChild(empty);
            }
            empty.style.display = '';
        } else if (empty) {
            empty.remove();
        }
    }

    async function load() {
        render(await Api.get('/api/shares/market-prices/review'));
    }

    async function resolveRow(tr, action) {
        clearError();
        const isin = tr.dataset.isin;
        const clientId = tr.dataset.clientId;
        const verb = action === 'accept' ? 'Accept' : 'Reject';
        if (!window.confirm(verb + ' the updated market price for ' + isin + '?')) return;
        try {
            const rows = await Api.post('/api/shares/market-prices/review/'
                + encodeURIComponent(isin) + '/' + encodeURIComponent(clientId) + '/' + action);
            render(rows);
            banner(action === 'accept'
                ? 'Market price accepted and updated for all users.'
                : 'Market price update rejected.', false);
        } catch (err) {
            banner(err.message, true);
        }
    }

    async function resolveAll(action) {
        clearError();
        if (!rowCount) {
            banner('There are no pending market price updates.', true);
            return;
        }
        const verb = action === 'accept' ? 'Accept' : 'Reject';
        if (!window.confirm(verb + ' all ' + rowCount + ' pending market price updates?')) return;
        try {
            const rows = await Api.post('/api/shares/market-prices/review/'
                + (action === 'accept' ? 'accept-all' : 'reject-all'));
            render(rows);
            banner(action === 'accept'
                ? 'All market price updates accepted and updated for all users.'
                : 'All market price updates rejected.', false);
        } catch (err) {
            banner(err.message, true);
        }
    }

    function setup() {
        const grid = byId('rvGrid');
        if (!grid) return;
        const tbody = grid.querySelector('tbody');

        tbody.addEventListener('click', e => {
            const tr = e.target.closest('tr[data-isin]');
            if (!tr) return;
            if (e.target.closest('.rv-accept')) {
                resolveRow(tr, 'accept');
            } else if (e.target.closest('.rv-reject')) {
                resolveRow(tr, 'reject');
            }
        });

        const filterEl = byId('rvFilter');
        if (filterEl) filterEl.addEventListener('input', applyVisibility);

        byId('rvAcceptAll').addEventListener('click', () => {
            resolveAll('accept');
        });
        byId('rvRejectAll').addEventListener('click', () => {
            resolveAll('reject');
        });

        load().catch(err => banner(err.message, true));
    }

    document.addEventListener('DOMContentLoaded', setup);
})();
