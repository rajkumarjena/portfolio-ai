// SHARE_V1/SHARE_V2: My Share Holdings.
// Holding Entry Grid with a draft "new stock" row at the bottom, a Total row,
// and Accept / Reject buttons that are enabled only for rows that came from a
// non-manual process (Import Share Price). One "Add and Save Changes" button
// saves modified rows and the new stock row in one call. By default only rows
// with Current Balance above 0 show; the filter box and the "Include Zero
// Balance Stock" check box decide which grid rows are visible.
(function () {
    'use strict';

    const byId = id => document.getElementById(id);
    const esc = s => String(s == null ? '' : s)
        .replace(/&/g, '&amp;').replace(/</g, '&lt;')
        .replace(/>/g, '&gt;').replace(/"/g, '&quot;');
    const ISIN_PATTERN = /^[A-Za-z0-9]+$/;

    const parseNum = v => {
        if (v === null || v === undefined) return null;
        const s = String(v).replace(/,/g, '').trim();
        if (s === '') return null;
        const n = Number(s);
        return isFinite(n) ? n : NaN;
    };
    const round2 = n => Math.round((Number(n) + Number.EPSILON) * 100) / 100;
    const fmtInput = v => (v === null || v === undefined || v === '')
        ? '' : Number(v).toLocaleString('en-IN', { maximumFractionDigits: 4 });
    const fmt2 = v => (Number(v) || 0).toLocaleString('en-IN', {
        minimumFractionDigits: 2, maximumFractionDigits: 2
    });

    function banner(text, error) {
        const el = byId('shBanner');
        if (!el) return;
        el.textContent = text;
        el.className = 'status-banner ' + (error ? 'banner-RED' : 'banner-GREEN');
        el.style.display = 'block';
        el.scrollIntoView({ block: 'nearest' });
    }

    function showGridError(text, field) {
        const el = byId('shGridError');
        if (!el) return;
        el.textContent = text;
        el.style.display = 'block';
        if (field && !field.disabled) {
            field.focus({ preventScroll: false });
        }
    }

    function clearGridError() {
        const el = byId('shGridError');
        if (!el) return;
        el.textContent = '';
        el.style.display = 'none';
    }

    // ------------------------------------------------------ grid rendering --

    const DRAFT_ROW = `<tr class="sh-draft" data-new="0" data-draft="1">
        <td><input class="sh-isin sh-draft-isin" type="text" maxlength="255" placeholder="ISIN" aria-label="New stock ISIN"></td>
        <td><input class="sh-desc sh-draft-desc" type="text" maxlength="500" placeholder="ISIN Description" aria-label="New stock description"></td>
        <td><input class="sh-num sh-bal sh-draft-bal" type="text" inputmode="numeric" placeholder="0" aria-label="New stock current balance"></td>
        <td><input class="sh-num sh-pledge sh-draft-pledge" type="text" inputmode="numeric" placeholder="0" aria-label="New stock pledge balance"></td>
        <td><input class="sh-num sh-avg sh-draft-avg" type="text" inputmode="decimal" placeholder="0" aria-label="New stock AVG buy price"></td>
        <td><input class="sh-num sh-close sh-draft-close" type="text" inputmode="decimal" placeholder="0" aria-label="New stock closing price"></td>
        <td class="sh-value sh-draft-value amt">0.00</td>
        <td><button type="button" class="small good sh-tick" disabled title="Accept" aria-label="Accept">&#10003;</button></td>
        <td><button type="button" class="small danger sh-cross" disabled title="Reject" aria-label="Reject">&#10005;</button></td>
        <td class="hint">New stock row</td>
    </tr>`;

    function rowHtml(row) {
        const pending = !!row.pending;
        return `<tr data-id="${row.id == null ? '' : row.id}" data-new="${row.id == null ? '1' : '0'}"
                    data-pending="${esc(row.pendingType || '')}" class="${pending ? 'sh-pending' : ''}">
            <td><input class="sh-isin" type="text" value="${esc(row.isin || '')}" disabled aria-label="ISIN"></td>
            <td><input class="sh-desc" type="text" value="${esc(row.description || '')}" disabled title="${esc(row.description || '')}" aria-label="ISIN description"></td>
            <td><input class="sh-num sh-bal" type="text" inputmode="numeric" value="${esc(fmtInput(row.currentBalance))}" aria-label="Current balance"></td>
            <td><input class="sh-num sh-pledge" type="text" inputmode="numeric" value="${esc(fmtInput(row.pledgeBalance))}" aria-label="Pledge balance"></td>
            <td><input class="sh-num sh-avg" type="text" inputmode="decimal" value="${esc(fmtInput(row.avgBuyPrice))}" aria-label="AVG buy price"></td>
            <td><input class="sh-num sh-close" type="text" inputmode="decimal" value="${esc(fmtInput(row.closingPrice))}" aria-label="Closing price"></td>
            <td class="sh-value amt">0.00</td>
            <td><button type="button" class="small good sh-tick sh-accept" ${pending ? '' : 'disabled'}
                    title="Accept" aria-label="Accept change">&#10003;</button></td>
            <td><button type="button" class="small danger sh-cross sh-reject" ${pending ? '' : 'disabled'}
                    title="Reject" aria-label="Reject change">&#10005;</button></td>
            <td><button type="button" class="small danger sh-delete" aria-label="Delete stock">Delete</button></td>
        </tr>`;
    }

    function render(view) {
        const tbody = byId('shGrid').querySelector('tbody');
        const rows = (view && view.rows) || [];
        tbody.innerHTML = rows.map(rowHtml).join('') + DRAFT_ROW;
        refreshView();
    }

    function dataRows() {
        return Array.from(byId('shGrid').querySelectorAll('tbody tr'))
            .filter(tr => tr.dataset.draft !== '1' && tr.dataset.empty !== '1');
    }

    // ------------------------------------------------- visibility / filter --

    // SHARE_V2 5/6: hide zero balance rows by default, narrow by the filter
    // text (min 3 characters on ISIN or ISIN Description).
    function applyVisibility() {
        const tbody = byId('shGrid').querySelector('tbody');
        const filterEl = byId('shFilter');
        const zeroEl = byId('shIncludeZero');
        const q = (filterEl ? filterEl.value : '').trim().toLowerCase();
        const useFilter = q.length >= 3;
        const includeZero = !!(zeroEl && zeroEl.checked);
        let visible = 0;
        dataRows().forEach(tr => {
            const bal = parseNum(tr.querySelector('.sh-bal').value);
            const isZero = bal !== null && !isNaN(bal) && bal === 0;
            const isin = (tr.querySelector('.sh-isin').value || '').toLowerCase();
            const desc = (tr.querySelector('.sh-desc').value || '').toLowerCase();
            const match = !useFilter || isin.includes(q) || desc.includes(q);
            const show = (includeZero || !isZero) && match;
            tr.style.display = show ? '' : 'none';
            if (show) visible++;
        });
        let empty = tbody.querySelector('tr.sh-empty');
        if (!visible) {
            if (!empty) {
                empty = document.createElement('tr');
                empty.className = 'sh-empty';
                empty.dataset.empty = '1';
                empty.innerHTML = '<td colspan="10" class="hint"></td>';
                tbody.insertBefore(empty, tbody.querySelector('tr.sh-draft'));
            }
            empty.querySelector('td').textContent = useFilter
                ? 'No stocks match the filter.'
                : 'No stocks with a balance above zero. Select Include Zero Balance Stock to see all stocks.';
            empty.style.display = '';
        } else if (empty) {
            empty.remove();
        }
    }

    // --------------------------------------------------------------- totals --

    function recalcRowValue(tr) {
        const bal = parseNum(tr.querySelector('.sh-bal').value);
        const close = parseNum(tr.querySelector('.sh-close').value);
        const ok = bal !== null && !isNaN(bal) && close !== null && !isNaN(close)
            && bal >= 0 && close >= 0;
        return ok ? round2(bal * close) : null;
    }

    function recalcAll() {
        let investment = 0;
        let currentValue = 0;
        dataRows().forEach(tr => {
            const value = recalcRowValue(tr);
            tr.querySelector('.sh-value').textContent = fmt2(value || 0);
            if (tr.style.display === 'none') return;
            const avg = parseNum(tr.querySelector('.sh-avg').value);
            const bal = parseNum(tr.querySelector('.sh-bal').value);
            if (avg !== null && !isNaN(avg) && avg >= 0 && bal !== null && !isNaN(bal) && bal >= 0) {
                investment += avg * bal;
            }
            currentValue += value || 0;
        });
        investment = round2(investment);
        currentValue = round2(currentValue);
        const pct = investment > 0 ? round2((currentValue - investment) / investment * 100) : 0;
        byId('shTotalInvestment').textContent = fmt2(investment);
        byId('shTotalValue').textContent = fmt2(currentValue);
        const pctEl = byId('shTotalReturn');
        pctEl.textContent = fmt2(pct) + '%';
        pctEl.className = pct < 0 ? 'loss' : (pct > 0 ? 'gain' : '');
    }

    function refreshView() {
        applyVisibility();
        recalcAll();
    }

    function recalcDraftValue() {
        const draft = byId('shGrid').querySelector('tr.sh-draft');
        if (!draft) return;
        const value = recalcRowValue(draft);
        draft.querySelector('.sh-draft-value').textContent = fmt2(value || 0);
    }

    // ---------------------------------------------------------- row model --

    // SHARE_V2 2: balances are whole numbers; prices can be whole or decimal.
    function stockLabel(tr) {
        const desc = (tr.querySelector('.sh-desc') && tr.querySelector('.sh-desc').value || '').trim();
        const isin = (tr.querySelector('.sh-isin') && tr.querySelector('.sh-isin').value || '').trim();
        return desc || isin || (tr.dataset && tr.dataset.draft === '1' ? 'New stock row' : '');
    }

    function withStock(label, tr) {
        const name = stockLabel(tr);
        return name ? (label + ' (' + name + ')') : label;
    }

    function readMoney(tr, selector, label, required, whole) {
        const field = tr.querySelector(selector);
        const value = parseNum(field.value);
        if (value === null) {
            if (required) return { error: withStock(label + ' is required', tr), field: field };
            return { value: 0 };
        }
        if (isNaN(value)) return { error: withStock(label + ' must be a number', tr), field: field };
        if (value < 0) return { error: withStock(label + ' cannot be negative', tr), field: field };
        if (whole && !Number.isInteger(value)) {
            return { error: withStock(label + ' must be a whole number', tr), field: field };
        }
        return { value: value };
    }

    function readRow(tr) {
        const isin = (tr.querySelector('.sh-isin').value || '').trim().toUpperCase();
        if (isin === '') {
            return {
                error: withStock('ISIN is required', tr),
                field: tr.querySelector('.sh-isin')
            };
        }
        if (!ISIN_PATTERN.test(isin)) {
            return {
                error: withStock('ISIN can contain only letters and numbers', tr),
                field: tr.querySelector('.sh-isin')
            };
        }
        const description = (tr.querySelector('.sh-desc').value || '').trim();
        const balance = readMoney(tr, '.sh-bal', 'Current Balance', true, true);
        if (balance.error) return balance;
        const pledge = readMoney(tr, '.sh-pledge', 'Pledge Balance', false, true);
        if (pledge.error) return pledge;
        const avg = readMoney(tr, '.sh-avg', 'AVG Buy Price', true, false);
        if (avg.error) return avg;
        const close = readMoney(tr, '.sh-close', 'Closing Price', true, false);
        if (close.error) return close;
        return {
            data: {
                isin: isin,
                description: description,
                currentBalance: balance.value,
                pledgeBalance: pledge.value,
                avgBuyPrice: avg.value,
                closingPrice: close.value
            }
        };
    }

    function draftHasInput(draft) {
        return ['.sh-draft-isin', '.sh-draft-desc', '.sh-draft-bal', '.sh-draft-pledge',
            '.sh-draft-avg', '.sh-draft-close'].some(sel =>
            (draft.querySelector(sel).value || '').trim() !== '');
    }

    // ----------------------------------------------------------- API calls --

    async function load() {
        const view = await Api.get('/api/shares/holdings');
        render(view);
    }

    // SHARE_V2 3/4: save modified rows and the new stock row together. Validate
    // everything first; one failure stops the whole save.
    async function saveChanges() {
        clearGridError();
        const draft = byId('shGrid').querySelector('tr.sh-draft');
        const dirty = dataRows().filter(tr => tr.classList.contains('sh-dirty'));
        const payload = [];
        for (const tr of dirty) {
            const parsed = readRow(tr);
            if (parsed.error) {
                showGridError(parsed.error, parsed.field);
                return;
            }
            payload.push({
                id: Number(tr.dataset.id),
                isin: parsed.data.isin,
                description: parsed.data.description,
                currentBalance: parsed.data.currentBalance,
                pledgeBalance: parsed.data.pledgeBalance,
                avgBuyPrice: parsed.data.avgBuyPrice,
                closingPrice: parsed.data.closingPrice
            });
        }
        if (draft && draftHasInput(draft)) {
            const parsed = readRow(draft);
            if (parsed.error) {
                showGridError(parsed.error, parsed.field);
                return;
            }
            const isin = parsed.data.isin;
            const duplicate = dataRows().some(tr =>
                (tr.querySelector('.sh-isin').value || '').trim().toUpperCase() === isin);
            if (duplicate) {
                showGridError(withStock('A stock with this ISIN is already in the grid', draft), draft.querySelector('.sh-draft-isin'));
                return;
            }
            payload.push({
                id: null,
                isin: parsed.data.isin,
                description: parsed.data.description,
                currentBalance: parsed.data.currentBalance,
                pledgeBalance: parsed.data.pledgeBalance,
                avgBuyPrice: parsed.data.avgBuyPrice,
                closingPrice: parsed.data.closingPrice
            });
        }
        if (!payload.length) {
            banner('No unsaved changes.', false);
            return;
        }
        try {
            const view = await Api.put('/api/shares/holdings', payload);
            render(view);
            banner('Changes saved.', false);
        } catch (err) {
            showGridError(err.message);
        }
    }

    async function deleteRow(tr) {
        if (tr.dataset.new === '1') {
            tr.remove();
            refreshView();
            return;
        }
        if (!window.confirm('Delete this stock from My Share Holdings?')) {
            return;
        }
        try {
            const view = await Api.del('/api/shares/holdings/' + tr.dataset.id);
            render(view);
            banner('Stock deleted.', false);
        } catch (err) {
            showGridError(err.message);
        }
    }

    async function resolvePending(tr, action) {
        const id = tr.dataset.id;
        if (action === 'reject') {
            const text = tr.dataset.pending === 'INSERT'
                ? 'Reject this imported stock? It is removed from My Share Holdings.'
                : 'Reject this change and restore the previous values?';
            if (!window.confirm(text)) return;
        }
        try {
            const view = await Api.post('/api/shares/holdings/' + id + '/' + action);
            render(view);
            if (action === 'accept') {
                banner('Change accepted.', false);
            } else if (tr.dataset.pending === 'INSERT') {
                banner('Imported stock rejected and removed.', false);
            } else {
                banner('Change rejected. Previous values restored.', false);
            }
        } catch (err) {
            banner(err.message, true);
        }
    }

    // --------------------------------------------------------------- setup --

    function setup() {
        const grid = byId('shGrid');
        if (!grid) return;
        const tbody = grid.querySelector('tbody');

        tbody.addEventListener('input', e => {
            if (!e.target.closest('tr')) return;
            const tr = e.target.closest('tr');
            if (tr.dataset.draft === '1') {
                recalcDraftValue();
                return;
            }
            if (e.target.classList.contains('sh-num')) {
                tr.classList.add('sh-dirty');
                recalcAll();
            }
        });

        tbody.addEventListener('change', e => {
            const tr = e.target.closest('tr');
            if (!tr || tr.dataset.draft === '1') return;
            if (e.target.classList.contains('sh-num')) {
                tr.classList.add('sh-dirty');
                const value = parseNum(e.target.value);
                e.target.value = value === null || isNaN(value) ? e.target.value : fmtInput(value);
                recalcAll();
            }
        });

        tbody.addEventListener('click', e => {
            const tr = e.target.closest('tr');
            if (!tr) return;
            if (e.target.closest('.sh-delete')) {
                deleteRow(tr).catch(err => showGridError(err.message));
            } else if (e.target.closest('.sh-accept')) {
                resolvePending(tr, 'accept');
            } else if (e.target.closest('.sh-reject')) {
                resolvePending(tr, 'reject');
            }
        });

        byId('shSave').addEventListener('click', () => {
            saveChanges().catch(err => showGridError(err.message));
        });
        byId('shRefresh').addEventListener('click', () => {
            clearGridError();
            load().then(() => banner('Holdings refreshed.', false))
                .catch(err => banner(err.message, true));
        });
        const filterEl = byId('shFilter');
        if (filterEl) filterEl.addEventListener('input', refreshView);
        const zeroEl = byId('shIncludeZero');
        if (zeroEl) zeroEl.addEventListener('change', refreshView);

        load().catch(err => banner(err.message, true));
    }

    document.addEventListener('DOMContentLoaded', setup);
})();
