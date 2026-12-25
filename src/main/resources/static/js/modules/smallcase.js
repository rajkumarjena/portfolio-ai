// SC_V3: Smallcase entry and report. The page starts with the scheme dropdown,
// the scheme header tiles, the entry grid with its action buttons, then the
// investor summary. All arithmetic and persistence is server-side; this script
// renders the report, marks unsaved edits, shows row errors under the grid and
// focuses the field that needs data.
(function () {
    'use strict';

    const byId = id => document.getElementById(id);
    const esc = s => String(s == null ? '' : s)
        .replace(/&/g, '&amp;').replace(/</g, '&lt;')
        .replace(/>/g, '&gt;').replace(/"/g, '&quot;');
    const zero = v => (Number(v) || 0);
    const num = v => {
        if (v === null || v === undefined || String(v).trim() === '') return null;
        const n = Number(String(v).replace(/,/g, '').trim());
        return isNaN(n) ? null : n;
    };
    const money0 = n => zero(n).toLocaleString('en-IN', { maximumFractionDigits: 2 });
    const money = n => (n === null || n === undefined || n === '') ? ''
        : Number(n).toLocaleString('en-IN', { maximumFractionDigits: 2 });

    const pad2 = n => String(n).padStart(2, '0');

    function todayIso() {
        const d = new Date();
        return d.getFullYear() + '-' + pad2(d.getMonth() + 1) + '-' + pad2(d.getDate());
    }

    function toDisplayDate(iso) {
        if (!iso) return '';
        const p = String(iso).split('-');
        return p.length === 3 ? p[2] + '/' + p[1] + '/' + p[0] : iso;
    }

    function parseDisplayDate(text) {
        const s = String(text || '').trim();
        if (!s) return { ok: true, iso: null };
        const m = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(s);
        if (!m) return { ok: false, iso: null };
        const d = Number(m[1]);
        const mo = Number(m[2]);
        const y = Number(m[3]);
        const dt = new Date(y, mo - 1, d);
        if (dt.getFullYear() !== y || dt.getMonth() !== mo - 1 || dt.getDate() !== d) {
            return { ok: false, iso: null };
        }
        return { ok: true, iso: y + '-' + pad2(mo) + '-' + pad2(d) };
    }

    const INVESTMENT_TYPES = [
        ['', 'Type'],
        ['NEW_INVESTMENT', 'New Investment'],
        ['SIP', 'SIP'],
        ['REBALANCE', 'Rebalance'],
        ['DIVIDEND', 'Dividend']
    ];

    const state = {
        smallcases: [],
        currentId: null,
        report: null,
        asOf: todayIso()
    };

    function banner(text, error) {
        const el = byId('scBanner');
        if (!el) return;
        el.textContent = text;
        el.className = 'status-banner ' + (error ? 'banner-RED' : 'banner-GREEN');
        el.style.display = 'block';
        el.scrollIntoView({ block: 'nearest' });
    }

    function showGridError(text) {
        const el = byId('scGridError');
        if (!el) return;
        el.textContent = text;
        el.style.display = 'block';
    }

    function clearGridError() {
        const el = byId('scGridError');
        if (!el) return;
        el.textContent = '';
        el.style.display = 'none';
    }

    // ------------------------------------------------------ grid rendering --

    function rowHtml(row) {
        const investors = (state.report.investors || []).map(inv =>
            `<option value="${inv.id}"${String(inv.id) === String(row.investorId) ? ' selected' : ''}>${esc(inv.name)}</option>`).join('');
        const types = INVESTMENT_TYPES.map(t =>
            `<option value="${t[0]}"${(row.investmentType || '') === t[0] ? ' selected' : ''}>${esc(t[1])}</option>`).join('');
        return `<tr data-id="${row.id == null ? '' : row.id}" data-new="${row.id == null ? '1' : '0'}" data-investor-id="${row.investorId == null ? '' : row.investorId}">
            <td><input class="sc-inv-date" type="text" value="${esc(toDisplayDate(row.investmentDate))}" placeholder="DD/MM/YYYY" maxlength="10" aria-label="Investment date"></td>
            <td><select class="sc-investor" aria-label="Name"><option value="">-</option>${investors}</select></td>
            <td><select class="sc-investment-type" aria-label="Type">${types}</select></td>
            <td><input class="sc-putin sc-amt" type="text" inputmode="decimal" value="${esc(money(row.moneyPutIn))}" aria-label="Amount"></td>
            <td><input class="sc-smc sc-amt" type="text" inputmode="decimal" value="${esc(money(row.smcCharge))}" aria-label="SMC charge"></td>
            <td><input class="sc-brokerage sc-amt" type="text" inputmode="decimal" value="${esc(money(row.brokerage))}" aria-label="Brokerage"></td>
            <td class="sc-cost amt">${esc(money0(row.actualCost))}</td>
            <td class="sc-curinv amt">${esc(money0(row.currentInvestment))}</td>
            <td><button type="button" class="small danger sc-delete" aria-label="Delete row">Delete</button></td>
        </tr>`;
    }

    function applyTypeState(tr) {
        const type = tr.querySelector('.sc-investment-type').value;
        const noName = type === 'REBALANCE' || type === 'DIVIDEND';
        const dividend = type === 'DIVIDEND';
        const investor = tr.querySelector('.sc-investor');
        investor.disabled = noName;
        if (noName) {
            investor.value = '';
            tr.dataset.investorId = '';
        }
        ['.sc-smc', '.sc-brokerage'].forEach(sel => {
            const field = tr.querySelector(sel);
            field.disabled = dividend;
            if (dividend) field.value = '';
        });
        if (noName) {
            tr.querySelector('.sc-curinv').textContent = money0(0);
        }
        updateCost(tr);
    }

    function renderReport(report) {
        state.report = report;
        state.currentId = report.id;

        const header = report.header || {};
        byId('scName').textContent = report.name || '-';
        byId('scAsOfNote').textContent = report.asOf ? 'As of ' + toDisplayDate(report.asOf) : '';
        byId('scRealizedInput').value = money0(header.realizedReturns);
        byId('scCurrentInput').value = money0(header.currentReturns);
        byId('scTotalDividend').textContent = money0(header.totalDividend);
        byId('scTotalReturns').textContent = money0(header.totalReturns);
        byId('scTotalCurrentInvestment').textContent = money0(header.currentInvestment);
        byId('scCurrentValue').textContent = money0(header.currentValue);

        byId('scGrid').querySelector('tbody').innerHTML =
            (report.rows || []).map(rowHtml).join('');
        byId('scGrid').querySelectorAll('tbody tr').forEach(applyTypeState);

        const summary = (report.investorSummary || []).slice();
        if (report.grandTotal) summary.push(Object.assign({}, report.grandTotal, { grand: true }));
        byId('scInvestorTable').querySelector('tbody').innerHTML = summary.length
            ? summary.map(s => `<tr${s.grand ? ' class="sc-total-row"' : ''}>
                <td class="left">${esc(s.investorName || '-')}</td>
                <td class="amt">${money0(s.moneyPutIn)}</td>
                <td class="amt">${money0(s.smcCharge)}</td>
                <td class="amt">${money0(s.brokerage)}</td>
                <td class="amt">${money0(s.actualCost)}</td>
                <td class="amt">${money0(s.currentInvestment)}</td>
                <td class="amt">${money0(s.currentValue)}</td>
            </tr>`).join('')
            : '<tr><td colspan="7" class="hint">No investment rows yet.</td></tr>';

        updateDirtyNote();
    }

    function updateDirtyNote() {
        const count = byId('scGrid').querySelectorAll('tbody tr.sc-dirty').length;
        byId('scDirtyNote').textContent = count
            ? count + ' row' + (count === 1 ? '' : 's') + ' with unsaved changes.'
            : '';
    }

    function updateCost(tr) {
        const cost = zero(num(tr.querySelector('.sc-putin').value))
            + zero(num(tr.querySelector('.sc-smc').value))
            + zero(num(tr.querySelector('.sc-brokerage').value));
        tr.querySelector('.sc-cost').textContent = cost.toLocaleString('en-IN', {
            maximumFractionDigits: 2
        });
    }

    // ---------------------------------------------------------- row model --

    function readRow(tr) {
        const q = s => tr.querySelector(s);
        const invDate = parseDisplayDate(q('.sc-inv-date').value);
        if (!invDate.ok) {
            return { error: 'Investment date must be DD/MM/YYYY', field: '.sc-inv-date' };
        }
        const type = q('.sc-investment-type').value || null;
        if (type && !INVESTMENT_TYPES.some(t => t[0] === type)) {
            return {
                error: 'Type must be New Investment, SIP, Rebalance or Dividend',
                field: '.sc-investment-type'
            };
        }
        const noName = type === 'REBALANCE' || type === 'DIVIDEND';
        const dividend = type === 'DIVIDEND';
        const investorId = noName ? null : (parseInt(q('.sc-investor').value, 10) || null);
        if (!noName && !investorId) {
            return { error: 'Name is required', field: '.sc-investor' };
        }

        const readMoney = (selector, label, allowNegative) => {
            const field = q(selector);
            if (field.disabled) return { value: null };
            const raw = field.value.trim();
            if (raw === '') return { value: null };
            const value = num(raw);
            if (value === null) return { error: label + ' must be a number', field: selector };
            if (value < 0 && !allowNegative) {
                return { error: label + ' cannot be negative', field: selector };
            }
            return { value: value };
        };

        // SC_V4 #3: Rebalance amount can be negative (shares sold for less
        // than the investment amount). Every other row keeps a non-negative Amount.
        const amount = readMoney('.sc-putin', 'Amount', type === 'REBALANCE');
        if (amount.error) return amount;
        const smc = dividend ? { value: null } : readMoney('.sc-smc', 'SMC Chg.');
        if (smc.error) return smc;
        const brokerage = dividend ? { value: null } : readMoney('.sc-brokerage', 'Brokerage');
        if (brokerage.error) return brokerage;

        if (zero(amount.value) !== 0 && !invDate.iso) {
            return {
                error: 'Investment date is required when Amount is more than zero',
                field: '.sc-inv-date'
            };
        }

        return {
            data: {
                investorId: investorId,
                investmentType: type,
                investmentDate: invDate.iso,
                moneyPutIn: amount.value,
                smcCharge: smc.value,
                brokerage: brokerage.value
            }
        };
    }

    // ----------------------------------------------------------- API calls --

    async function loadReport(id) {
        const report = await Api.get('/api/smallcases/' + id + '/report'
            + '?asOf=' + encodeURIComponent(state.asOf));
        renderReport(report);
    }

    async function selectSmallcase(id) {
        state.currentId = id;
        clearGridError();
        await loadReport(id);
    }

    async function refreshList() {
        const list = await Api.get('/api/smallcases');
        state.smallcases = list || [];
        const selector = byId('scSelector');
        selector.innerHTML = state.smallcases.map(sc =>
            `<option value="${sc.id}">${esc(sc.name)}</option>`).join('');
        if (!state.smallcases.length) {
            state.currentId = null;
            state.report = null;
            byId('scWorkspace').style.display = 'none';
            byId('scEmpty').style.display = '';
            return;
        }
        byId('scEmpty').style.display = 'none';
        byId('scWorkspace').style.display = '';
        let pick = state.smallcases.find(sc => sc.name === 'Flagship') || state.smallcases[0];
        if (state.currentId && state.smallcases.some(sc => sc.id === state.currentId)) {
            pick = state.smallcases.find(sc => sc.id === state.currentId);
        }
        selector.value = pick.id;
        await selectSmallcase(pick.id);
    }

    async function saveHeaderValue(endpoint, inputId) {
        if (!state.report) return;
        const amount = num(byId(inputId).value);
        if (amount === null) {
            banner('Enter a number.', true);
            return;
        }
        try {
            await Api.post('/api/smallcases/' + state.report.id + '/' + endpoint, {
                asOfDate: state.asOf,
                amount: amount
            });
            banner('Header value saved.', false);
            await loadReport(state.report.id);
        } catch (err) {
            banner(err.message, true);
        }
    }

    async function saveChanges() {
        if (!state.report) return;
        clearGridError();
        const rows = Array.from(byId('scGrid').querySelectorAll('tbody tr'));
        const pending = [];
        for (let i = 0; i < rows.length; i++) {
            const tr = rows[i];
            if (!tr.classList.contains('sc-dirty')) continue;
            const parsed = readRow(tr);
            if (parsed.error) {
                showGridError('Row ' + (i + 1) + ': ' + parsed.error);
                const field = tr.querySelector(parsed.field);
                if (field && !field.disabled) {
                    field.focus({ preventScroll: true });
                    tr.scrollIntoView({ block: 'center', behavior: 'smooth' });
                }
                return;
            }
            pending.push({
                tr: tr,
                data: parsed.data,
                id: tr.dataset.id,
                isNew: tr.dataset.new === '1'
            });
        }
        if (!pending.length) {
            banner('No unsaved changes.', false);
            return;
        }
        try {
            for (const p of pending) {
                if (p.isNew) {
                    await Api.post('/api/smallcases/' + state.report.id + '/transactions', p.data);
                } else {
                    await Api.put('/api/smallcases/' + state.report.id
                        + '/transactions/' + p.id, p.data);
                }
            }
            banner('Changes saved.', false);
            await loadReport(state.report.id);
        } catch (err) {
            showGridError(err.message);
        }
    }

    async function deleteRow(tr) {
        if (!window.confirm('Delete this row? The row is soft-deleted and kept for audit.')) {
            return;
        }
        if (tr.dataset.new === '1') {
            tr.remove();
            updateDirtyNote();
            return;
        }
        try {
            await Api.del('/api/smallcases/' + state.report.id
                + '/transactions/' + tr.dataset.id);
            banner('Row deleted.', false);
            await loadReport(state.report.id);
        } catch (err) {
            showGridError(err.message);
        }
    }

    function addRow() {
        if (!state.report) return;
        clearGridError();
        const investors = state.report.investors || [];
        const defaultInvestor = investors.length ? String(investors[0].id) : '';
        const tbody = byId('scGrid').querySelector('tbody');
        tbody.insertAdjacentHTML('beforeend',
            rowHtml({ id: null, investorId: defaultInvestor || null, actualCost: 0, currentInvestment: 0 }));
        const tr = tbody.lastElementChild;
        tr.classList.add('sc-dirty');
        applyTypeState(tr);
        updateDirtyNote();
        tr.querySelector('.sc-inv-date').focus();
    }

    // --------------------------------------------------------------- setup --

    function setup() {
        const grid = byId('scGrid');
        if (!grid) return;

        // SC_V4 #2: put the scheme dropdown in the top title bar next to the
        // page title, so the page starts directly with the scheme header.
        const selector = byId('scSelector');
        const topbarTitle = document.querySelector('.topbar .topbar-title');
        if (selector && topbarTitle) {
            topbarTitle.insertAdjacentElement('afterend', selector);
            selector.style.display = '';
        }

        const tbody = grid.querySelector('tbody');

        tbody.addEventListener('input', e => {
            const tr = e.target.closest('tr');
            if (!tr) return;
            tr.classList.add('sc-dirty');
            if (e.target.classList.contains('sc-investor')) {
                tr.dataset.investorId = e.target.value;
            }
            updateCost(tr);
            updateDirtyNote();
        });

        tbody.addEventListener('change', e => {
            const tr = e.target.closest('tr');
            if (!tr) return;
            tr.classList.add('sc-dirty');
            if (e.target.classList.contains('sc-investor')) {
                tr.dataset.investorId = e.target.value;
            }
            if (e.target.classList.contains('sc-investment-type')) {
                applyTypeState(tr);
            }
            updateDirtyNote();
        });

        tbody.addEventListener('focusout', e => {
            if (e.target.classList.contains('sc-amt')) {
                const value = num(e.target.value);
                e.target.value = value === null ? '' : money(value);
                updateCost(e.target.closest('tr'));
            }
        });

        tbody.addEventListener('click', e => {
            const button = e.target.closest('.sc-delete');
            if (!button) return;
            deleteRow(button.closest('tr')).catch(err => showGridError(err.message));
        });

        byId('scSelector').addEventListener('change', e => {
            selectSmallcase(Number(e.target.value)).catch(err => banner(err.message, true));
        });

        byId('scRealizedInput').addEventListener('change', () => {
            saveHeaderValue('realized-gains', 'scRealizedInput')
                .catch(err => banner(err.message, true));
        });
        byId('scCurrentInput').addEventListener('change', () => {
            saveHeaderValue('current-returns', 'scCurrentInput')
                .catch(err => banner(err.message, true));
        });

        byId('scNewBtn').addEventListener('click', () => {
            window.location.href = '/smallcases/smallcase-setup.html';
        });

        byId('scAddRow').addEventListener('click', addRow);
        byId('scSave').addEventListener('click', () => {
            saveChanges().catch(err => showGridError(err.message));
        });
        byId('scRefresh').addEventListener('click', () => {
            refreshList().catch(err => banner(err.message, true));
        });
        byId('scExport').addEventListener('click', () => {
            if (!state.currentId) return;
            window.location.href = '/api/smallcases/' + state.currentId
                + '/export?asOf=' + encodeURIComponent(state.asOf);
        });

        refreshList().catch(err => banner(err.message, true));
    }

    document.addEventListener('DOMContentLoaded', setup);
})();
