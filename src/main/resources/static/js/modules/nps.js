// APY-NPS.md 2-10: National Pension System Tier I - the account and scheme
// allocation screen, the valuation entry screen (units and NAV per scheme) and
// the report. One script serves the three NPS pages.
(function () {
    'use strict';

    const money = n => (Number(n) || 0).toLocaleString('en-IN', { maximumFractionDigits: 2 });
    const units4 = n => (Number(n) || 0).toLocaleString('en-IN', { maximumFractionDigits: 4 });
    const num = v => {
        const n = parseFloat(v);
        return isNaN(n) ? 0 : n;
    };
    const byId = id => document.getElementById(id);
    const esc = s => String(s == null ? '' : s)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;');
    const fmtDate = value => {
        if (!value) return '-';
        const parts = String(value).split('-');
        return parts.length === 3 ? parts[2] + '/' + parts[1] + '/' + parts[0] : value;
    };
    const field = (form, name) => form.querySelector('[name="' + name + '"]');

    function today() {
        const d = new Date();
        return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0')
            + '-' + String(d.getDate()).padStart(2, '0');
    }

    function addYears(dateText, years) {
        const d = dateText ? new Date(dateText + 'T00:00:00') : new Date();
        d.setFullYear(d.getFullYear() + years);
        return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0')
            + '-' + String(d.getDate()).padStart(2, '0');
    }

    function banner(text, error) {
        const el = byId('pfBanner');
        if (!el) return;
        el.textContent = text;
        el.className = 'status-banner ' + (error ? 'banner-RED' : 'banner-GREEN');
        el.style.display = 'block';
    }

    const DEFAULT_SCHEMES = [
        { schemeName: 'NPS TRUST- A/C HDFC PENSION FUND MANAGEMENT LIMITED SCHEME E - TIER I POP', contributionPercent: 75 },
        { schemeName: 'NPS TRUST- A/C HDFC PENSION FUND MANAGEMENT LIMITED SCHEME C - TIER I POP', contributionPercent: 15 },
        { schemeName: 'NPS TRUST- A/C HDFC PENSION FUND MANAGEMENT LIMITED SCHEME G - TIER I POP', contributionPercent: 10 }
    ];

    // ------------------------------------------------------- account screen
    async function setupAccountPage() {
        const form = byId('npsAccountForm');
        if (!form) return;
        const rowsBox = byId('npsSchemeRows');
        const addButton = byId('npsAddScheme');

        function updateSchemeSum() {
            let sum = 0;
            rowsBox.querySelectorAll('.nps-scheme-pct').forEach(input => { sum += num(input.value); });
            const label = byId('npsSchemeSum');
            label.textContent = money(sum) + '%';
            label.style.color = Math.abs(sum - 100) > 0.01 ? '#b42318' : '';
        }

        function addSchemeRow(name, percent) {
            const row = document.createElement('div');
            row.className = 'pf-scheme-row';
            row.innerHTML = `<input type="text" class="nps-scheme-name" maxlength="180" placeholder="Scheme name">`
                + `<input type="number" class="nps-scheme-pct" min="0" max="100" step="0.01" placeholder="%">`
                + `<button type="button" class="danger small nps-scheme-remove">Remove</button>`;
            row.querySelector('.nps-scheme-name').value = name || '';
            row.querySelector('.nps-scheme-pct').value = percent == null ? '' : percent;
            rowsBox.appendChild(row);
            updateSchemeSum();
        }

        function renderSchemes(schemes) {
            rowsBox.innerHTML = '';
            if (schemes && schemes.length) {
                schemes.forEach(s => addSchemeRow(s.schemeName, s.contributionPercent));
            } else {
                DEFAULT_SCHEMES.forEach(s => addSchemeRow(s.schemeName, s.contributionPercent));
            }
            updateSchemeSum();
        }

        function fillForm(view) {
            ['pran', 'pranGeneratedDate', 'popName', 'popRegNo', 'corporateName', 'corporateNo',
                'tierStatus', 'investmentOption', 'nomineeName', 'nomineePercentage',
                'monthlyContribution', 'contributionStartDate', 'xirrPercent', 'notes']
                .forEach(name => {
                    const input = field(form, name);
                    if (input) input.value = view[name] == null ? '' : view[name];
                });
            if (!view.configured) {
                if (!field(form, 'popName').value) field(form, 'popName').value = 'HDFC PENSION MANAGEMENT COMPANY LIMITED';
                if (!field(form, 'popRegNo').value) field(form, 'popRegNo').value = '1615939';
                if (!field(form, 'tierStatus').value) field(form, 'tierStatus').value = 'Active';
                if (!field(form, 'investmentOption').value) field(form, 'investmentOption').value = 'Active Choice';
            }
            form.querySelector('button[type="submit"]').textContent =
                view.configured ? 'Update NPS Account' : 'Save NPS Account';
        }

        async function refresh() {
            const view = await Api.get('/api/nps');
            fillForm(view);
            renderSchemes(view.schemes);
        }

        try {
            await refresh();
        } catch (err) {
            banner(err.message, true);
        }

        addButton.addEventListener('click', () => addSchemeRow('', ''));
        rowsBox.addEventListener('click', e => {
            const button = e.target.closest('.nps-scheme-remove');
            if (!button) return;
            button.closest('.pf-scheme-row').remove();
            updateSchemeSum();
        });
        rowsBox.addEventListener('input', updateSchemeSum);

        form.addEventListener('submit', async e => {
            e.preventDefault();
            const data = Object.fromEntries(new FormData(form));
            ['nomineePercentage', 'monthlyContribution', 'xirrPercent']
                .forEach(name => { data[name] = num(data[name]); });
            ['pranGeneratedDate', 'contributionStartDate']
                .forEach(name => { if (!data[name]) data[name] = null; });
            data.schemes = Array.from(rowsBox.querySelectorAll('.pf-scheme-row'))
                .map(row => ({
                    schemeName: row.querySelector('.nps-scheme-name').value,
                    contributionPercent: num(row.querySelector('.nps-scheme-pct').value)
                }))
                .filter(s => s.schemeName.trim() !== '' || s.contributionPercent > 0);
            try {
                const view = await Api.post('/api/nps/account', data);
                fillForm(view);
                renderSchemes(view.schemes);
                banner('NPS account and schemes saved.', false);
            } catch (err) {
                banner(err.message, true);
            }
        });
    }

    // ------------------------------------------------------ valuation screen
    async function setupValuationPage() {
        const form = byId('npsValuationForm');
        if (!form) return;
        const schemeBody = byId('npsValSchemeTable').querySelector('tbody');
        const dateInput = field(form, 'valuationDate');
        dateInput.value = today();
        dateInput.max = today();
        let schemes = [];

        function renderSchemeInputs() {
            schemeBody.innerHTML = schemes.map(s => `
                <tr>
                    <td class="left">${esc(s.schemeName)}</td>
                    <td class="amt">${money(s.contributionPercent)}</td>
                    <td class="amt"><input type="number" class="nps-units" data-scheme-id="${s.id}" min="0" step="0.0001" required></td>
                    <td class="amt"><input type="number" class="nps-nav" data-scheme-id="${s.id}" min="0.0001" step="0.0001" required></td>
                    <td class="amt nps-val">0</td>
                </tr>`).join('');
        }

        function recalcRow(input) {
            const row = input.closest('tr');
            const units = num(row.querySelector('.nps-units').value);
            const nav = num(row.querySelector('.nps-nav').value);
            row.querySelector('.nps-val').textContent = money(units * nav);
        }

        function renderTables(view) {
            const valuations = view.valuations || [];
            byId('npsValuationTable').querySelector('tbody').innerHTML = valuations.length
                ? valuations.map(v => `
                    <tr>
                        <td>${fmtDate(v.valuationDate)}</td>
                        <td class="amt">${money(v.totalContribution)}</td>
                        <td class="amt">${money(v.value)}</td>
                        <td class="left">${esc(v.notes)}</td>
                        <td><button type="button" class="danger small" data-delete-valuation="${v.id}">Delete</button></td>
                    </tr>`).join('')
                : '<tr><td colspan="5" class="hint">No valuation recorded yet.</td></tr>';

            const lineRows = [];
            valuations.forEach(v => {
                (v.lines || []).forEach(line => {
                    lineRows.push(`<tr>
                        <td>${fmtDate(v.valuationDate)}</td>
                        <td class="left">${esc(line.schemeName)}</td>
                        <td class="amt">${units4(line.units)}</td>
                        <td class="amt">${units4(line.nav)}</td>
                        <td class="amt">${money(line.value)}</td>
                    </tr>`);
                });
            });
            byId('npsValuationLinesTable').querySelector('tbody').innerHTML = lineRows.length
                ? lineRows.join('')
                : '<tr><td colspan="5" class="hint">No scheme units recorded yet.</td></tr>';
        }

        async function refresh() {
            const view = await Api.get('/api/nps');
            if (!view.configured) {
                form.querySelector('button[type="submit"]').disabled = true;
                banner('Set up the NPS account and schemes first, then record a valuation.', true);
                schemeBody.innerHTML = '';
                byId('npsValuationTable').querySelector('tbody').innerHTML = '';
                byId('npsValuationLinesTable').querySelector('tbody').innerHTML = '';
                return;
            }
            schemes = view.schemes || [];
            form.querySelector('button[type="submit"]').disabled = false;
            renderSchemeInputs();
            renderTables(view);
        }

        try {
            await refresh();
        } catch (err) {
            banner(err.message, true);
        }

        schemeBody.addEventListener('input', e => {
            if (e.target.classList.contains('nps-units') || e.target.classList.contains('nps-nav')) {
                recalcRow(e.target);
            }
        });

        form.addEventListener('submit', async e => {
            e.preventDefault();
            const data = {
                valuationDate: dateInput.value,
                totalContribution: num(field(form, 'totalContribution').value),
                notes: field(form, 'notes').value,
                lines: schemes.map(s => {
                    const unitsInput = schemeBody.querySelector('.nps-units[data-scheme-id="' + s.id + '"]');
                    const navInput = schemeBody.querySelector('.nps-nav[data-scheme-id="' + s.id + '"]');
                    return {
                        schemeId: s.id,
                        units: num(unitsInput ? unitsInput.value : 0),
                        nav: num(navInput ? navInput.value : 0)
                    };
                })
            };
            try {
                const view = await Api.post('/api/nps/valuations', data);
                field(form, 'totalContribution').value = '';
                field(form, 'notes').value = '';
                schemes = view.schemes || [];
                renderSchemeInputs();
                renderTables(view);
                banner('NPS valuation saved.', false);
            } catch (err) {
                banner(err.message, true);
            }
        });

        byId('npsValuationTable').addEventListener('click', async e => {
            const button = e.target.closest('[data-delete-valuation]');
            if (!button) return;
            if (!confirm('Delete this NPS valuation and its scheme units?')) return;
            try {
                await Api.del('/api/nps/valuations/' + button.dataset.deleteValuation);
                await refresh();
                banner('NPS valuation deleted.', false);
            } catch (err) {
                banner(err.message, true);
            }
        });
    }

    // --------------------------------------------------------- report screen
    async function setupViewPage() {
        const cards = byId('npsCards');
        if (!cards) return;
        const dateInput = byId('npsReportDate');
        dateInput.value = today();
        dateInput.max = today();
        const projectionForm = byId('npsProjectionForm');
        projectionForm.targetDate.value = addYears(today(), 5);
        const projectionMonthlyInput = byId('npsProjectionMonthly');
        let monthlyPrefilled = false;

        function renderProjection(report) {
            const box = byId('npsProjectionResult');
            if (!report.projectedValue && !report.targetDate) {
                box.innerHTML = '<p class="hint">Pick a future date to see the value at the fed XIRR %.</p>';
                return;
            }
            box.innerHTML = `
                <p class="hint">Value on ${fmtDate(report.targetDate)} at ${money(report.xirrPercent)}% XIRR</p>
                <div class="value">${money(report.projectedValue)}</div>
                <p class="hint">Adding ${money(report.projectionMonthlyContribution)} each month for
                    ${report.projectionMonths} months (${money(report.futureContribution)} more), taking
                    the total contribution to ${money(report.totalContributionAtProjection)}.</p>`;
        }

        function render(report) {
            byId('npsCards').innerHTML = `
                <div class="card"><div class="label">Total Contribution</div><div class="value">${money(report.totalContribution)}</div></div>
                <div class="card green"><div class="label">Current Market Value</div><div class="value pos">${money(report.currentValue)}</div></div>
                <div class="card amber"><div class="label">Notional Gain / Loss</div><div class="value">${money(report.gain)} (${money(report.gainPercent)}%)</div></div>
                <div class="card"><div class="label">XIRR</div><div class="value">${money(report.xirrPercent)}%</div></div>`;

            byId('npsPran').textContent = report.pran || '-';
            byId('npsSubscriber').textContent = report.subscriberName || '-';
            byId('npsPop').textContent = report.popName || '-';
            byId('npsTier').textContent = report.tierStatus || '-';
            byId('npsNominee').textContent = report.nomineeName
                ? report.nomineeName + ' (' + money(report.nomineePercentage) + '%)' : '-';
            byId('npsMonthly').textContent = money(report.monthlyContribution);
            byId('npsNavDate').textContent = fmtDate(report.valuationDate);

            byId('npsSchemeTable').querySelector('tbody').innerHTML = (report.schemes || []).map(row => `
                <tr>
                    <td class="left">${esc(row.schemeName)}</td>
                    <td class="amt">${money(row.contributionPercent)}</td>
                    <td class="amt">${units4(row.units)}</td>
                    <td class="amt">${units4(row.nav)}</td>
                    <td class="amt">${money(row.value)}</td>
                    <td class="amt">${money(row.allocatedContribution)}</td>
                    <td class="amt${row.gain < 0 ? ' neg' : ''}">${money(row.gain)}</td>
                    <td class="amt${row.returnPercent < 0 ? ' neg' : ''}">${money(row.returnPercent)}</td>
                </tr>`).join('');

            if (!monthlyPrefilled && projectionMonthlyInput) {
                projectionMonthlyInput.value = report.monthlyContribution;
                monthlyPrefilled = true;
            }

            if (report.noValuationYet) {
                byId('npsValueNote').textContent = 'No NPS valuation is recorded on or before '
                    + fmtDate(report.reportDate) + '. Record the scheme units and NAV on the '
                    + 'Record NPS Valuation page.';
            } else {
                byId('npsValueNote').textContent = 'Valued at the NAV recorded on '
                    + fmtDate(report.valuationDate) + '. '
                    + (report.laterContributions > 0
                        ? report.laterContributions + ' monthly contributions after that date are added at '
                            + 'that NAV (' + money(report.monthlyContribution) + ' split by allocation %).'
                        : 'No monthly contribution falls after that date.');
            }

            const history = report.history || [];
            byId('npsHistoryTable').querySelector('tbody').innerHTML = history.length
                ? history.map(row => `
                    <tr>
                        <td>${fmtDate(row.valuationDate)}</td>
                        <td class="amt">${money(row.totalContribution)}</td>
                        <td class="amt">${money(row.value)}</td>
                        <td class="amt${row.gain < 0 ? ' neg' : ''}">${money(row.gain)}</td>
                    </tr>`).join('')
                : '<tr><td colspan="4" class="hint">No valuation recorded yet.</td></tr>';

            renderProjection(report);
        }

        async function load(targetDate) {
            const params = new URLSearchParams();
            if (dateInput.value) params.set('date', dateInput.value);
            if (targetDate) {
                params.set('targetDate', targetDate);
                if (projectionMonthlyInput && projectionMonthlyInput.value !== '') {
                    params.set('monthlyContribution', projectionMonthlyInput.value);
                }
            }
            const report = await Api.get('/api/nps/report?' + params.toString());
            if (!report.configured) {
                banner('Set up the NPS account first.', true);
                cards.innerHTML = '';
                byId('npsSchemeTable').querySelector('tbody').innerHTML = '';
                byId('npsHistoryTable').querySelector('tbody').innerHTML = '';
                return;
            }
            render(report);
        }

        try {
            await load();
        } catch (err) {
            banner(err.message, true);
        }

        byId('npsShowReport').addEventListener('click', () => {
            load().catch(err => banner(err.message, true));
        });

        projectionForm.addEventListener('submit', e => {
            e.preventDefault();
            load(projectionForm.targetDate.value).catch(err => banner(err.message, true));
        });
    }

    document.addEventListener('DOMContentLoaded', () => {
        setupAccountPage();
        setupValuationPage();
        setupViewPage();
    });
})();
