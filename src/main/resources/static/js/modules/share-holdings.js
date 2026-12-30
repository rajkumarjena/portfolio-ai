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
    const fmtInt = v => (v === null || v === undefined || v === '' || isNaN(Number(v)))
        ? '' : String(Math.round(Number(v)));

    // SHARE_V3 a-f: Investor Mapping panel state for the selected grid row.
    const mappingState = { holdingId: null, view: null };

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
            <td><input class="sh-num sh-close" type="text" value="${esc(fmtInput(row.closingPrice))}" disabled title="Closing Price comes from Market Share Price Feed" aria-label="Closing price"></td>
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
        // SHARE_V3 c: keep the selected stock loaded in Investor Mapping.
        const selectedId = mappingState.holdingId;
        if (selectedId != null) {
            const selected = tbody.querySelector('tr[data-id="' + selectedId + '"]');
            if (selected) {
                selectRow(selected, true).catch(err => showMappingError(err.message));
            } else {
                clearMapping();
            }
        }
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

    // ---------------------------------------------- SHARE_V3 Investor Mapping --

    function showMappingError(text) {
        const el = byId('shMappingError');
        if (!el) return;
        el.textContent = text;
        el.style.display = 'block';
    }

    function clearMappingError() {
        const el = byId('shMappingError');
        if (!el) return;
        el.textContent = '';
        el.style.display = 'none';
    }

    function clearMapping() {
        mappingState.holdingId = null;
        mappingState.view = null;
        const grid = byId('shGrid');
        if (grid) {
            grid.querySelectorAll('tr.sh-selected').forEach(r => r.classList.remove('sh-selected'));
        }
        const hint = byId('shMappingHint');
        if (hint) {
            hint.textContent = 'Select a stock in My Share Holdings to map its investors.';
            hint.style.display = '';
        }
        const body = byId('shMappingBody');
        if (body) body.style.display = 'none';
        clearMappingError();
    }

    function mappingRowHtml(row, accounts) {
        const list = accounts || [];
        let accountId = row && row.dematAccountId != null ? row.dematAccountId : null;
        if (accountId == null || !list.some(a => String(a.id) === String(accountId))) {
            const primary = list.find(a => a.primaryDemat) || list[0] || null;
            accountId = primary ? primary.id : null;
        }
        const account = list.find(a => String(a.id) === String(accountId)) || null;
        const investors = account ? (account.investors || []) : [];
        let investorId = row && row.investorId != null ? row.investorId : null;
        if (investorId == null || !investors.some(i => String(i.id) === String(investorId))) {
            const primaryInv = investors.find(i => i.primaryInvestor) || investors[0] || null;
            investorId = primaryInv ? primaryInv.id : null;
        }
        const accountOptions = list.map(a =>
            `<option value="${a.id}"${String(a.id) === String(accountId) ? ' selected' : ''}>`
            + `${esc(a.dematAccountNumber)}${a.primaryDemat ? ' (Primary)' : ''}</option>`).join('');
        const investorOptions = investors.map(i =>
            `<option value="${i.id}"${String(i.id) === String(investorId) ? ' selected' : ''}>`
            + `${esc(i.name)}${i.primaryInvestor ? ' (Primary)' : ''}</option>`).join('');
        const shares = row && row.shares != null ? fmtInt(row.shares)
            : (row && row.blankShares ? '' : '0');
        // SHARE_V5: Holding Type default is Secondary Market.
        const holdingType = row && row.holdingType ? row.holdingType : 'Secondary Market';
        const holdingOptions = ['Primary Market(IPO)', 'Secondary Market'].map(v =>
            `<option value="${esc(v)}"${v === holdingType ? ' selected' : ''}>${esc(v)}</option>`).join('');
        return `<tr data-map-row="1">
            <td><select class="shm-demat" aria-label="Demat account number">${accountOptions}</select></td>
            <td><select class="shm-investor" aria-label="Investor name">${investorOptions}</select></td>
            <td><select class="shm-holding-type" aria-label="Holding type">${holdingOptions}</select></td>
            <td><input class="shm-shares sh-num" type="text" inputmode="numeric" maxlength="18"
                       value="${esc(shares)}" placeholder="0" aria-label="Number of shares"></td>
            <td><button type="button" class="small danger shm-remove" aria-label="Remove investor">Remove</button></td>
        </tr>`;
    }

    function renderMappingRows(rows) {
        const tbody = byId('shMappingGrid').querySelector('tbody');
        const accounts = (mappingState.view && mappingState.view.dematAccounts) || [];
        const list = rows && rows.length ? rows : [null];
        tbody.innerHTML = list.map(r => mappingRowHtml(r, accounts)).join('');
        updateMappingTotal();
    }

    function updateMappingTotal() {
        const el = byId('shMappingTotal');
        if (!el || !mappingState.view) return;
        const tbody = byId('shMappingGrid').querySelector('tbody');
        let total = 0;
        tbody.querySelectorAll('.shm-shares').forEach(input => {
            const n = parseNum(input.value);
            if (n !== null && !isNaN(n)) total += n;
        });
        const balance = Number(mappingState.view.currentBalance) || 0;
        el.textContent = 'Total Mapped Shares: ' + total + ' / Current Balance: ' + balance;
        el.className = 'hint sh-mapping-total' + (total === balance ? ' gain' : ' loss');
    }

    function renderMapping() {
        const view = mappingState.view;
        if (!view) {
            clearMapping();
            return;
        }
        byId('shMappingHint').style.display = 'none';
        byId('shMappingBody').style.display = '';
        const label = view.description || view.isin || '';
        byId('shMappingStock').innerHTML = `<strong>${esc(label)}</strong>`
            + (view.isin ? ` (${esc(view.isin)})` : '')
            + ` &mdash; Current Balance: <strong>${esc(fmtInt(view.currentBalance) || '0')}</strong>`;
        const accounts = view.dematAccounts || [];
        const addBtn = byId('shAddInvestor');
        const saveBtn = byId('shSaveMapping');
        if (!accounts.length) {
            byId('shMappingGrid').querySelector('tbody').innerHTML =
                '<tr><td colspan="5" class="hint">No demat account configured. Go to Share Holding Configuration to add one.</td></tr>';
            byId('shMappingTotal').textContent = '';
            if (addBtn) addBtn.disabled = true;
            if (saveBtn) saveBtn.disabled = true;
            return;
        }
        if (addBtn) addBtn.disabled = false;
        if (saveBtn) saveBtn.disabled = false;
        renderMappingRows(view.rows || []);
    }

    async function loadMapping(id) {
        const view = await Api.get('/api/shares/holdings/' + id + '/investor-mapping');
        if (mappingState.holdingId !== id) return;
        mappingState.view = view;
        renderMapping();
    }

    async function selectRow(tr, reload) {
        const tbody = byId('shGrid').querySelector('tbody');
        tbody.querySelectorAll('tr.sh-selected').forEach(r => r.classList.remove('sh-selected'));
        clearMappingError();
        if (tr.dataset.draft === '1' || !tr.dataset.id) {
            clearMapping();
            const hint = byId('shMappingHint');
            hint.textContent = 'Save the new stock first to map its investors.';
            hint.style.display = '';
            return;
        }
        tr.classList.add('sh-selected');
        const id = Number(tr.dataset.id);
        if (!reload && mappingState.holdingId === id && mappingState.view) {
            return;
        }
        mappingState.holdingId = id;
        await loadMapping(id);
    }

    function repopulateInvestors(tr) {
        const accounts = (mappingState.view && mappingState.view.dematAccounts) || [];
        const accountId = tr.querySelector('.shm-demat').value;
        const account = accounts.find(a => String(a.id) === String(accountId));
        const investors = account ? (account.investors || []) : [];
        const primary = investors.find(i => i.primaryInvestor) || investors[0] || null;
        tr.querySelector('.shm-investor').innerHTML = investors.map(i =>
            `<option value="${i.id}"${primary && i.id === primary.id ? ' selected' : ''}>`
            + `${esc(i.name)}${i.primaryInvestor ? ' (Primary)' : ''}</option>`).join('');
    }

    function addMappingRow() {
        const accounts = (mappingState.view && mappingState.view.dematAccounts) || [];
        if (!accounts.length) return;
        const tbody = byId('shMappingGrid').querySelector('tbody');
        const rows = Array.from(tbody.querySelectorAll('tr[data-map-row]'));
        let accountId = rows.length ? rows[0].querySelector('.shm-demat').value
            : ((accounts.find(a => a.primaryDemat) || accounts[0]).id);
        const account = accounts.find(a => String(a.id) === String(accountId)) || accounts[0];
        // Pick the first investor of this demat account not already in the panel.
        const used = new Set();
        rows.forEach(r => {
            if (r.querySelector('.shm-demat').value === String(account.id)) {
                used.add(r.querySelector('.shm-investor').value);
            }
        });
        const investors = account.investors || [];
        const free = investors.find(i => !used.has(String(i.id)))
            || investors.find(i => i.primaryInvestor) || investors[0] || null;
        // SHARE_V5: a new row from Add Investor uses Secondary Market by default.
        tbody.insertAdjacentHTML('beforeend', mappingRowHtml({
            dematAccountId: account.id,
            investorId: free ? free.id : null,
            holdingType: 'Secondary Market',
            blankShares: true
        }, accounts));
        updateMappingTotal();
    }

    async function saveMapping() {
        clearMappingError();
        const view = mappingState.view;
        if (!view) return;
        const tbody = byId('shMappingGrid').querySelector('tbody');
        const trs = Array.from(tbody.querySelectorAll('tr[data-map-row]'));
        if (!trs.length) {
            showMappingError('Add at least one investor mapping.');
            return;
        }
        const rows = [];
        const seen = new Set();
        let total = 0;
        for (const tr of trs) {
            const dematId = Number(tr.querySelector('.shm-demat').value);
            const investorId = Number(tr.querySelector('.shm-investor').value);
            if (!dematId) {
                showMappingError('Demat Account Number is required.');
                return;
            }
            if (!investorId) {
                showMappingError('Investor Name is required.');
                return;
            }
            const sharesField = tr.querySelector('.shm-shares');
            const raw = (sharesField.value || '').trim();
            if (raw === '') {
                showMappingError('Number Of Shares is required.');
                sharesField.focus();
                return;
            }
            const shares = parseNum(raw);
            if (shares === null || isNaN(shares)) {
                showMappingError('Number Of Shares must be a number.');
                sharesField.focus();
                return;
            }
            if (!Number.isInteger(shares) || shares < 0) {
                showMappingError('Number Of Shares must be a whole number.');
                sharesField.focus();
                return;
            }
            const key = dematId + ':' + investorId;
            if (seen.has(key)) {
                showMappingError('Each investor can be mapped only once for a demat account.');
                return;
            }
            seen.add(key);
            total += shares;
            const holdingType = tr.querySelector('.shm-holding-type').value || 'Secondary Market';
            rows.push({ dematAccountId: dematId, investorId: investorId,
                shares: shares, holdingType: holdingType });
        }
        const balance = Number(view.currentBalance) || 0;
        if (total !== balance) {
            showMappingError('Total Number Of Shares (' + total
                + ') must match Current Balance (' + balance + ') of the selected stock.');
            return;
        }
        try {
            const saved = await Api.put('/api/shares/holdings/' + view.holdingId + '/investor-mapping',
                { rows: rows });
            mappingState.view = saved;
            renderMapping();
            banner('Investor mapping saved.', false);
        } catch (err) {
            showMappingError(err.message);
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
                return;
            }
            if (e.target.closest('.sh-accept')) {
                resolvePending(tr, 'accept');
                return;
            }
            if (e.target.closest('.sh-reject')) {
                resolvePending(tr, 'reject');
                return;
            }
            // SHARE_V3 c: selecting a record loads its Investor Mapping panel.
            selectRow(tr).catch(err => {
                showMappingError(err.message);
                byId('shMappingHint').textContent = 'Select a stock in My Share Holdings to map its investors.';
                byId('shMappingHint').style.display = '';
                byId('shMappingBody').style.display = 'none';
            });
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

        // SHARE_V3 b/e/f: Investor Mapping panel controls.
        const mapBody = byId('shMappingGrid').querySelector('tbody');
        mapBody.addEventListener('change', e => {
            const tr = e.target.closest('tr');
            if (!tr) return;
            if (e.target.classList.contains('shm-demat')) {
                repopulateInvestors(tr);
                updateMappingTotal();
            } else if (e.target.classList.contains('shm-shares')) {
                e.target.value = (e.target.value || '').replace(/\D/g, '');
                updateMappingTotal();
            }
        });
        mapBody.addEventListener('input', e => {
            if (!e.target.classList.contains('shm-shares')) return;
            e.target.value = (e.target.value || '').replace(/\D/g, '');
            updateMappingTotal();
        });
        mapBody.addEventListener('click', e => {
            const button = e.target.closest('.shm-remove');
            if (!button) return;
            const tr = button.closest('tr');
            const remaining = mapBody.querySelectorAll('tr[data-map-row]').length;
            if (remaining <= 1) {
                tr.querySelector('.shm-shares').value = '0';
            } else {
                tr.remove();
            }
            updateMappingTotal();
        });
        byId('shAddInvestor').addEventListener('click', addMappingRow);
        byId('shSaveMapping').addEventListener('click', () => {
            saveMapping().catch(err => showMappingError(err.message));
        });

        load().catch(err => banner(err.message, true));
    }

    document.addEventListener('DOMContentLoaded', setup);
})();
