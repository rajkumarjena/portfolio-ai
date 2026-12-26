// SHARE_V1/SHARE_V2: Import Share Price.
// Upload a CDSL holding statement with its DP ID and Client ID. Only the
// requested DP / Client rows come into the Import Entry Grid. Accept moves a
// record into My Share Holdings as a highlighted row waiting for review there;
// Reject removes the record from this grid. Accept All / Reject All handle all
// Import Entry Grid records at once. DP ID, Client ID and the file are cleared
// from the page right after the import request.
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
        const el = byId('shImportBanner');
        if (!el) return;
        el.textContent = text;
        el.className = 'status-banner ' + (error ? 'banner-RED' : 'banner-GREEN');
        el.style.display = 'block';
        el.scrollIntoView({ block: 'nearest' });
    }

    function showImportError(text, field) {
        const el = byId('shImportError');
        if (!el) return;
        el.textContent = text;
        el.style.display = 'block';
        if (field && !field.disabled) field.focus();
    }

    function clearImportError() {
        const el = byId('shImportError');
        if (!el) return;
        el.textContent = '';
        el.style.display = 'none';
    }

    // ------------------------------------------------ processing progress --

    // SHARE_V2 A: the bar stays below the Import button while the request is
    // running. It moves toward 95% during processing and shows 100% when done.
    let progressTimer = null;
    let progressHideTimer = null;
    let progressValue = 0;

    function setProgress(pct) {
        progressValue = pct;
        const bar = byId('shProgressBar');
        const wrap = byId('shProgressWrap');
        const text = byId('shProgressText');
        if (!bar || !wrap || !text) return;
        bar.style.width = pct.toFixed(1) + '%';
        text.textContent = 'Processing... ' + Math.round(pct) + '%';
        wrap.setAttribute('aria-valuenow', String(Math.round(pct)));
    }

    function startProgress() {
        const wrap = byId('shProgressWrap');
        if (!wrap) return;
        if (progressHideTimer) {
            clearTimeout(progressHideTimer);
            progressHideTimer = null;
        }
        if (progressTimer) clearInterval(progressTimer);
        wrap.style.display = 'flex';
        setProgress(0);
        progressTimer = setInterval(() => {
            if (progressValue >= 95) return;
            const next = progressValue + Math.max(0.5, (95 - progressValue) * 0.06);
            setProgress(Math.min(95, next));
        }, 250);
    }

    function stopProgress(success) {
        if (progressTimer) {
            clearInterval(progressTimer);
            progressTimer = null;
        }
        const wrap = byId('shProgressWrap');
        if (!wrap) return;
        if (success) {
            setProgress(100);
            progressHideTimer = setTimeout(() => { wrap.style.display = 'none'; }, 900);
        } else {
            wrap.style.display = 'none';
        }
    }

    // ------------------------------------------------------ grid rendering --

    function rowHtml(row) {
        return `<tr data-id="${row.id}">
            <td><input class="sh-isin" type="text" value="${esc(row.isin || '')}" disabled aria-label="ISIN"></td>
            <td><input class="sh-desc" type="text" value="${esc(row.description || '')}" disabled title="${esc(row.description || '')}" aria-label="ISIN description"></td>
            <td><input class="sh-num sh-bal" type="text" inputmode="numeric" value="${esc(fmtInput(row.currentBalance))}" aria-label="Current balance"></td>
            <td><input class="sh-num sh-pledge" type="text" inputmode="numeric" value="${esc(fmtInput(row.pledgeBalance))}" aria-label="Pledge balance"></td>
            <td><input class="sh-num sh-close" type="text" inputmode="decimal" value="${esc(fmtInput(row.closingPrice))}" aria-label="Closing price"></td>
            <td><button type="button" class="small good sh-tick sh-import-accept" title="Accept" aria-label="Accept record">&#10003;</button></td>
            <td><button type="button" class="small danger sh-cross sh-import-reject" title="Reject" aria-label="Reject record">&#10005;</button></td>
        </tr>`;
    }

    function render(rows) {
        const tbody = byId('shImportGrid').querySelector('tbody');
        const list = rows || [];
        if (!list.length) {
            tbody.innerHTML = '<tr><td colspan="7" class="hint">Import Entry Grid is empty. '
                + 'Import a CDSL report above.</td></tr>';
        } else {
            tbody.innerHTML = list.map(rowHtml).join('');
        }
        const acceptAllBtn = byId('shAcceptAll');
        const rejectAllBtn = byId('shRejectAll');
        if (acceptAllBtn) acceptAllBtn.disabled = !list.length;
        if (rejectAllBtn) rejectAllBtn.disabled = !list.length;
    }

    // SHARE_V2 G: balances are whole numbers; Closing Price can be whole or decimal.
    function stockLabel(tr) {
        const desc = (tr.querySelector('.sh-desc') && tr.querySelector('.sh-desc').value || '').trim();
        const isin = (tr.querySelector('.sh-isin') && tr.querySelector('.sh-isin').value || '').trim();
        return desc || isin || 'Import record';
    }

    function withStock(label, tr) {
        const name = stockLabel(tr);
        return name ? (label + ' (' + name + ')') : label;
    }

    function readValues(tr) {
        const fields = [
            ['.sh-bal', 'Current Balance', true],
            ['.sh-pledge', 'Pledge Balance', true],
            ['.sh-close', 'Closing Price', false]
        ];
        const values = {};
        const keys = ['currentBalance', 'pledgeBalance', 'closingPrice'];
        for (let i = 0; i < fields.length; i++) {
            const field = tr.querySelector(fields[i][0]);
            const value = parseNum(field.value);
            if (value === null) {
                return { error: withStock(fields[i][1] + ' is required', tr), field: field };
            }
            if (isNaN(value)) {
                return { error: withStock(fields[i][1] + ' must be a number', tr), field: field };
            }
            if (value < 0) {
                return { error: withStock(fields[i][1] + ' cannot be negative', tr), field: field };
            }
            if (fields[i][2] && !Number.isInteger(value)) {
                return { error: withStock(fields[i][1] + ' must be a whole number', tr), field: field };
            }
            values[keys[i]] = value;
        }
        return { data: values };
    }

    // ----------------------------------------------------------- API calls --

    async function load() {
        render(await Api.get('/api/shares/import'));
    }

    async function saveRow(tr) {
        const parsed = readValues(tr);
        if (parsed.error) return;
        try {
            // Save the edited values without re-rendering, so the user keeps
            // focus in the grid while moving between fields.
            await Api.put('/api/shares/import/' + tr.dataset.id, parsed.data);
        } catch (err) {
            banner(err.message, true);
        }
    }

    async function acceptRow(tr) {
        clearImportError();
        const parsed = readValues(tr);
        if (parsed.error) {
            showImportError(parsed.error, parsed.field);
            return;
        }
        try {
            render(await Api.post('/api/shares/import/' + tr.dataset.id + '/accept', parsed.data));
            banner('Record accepted. It is now in My Share Holdings with Accept and Reject buttons enabled for review.', false);
        } catch (err) {
            banner(err.message, true);
        }
    }

    async function rejectRow(tr) {
        clearImportError();
        if (!window.confirm('Reject this record? It is removed from the Import Entry Grid and My Share Holdings is not changed.')) {
            return;
        }
        try {
            render(await Api.del('/api/shares/import/' + tr.dataset.id));
            banner('Record rejected.', false);
        } catch (err) {
            banner(err.message, true);
        }
    }

    // SHARE_V2 D/F: Accept All sends every grid row with its edited values and
    // moves all of them into My Share Holdings at once.
    async function acceptAll() {
        clearImportError();
        const tbody = byId('shImportGrid').querySelector('tbody');
        const trs = Array.from(tbody.querySelectorAll('tr[data-id]'));
        if (!trs.length) {
            banner('There are no records in the Import Entry Grid to accept.', true);
            return;
        }
        const items = [];
        for (const tr of trs) {
            const parsed = readValues(tr);
            if (parsed.error) {
                showImportError(parsed.error, parsed.field);
                return;
            }
            items.push({
                id: Number(tr.dataset.id),
                currentBalance: parsed.data.currentBalance,
                pledgeBalance: parsed.data.pledgeBalance,
                closingPrice: parsed.data.closingPrice
            });
        }
        if (!window.confirm('Accept all ' + trs.length + ' records? They move from the Import Entry Grid to My Share Holdings for review.')) {
            return;
        }
        try {
            render(await Api.post('/api/shares/import/accept-all', items));
            banner('All records accepted. They are now in My Share Holdings with Accept and Reject buttons enabled for review.', false);
        } catch (err) {
            banner(err.message, true);
        }
    }

    // SHARE_V2 E/F: Reject All removes every Import Entry Grid record at once.
    async function rejectAll() {
        clearImportError();
        const tbody = byId('shImportGrid').querySelector('tbody');
        const trs = Array.from(tbody.querySelectorAll('tr[data-id]'));
        if (!trs.length) {
            banner('There are no records in the Import Entry Grid to reject.', true);
            return;
        }
        if (!window.confirm('Reject all ' + trs.length + ' records? They are removed from the Import Entry Grid and My Share Holdings is not changed.')) {
            return;
        }
        try {
            render(await Api.post('/api/shares/import/reject-all'));
            banner('All records rejected and removed from the Import Entry Grid.', false);
        } catch (err) {
            banner(err.message, true);
        }
    }

    function setup() {
        const form = byId('shImportForm');
        if (!form) return;
        const tbody = byId('shImportGrid').querySelector('tbody');

        form.addEventListener('submit', async e => {
            e.preventDefault();
            clearImportError();
            const dpIdField = byId('shDpId');
            const clientIdField = byId('shClientId');
            const fileField = byId('shReportFile');
            const dpId = dpIdField.value.trim();
            const clientId = clientIdField.value.trim();
            const file = fileField.files[0];
            if (!dpId) {
                banner('DP ID is required to read the CDSL report.', true);
                dpIdField.focus();
                return;
            }
            if (!clientId) {
                banner('Client ID is required to read the CDSL report.', true);
                clientIdField.focus();
                return;
            }
            if (!file) {
                banner('Select the CDSL report PDF.', true);
                fileField.focus();
                return;
            }
            const fileName = file.name || 'file';
            const button = byId('shImportBtn');
            button.disabled = true;
            banner('Reading the CDSL report. This can take some time for a large report.', false);
            startProgress();
            let success = false;
            try {
                const body = new FormData();
                body.append('file', file);
                body.append('dpId', dpId);
                body.append('clientId', clientId);
                const res = await window.fetch('/api/shares/import', { method: 'POST', body: body });
                const text = await res.text();
                let data = null;
                try {
                    data = text ? JSON.parse(text) : null;
                } catch (parseError) {
                    data = null;
                }
                if (!res.ok) {
                    let message = (data && data.message) || 'Unable to import the CDSL report';
                    // SHARE_V2 B: name the file when the DP ID / Client ID is not in it.
                    if (message.indexOf('No data found for the given DP ID or Client ID') === 0) {
                        message = 'No data found for the given DP ID or Client ID in Import file (' + fileName + ').';
                    }
                    throw new Error(message);
                }
                const rows = data || [];
                render(rows);
                success = true;
                banner(rows.length + ' record' + (rows.length === 1 ? '' : 's')
                    + ' loaded into the Import Entry Grid. Accept or reject each record.', false);
            } catch (err) {
                banner(err.message, true);
            } finally {
                stopProgress(success);
                // SHARE_V1 B.g/h: DP ID, Client ID and the report file are not
                // kept anywhere on the page after the import request.
                dpIdField.value = '';
                clientIdField.value = '';
                fileField.value = '';
                button.disabled = false;
            }
        });

        tbody.addEventListener('change', e => {
            const tr = e.target.closest('tr');
            if (!tr || !tr.dataset.id) return;
            if (e.target.classList.contains('sh-num')) {
                const value = parseNum(e.target.value);
                e.target.value = value === null || isNaN(value) ? e.target.value : fmtInput(value);
                saveRow(tr);
            }
        });

        tbody.addEventListener('click', e => {
            const tr = e.target.closest('tr');
            if (!tr || !tr.dataset.id) return;
            if (e.target.closest('.sh-import-accept')) {
                acceptRow(tr);
            } else if (e.target.closest('.sh-import-reject')) {
                rejectRow(tr);
            }
        });

        const acceptAllBtn = byId('shAcceptAll');
        if (acceptAllBtn) acceptAllBtn.addEventListener('click', acceptAll);
        const rejectAllBtn = byId('shRejectAll');
        if (rejectAllBtn) rejectAllBtn.addEventListener('click', rejectAll);

        load().catch(err => banner(err.message, true));
    }

    document.addEventListener('DOMContentLoaded', setup);
})();
