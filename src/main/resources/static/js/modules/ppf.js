// FIX_INCOME_V3: PPF account header (bank picked from the client bank accounts),
// the declared PPF rate history, deposits with the yearly limit tracker, the
// yearly report and the forecast. One script serves the three PPF pages - each
// setup function returns at once when its form is absent.
(function () {
    'use strict';

    const money = n => (Number(n) || 0).toLocaleString('en-IN', { maximumFractionDigits: 2 });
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

    function banner(text, error) {
        const el = byId('pfBanner');
        if (!el) return;
        el.textContent = text;
        el.className = 'status-banner ' + (error ? 'banner-RED' : 'banner-GREEN');
        el.style.display = 'block';
    }

    function today() {
        const d = new Date();
        const month = String(d.getMonth() + 1).padStart(2, '0');
        const day = String(d.getDate()).padStart(2, '0');
        return d.getFullYear() + '-' + month + '-' + day;
    }

    const typeLabel = type => type === 'MONTHLY' ? 'Monthly' : 'Lump Sum';

    // ------------------------------------------------------- account screen
    async function setupAccountForm() {
        const form = byId('ppfAccountForm');
        if (!form) return;

        const bankSelect = byId('ppfBankSelect');
        const rateForm = byId('ppfRateForm');
        const rateTable = byId('ppfRateTable');

        function fillBanks(view) {
            const banks = view.bankAccounts || [];
            bankSelect.innerHTML = '<option value="">Choose the bank account</option>'
                + banks.map(bank => `<option value="${bank.id}">${esc(bank.bankName || 'Bank')} - ${esc(bank.accountNumber || '')}${bank.ifsc ? ' (' + esc(bank.ifsc) + ')' : ''}</option>`).join('');
            if (!banks.length) {
                bankSelect.disabled = true;
                form.querySelector('button[type="submit"]').disabled = true;
                byId('ppfBankHint').textContent = 'No bank account in the client profile. Add a bank account to the client first.';
            }
        }

        function renderRates(rates) {
            rateTable.querySelector('tbody').innerHTML = (rates || []).map(row => `
                <tr>
                    <td>${fmtDate(row.effectiveDate)}</td>
                    <td class="amt">${money(row.interestRate)}</td>
                    <td class="left">${esc(row.notes)}</td>
                    <td><button type="button" class="danger small" data-delete-rate="${row.id}">Delete</button></td>
                </tr>`).join('') || '<tr><td colspan="4" class="hint">No rate fed yet. Feed 7.10% from 01/04/2025.</td></tr>';
        }

        async function refresh() {
            const view = await Api.get('/api/ppf');
            fillBanks(view);
            renderRates(view.rates);
            if (view.configured) {
                form.accountNumber.value = view.accountNumber || '';
                form.bankAccountId.value = view.bankAccountId || '';
                form.accountOpenDate.value = view.accountOpenDate || '';
                form.maturityDate.value = view.maturityDate || '';
                form.nominee.value = view.nominee || '';
                form.status.value = view.status || 'OPEN';
                form.openingDate.value = view.openingDate || '';
                form.openingBalance.value = view.openingBalance;
                form.notes.value = '';
                form.querySelector('button[type="submit"]').textContent = 'Update PPF Account';
            }
        }

        try {
            await refresh();
        } catch (err) {
            banner(err.message, true);
        }

        form.addEventListener('submit', async e => {
            e.preventDefault();
            const data = Object.fromEntries(new FormData(form));
            data.openingBalance = num(data.openingBalance);
            data.bankAccountId = parseInt(data.bankAccountId, 10) || null;
            if (!data.maturityDate) data.maturityDate = null;
            try {
                await Api.post('/api/ppf/account', data);
                banner('PPF account saved.', false);
                await refresh();
            } catch (err) {
                banner(err.message, true);
            }
        });

        rateForm.addEventListener('submit', async e => {
            e.preventDefault();
            const data = Object.fromEntries(new FormData(rateForm));
            data.interestRate = num(data.interestRate);
            try {
                await Api.post('/api/ppf/rates', data);
                rateForm.reset();
                banner('PPF interest rate saved.', false);
                await refresh();
            } catch (err) {
                banner(err.message, true);
            }
        });

        rateTable.addEventListener('click', async e => {
            const button = e.target.closest('[data-delete-rate]');
            if (!button) return;
            if (!confirm('Delete this PPF interest rate?')) return;
            try {
                await Api.del('/api/ppf/rates/' + button.dataset.deleteRate);
                banner('PPF interest rate deleted.', false);
                await refresh();
            } catch (err) {
                banner(err.message, true);
            }
        });
    }

    // ------------------------------------------------------- deposit screen
    async function setupDepositPage() {
        const form = byId('ppfDepositForm');
        if (!form) return;

        const table = byId('ppfDepositTable');
        const dateInput = form.querySelector('[name="depositDate"]');
        dateInput.value = today();

        function renderTracker(view) {
            byId('ppfFyLabel').textContent = view.financialYear;
            byId('ppfFyDeposits').value = money(view.financialYearDeposits);
            byId('ppfFyLimit').value = money(view.financialYearLimit);
            byId('ppfFyRemaining').value = money(view.financialYearRemaining);
            const used = view.financialYearLimit > 0
                ? Math.min(100, (view.financialYearDeposits / view.financialYearLimit) * 100)
                : 0;
            byId('ppfFyBar').style.width = used + '%';
        }

        async function refresh() {
            const view = await Api.get('/api/ppf');
            if (!view.configured) {
                form.querySelector('button[type="submit"]').disabled = true;
                banner('Set up the PPF account first, then add deposits.', true);
                table.querySelector('tbody').innerHTML = '';
                return;
            }
            renderTracker(view);
            table.querySelector('tbody').innerHTML = view.deposits.map(row => `
                <tr>
                    <td>${fmtDate(row.depositDate)}</td>
                    <td class="amt">${money(row.amount)}</td>
                    <td>${typeLabel(row.depositType)}</td>
                    <td class="left">${esc(row.notes)}</td>
                    <td><button type="button" class="danger small" data-delete="${row.id}">Delete</button></td>
                </tr>`).join('');
        }

        try {
            await refresh();
        } catch (err) {
            banner(err.message, true);
        }

        form.addEventListener('submit', async e => {
            e.preventDefault();
            const data = Object.fromEntries(new FormData(form));
            data.amount = num(data.amount);
            try {
                await Api.post('/api/ppf/deposits', data);
                form.reset();
                form.querySelector('[name="depositType"]').value = 'LUMP_SUM';
                dateInput.value = today();
                await refresh();
                banner('PPF deposit added.', false);
            } catch (err) {
                banner(err.message, true);
            }
        });

        table.addEventListener('click', async e => {
            const button = e.target.closest('[data-delete]');
            if (!button) return;
            if (!confirm('Delete this PPF deposit?')) return;
            try {
                await Api.del('/api/ppf/deposits/' + button.dataset.delete);
                await refresh();
                banner('PPF deposit deleted.', false);
            } catch (err) {
                banner(err.message, true);
            }
        });
    }

    // ----------------------------------------------------------- view screen
    function renderCards(report) {
        byId('ppfCards').innerHTML = `
            <div class="card green"><div class="label">Current Corpus</div><div class="value pos">${money(report.closingBalance)}</div></div>
            <div class="card"><div class="label">Total Deposits</div><div class="value">${money(report.totalDeposits)}</div></div>
            <div class="card amber"><div class="label">Interest Credited</div><div class="value">${money(report.totalInterest)}</div></div>
            <div class="card"><div class="label">Account Status</div><div class="value">${esc(report.status || '-')}</div></div>`;
        byId('ppfMaturityNote').textContent = report.maturityDate
            ? 'The account matures on ' + fmtDate(report.maturityDate) + '.'
            : 'Feed the maturity date in the account setup.';
    }

    function renderReport(report) {
        byId('ppfBank').textContent = report.bankName || '-';
        byId('ppfAccount').textContent = report.accountNumber || '-';
        byId('ppfNominee').textContent = report.nominee || '-';
        byId('ppfMaturityDate').textContent = fmtDate(report.maturityDate);

        byId('ppfYearTable').querySelector('tbody').innerHTML = report.years.map(row => `
            <tr${row.forecast ? ' class="pf-forecast-row"' : ''}>
                <td>${esc(row.financialYear)}${row.forecast ? ' <span class="hint">(forecast)</span>' : ''}</td>
                <td class="amt">${money(row.openingBalance)}</td>
                <td class="amt">${money(row.deposits)}</td>
                <td class="amt">${money(row.interest)}</td>
                <td class="amt">${money(row.closingBalance)}</td>
            </tr>`).join('');

        byId('ppfYearTotals').innerHTML = `<div class="row head"><span></span>
                <span class="amt">Opening</span><span class="amt">Deposits</span>
                <span class="amt">Interest</span><span class="amt">Closing</span></div>
            <div class="row">
                <span>Total [ ${esc(report.financialYear)} ]</span>
                <span class="amt" data-label="Opening">${money(report.openingBalance)}</span>
                <span class="amt" data-label="Deposits">${money(report.totalDeposits)}</span>
                <span class="amt" data-label="Interest">${money(report.totalInterest)}</span>
                <span class="amt" data-label="Closing">${money(report.closingBalance)}</span>
            </div>`;

        byId('ppfInterestNote').textContent = report.interestForecast
            ? 'The rate for ' + report.financialYear + ' is ' + report.interestRate
                + '%. The year is not over, so its interest is a forecast at that rate.'
            : 'Interest for ' + report.financialYear + ' uses the declared rate of '
                + report.interestRate + '%. Each month earns its lowest balance at rate / 12, and '
                + 'the sum is credited on 31 March.';
        renderCards(report);
    }

    async function setupViewPage() {
        const cards = byId('ppfCards');
        if (!cards) return;

        const select = byId('ppfFinancialYear');

        async function loadReport(year) {
            const query = year ? '?financialYear=' + encodeURIComponent(year) : '';
            const report = await Api.get('/api/ppf/report' + query);
            if (!report.configured) {
                banner('Set up the PPF account first.', true);
                cards.innerHTML = '';
                byId('ppfYearTable').querySelector('tbody').innerHTML = '';
                byId('ppfYearTotals').innerHTML = '';
                return;
            }
            if (select.options.length !== report.financialYears.length) {
                select.innerHTML = report.financialYears
                    .map(y => `<option value="${y}">${y}</option>`).join('');
            }
            select.value = report.financialYear;
            renderReport(report);
        }

        try {
            await loadReport();
        } catch (err) {
            banner(err.message, true);
        }

        select.addEventListener('change', () => {
            loadReport(select.value).catch(err => banner(err.message, true));
        });

        setupForecastForm('/api/ppf/forecast', 'ppfForecastResult');
    }

    // --------------------------------------------------------------- forecast
    function renderForecast(box, f) {
        const rows = f.rows || [];
        let html = `<div class="pf-forecast-result">
            <p class="hint">Corpus on ${fmtDate(f.targetDate)}</p>
            <div class="value">${money(f.projectedBalance)}</div>
            <p class="hint">You invest ${money(f.totalInvestments)} more and earn ${money(f.totalInterest)}
                interest at ${money(f.interestRate)}% over ${f.months} months.</p>`;
        if (rows.length) {
            html += `<div class="table-scroll"><table class="data-table">
                <thead><tr><th>Financial Year</th><th class="amt">Opening</th>
                <th class="amt">Investments</th><th class="amt">Interest</th>
                <th class="amt">Closing</th></tr></thead>
                <tbody>${rows.map(row => `<tr>
                    <td>${esc(row.financialYear)}</td>
                    <td class="amt">${money(row.openingBalance)}</td>
                    <td class="amt">${money(row.investments)}</td>
                    <td class="amt">${money(row.interest)}</td>
                    <td class="amt">${money(row.closingBalance)}</td>
                </tr>`).join('')}</tbody></table></div>`;
        }
        html += '</div>';
        box.innerHTML = html;
    }

    function setupForecastForm(url, resultId) {
        const form = byId('ppfForecastForm');
        const box = byId(resultId);
        if (!form || !box) return;

        const inFiveYears = new Date();
        inFiveYears.setFullYear(inFiveYears.getFullYear() + 5);
        form.targetDate.value = inFiveYears.toISOString().slice(0, 10);

        form.addEventListener('submit', async e => {
            e.preventDefault();
            try {
                const forecast = await Api.post(url, {
                    monthlyInvestment: num(form.monthlyInvestment.value),
                    interestRate: num(form.interestRate.value),
                    targetDate: form.targetDate.value
                });
                renderForecast(box, forecast);
            } catch (err) {
                banner(err.message, true);
            }
        });
    }

    document.addEventListener('DOMContentLoaded', () => {
        setupAccountForm();
        setupDepositPage();
        setupViewPage();
    });
})();
