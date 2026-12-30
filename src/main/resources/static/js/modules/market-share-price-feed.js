// SHARE_V6: Market Share Price Feed.
// Shows every ISIN in the system. The Market Price column is editable for the
// signed-in client; saving a changed price sends it to Review Market Price
// Feed. The client sees their own pending price in a light yellow row until a
// Supervisor or Admin accepts or rejects it. The filter box narrows the grid
// by ISIN or ISIN Description when at least 3 characters are typed.
(function () {
    'use strict';

    const byId = id => document.getElementById(id);
    const esc = s => String(s == null ? '' : s)
        .replace(/&/g, '&amp;').replace(/</g, '&lt;')
        .replace(/>/g, '&gt;').replace(/"/g, '&quot;');

    const parseNum = v => {
        if (v === null || v === undefined) return null;
        const s = String(v).replace(/,/g, '').trim();
        if (s === '') return null;
        const n = Number(s);
        return isFinite(n) ? n : NaN;
    };
    const fmtInput = v => (v === null || v === undefined || v === '')
        ? '' : Number(v).toLocaleString('en-IN', { maximumFractionDigits: 4 });

    function banner(text, error) {
        const el = byId('mpBanner');
        if (!el) return;
        el.textContent = text;
        el.className = 'status-banner ' + (error ? 'banner-RED' : 'banner-GREEN');
        el.style.display = 'block';
        el.scrollIntoView({ block: 'nearest' });
    }

    function showError(text, field) {
        const el = byId('mpError');
        if (!el) return;
        el.textContent = text;
        el.style.display = 'block';
        if (field && !field.disabled) field.focus();
    }

    function clearError() {
        const el = byId('mpError');
        if (!el) return;
        el.textContent = '';
        el.style.display = 'none';
    }

    function rowHtml(row) {
        const pending = !!row.pending;
        return `<tr data-isin="${esc(row.isin || '')}" data-pending="${pending ? '1' : '0'}"
                    class="${pending ? 'mp-pending' : ''}">
            <td><input class="sh-isin mp-isin" type="text" value="${esc(row.isin || '')}" disabled aria-label="ISIN"></td>
            <td><input class="sh-desc mp-desc" type="text" value="${esc(row.description || '')}" disabled title="${esc(row.description || '')}" aria-label="ISIN description"></td>
            <td><input class="sh-num mp-price" type="text" inputmode="decimal" value="${esc(fmtInput(row.marketPrice))}" aria-label="Market price"></td>
        </tr>`;
    }

    function render(rows) {
        const tbody = byId('mpGrid').querySelector('tbody');
        const list = rows || [];
        tbody.innerHTML = list.length
            ? list.map(rowHtml).join('')
            : '<tr class="mp-empty"><td colspan="3" class="hint">No market share prices available.</td></tr>';
        applyVisibility();
    }

    function applyVisibility() {
        const tbody = byId('mpGrid').querySelector('tbody');
        const filterEl = byId('mpFilter');
        const q = (filterEl ? filterEl.value : '').trim().toLowerCase();
        const useFilter = q.length >= 3;
        const data = Array.from(tbody.querySelectorAll('tr[data-isin]'));
        let visible = 0;
        data.forEach(tr => {
            const isin = (tr.querySelector('.mp-isin').value || '').toLowerCase();
            const desc = (tr.querySelector('.mp-desc').value || '').toLowerCase();
            const match = !useFilter || isin.includes(q) || desc.includes(q);
            tr.style.display = match ? '' : 'none';
            if (match) visible++;
        });
        let empty = tbody.querySelector('tr.mp-filter-empty');
        if (data.length && !visible) {
            if (!empty) {
                empty = document.createElement('tr');
                empty.className = 'mp-filter-empty';
                empty.innerHTML = '<td colspan="3" class="hint">No shares match the filter.</td>';
                tbody.appendChild(empty);
            }
            empty.style.display = '';
        } else if (empty) {
            empty.remove();
        }
    }

    async function load() {
        render(await Api.get('/api/shares/market-prices'));
    }

    async function saveChanges() {
        clearError();
        const tbody = byId('mpGrid').querySelector('tbody');
        const dirty = Array.from(tbody.querySelectorAll('tr.mp-dirty'));
        if (!dirty.length) {
            banner('No changes to save.', false);
            return;
        }
        const payload = [];
        for (const tr of dirty) {
            const field = tr.querySelector('.mp-price');
            const price = parseNum(field.value);
            if (price === null) {
                showError('Market Price is required (' + tr.dataset.isin + ')', field);
                return;
            }
            if (isNaN(price)) {
                showError('Market Price must be a number (' + tr.dataset.isin + ')', field);
                return;
            }
            if (price < 0) {
                showError('Market Price cannot be negative (' + tr.dataset.isin + ')', field);
                return;
            }
            payload.push({ isin: tr.dataset.isin, marketPrice: price });
        }
        try {
            const rows = await Api.put('/api/shares/market-prices', payload);
            render(rows);
            banner('Market price update sent for review.', false);
        } catch (err) {
            showError(err.message);
        }
    }

    function setup() {
        const grid = byId('mpGrid');
        if (!grid) return;
        const tbody = grid.querySelector('tbody');

        tbody.addEventListener('input', e => {
            if (!e.target.classList.contains('mp-price')) return;
            const tr = e.target.closest('tr');
            if (tr) tr.classList.add('mp-dirty');
        });

        tbody.addEventListener('change', e => {
            if (!e.target.classList.contains('mp-price')) return;
            const tr = e.target.closest('tr');
            if (!tr) return;
            tr.classList.add('mp-dirty');
            const value = parseNum(e.target.value);
            e.target.value = value === null || isNaN(value)
                ? e.target.value : fmtInput(value);
        });

        const filterEl = byId('mpFilter');
        if (filterEl) filterEl.addEventListener('input', applyVisibility);

        byId('mpSave').addEventListener('click', () => {
            saveChanges().catch(err => showError(err.message));
        });
        byId('mpRefresh').addEventListener('click', () => {
            clearError();
            load().then(() => banner('Market share prices refreshed.', false))
                .catch(err => banner(err.message, true));
        });

        load().catch(err => banner(err.message, true));
    }

    document.addEventListener('DOMContentLoaded', setup);
})();
