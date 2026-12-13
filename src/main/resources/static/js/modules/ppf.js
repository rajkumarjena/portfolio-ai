// FIX_INCOME_V1 2b: PPF account setup, deposits with the yearly limit tracker,
// annual interest credits and the maturity screen. One script serves the three
// PPF pages - each setup function returns at once when its form is absent.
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

        try {
            const view = await Api.get('/api/ppf');
            if (view.configured) {
                form.accountNumber.value = view.accountNumber || '';
                form.bankName.value = view.bankName || '';
                form.openingDate.value = view.openingDate || '';
                form.openingBalance.value = view.openingBalance;
                form.interestRate.value = view.interestRate;
                form.extensionYears.value = view.extensionYears;
                form.notes.value = view.notes || '';
                form.querySelector('button[type="submit"]').textContent = 'Update PPF Account';
            }
        } catch (err) {
            banner(err.message, true);
        }

        form.addEventListener('submit', async e => {
            e.preventDefault();
            const data = Object.fromEntries(new FormData(form));
            data.openingBalance = num(data.openingBalance);
            data.interestRate = num(data.interestRate);
            data.extensionYears = parseInt(data.extensionYears, 10) || 0;
            try {
                await Api.post('/api/ppf/account', data);
                banner('PPF account saved.', false);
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
                    <td>${esc(row.depositDate)}</td>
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

    // ------------------------------------------- forecast inside PPF Returns
    function renderForecast(f) {
        const box = byId('ppfForecastResult');
        if (!box) return;
        const rows = f.rows || [];
        let html = `<p class="hint">Balance on ${esc(f.targetDate)}</p>
            <div class="value">${money(f.projectedBalance)}</div>
            <p class="hint">Yearly deposit ${money(f.annualDeposit)}. You add ${money(f.totalDeposits)} and the bank credits ${money(f.totalInterest)} at ${f.interestRate}%.</p>`;
        if (!rows.length) {
            html += '<p class="hint">Choose a later year to see one full year of interest.</p>';
        } else {
            html += `<table class="data-table">
                <thead><tr><th>Year</th><th>Deposit</th><th>Interest</th><th>Balance</th></tr></thead>
                <tbody>${rows.map(row => `<tr>
                    <td>${esc(row.financialYear)}</td>
                    <td class="amt">${row.deposit > 0 ? money(row.deposit) : '-'}</td>
                    <td class="amt">${money(row.interest)}</td>
                    <td class="amt">${money(row.closingBalance)}</td>
                </tr>`).join('')}</tbody></table>`;
        }
        box.className = 'pf-forecast-result';
        box.innerHTML = html;
    }

    function setupForecastForm() {
        const form = byId('ppfForecastForm');
        if (!form) return;

        const now = new Date();
        const thisYearDeposit = new Date(now.getFullYear(), 3, 5);
        const firstDepositYear = now > thisYearDeposit
            ? now.getFullYear() + 1 : now.getFullYear();
        form.depositDate.value = firstDepositYear + '-04-05';
        form.annualDeposit.value = 10000;
        form.forecastYear.value = now.getFullYear() + 5;

        form.addEventListener('submit', async e => {
            e.preventDefault();
            try {
                const forecast = await Api.post('/api/ppf/forecast', {
                    depositDate: form.depositDate.value,
                    annualDeposit: num(form.annualDeposit.value),
                    forecastYear: parseInt(form.forecastYear.value, 10)
                });
                renderForecast(forecast);
            } catch (err) {
                banner(err.message, true);
            }
        });
    }

    // ----------------------------------------------------------- view screen
    async function setupViewPage() {
        const cards = byId('ppfCards');
        if (!cards) return;

        const interestForm = byId('ppfInterestForm');
        const interestTable = byId('ppfInterestTable');
        const depositTable = byId('ppfViewDepositTable');
        const forecastForm = byId('ppfForecastForm');
        const creditedDate = interestForm.querySelector('[name="creditedDate"]');
        creditedDate.value = today();

        async function refresh() {
            const view = await Api.get('/api/ppf');
            if (!view.configured) {
                cards.innerHTML = '';
                byId('ppfMaturityNote').textContent = 'Set up the PPF account first.';
                interestForm.querySelector('button[type="submit"]').disabled = true;
                if (forecastForm) forecastForm.querySelector('button[type="submit"]').disabled = true;
                banner('Set up the PPF account first.', true);
                return;
            }

            cards.innerHTML = `
                <div class="card"><div class="label">Opening Balance</div><div class="value">${money(view.openingBalance)}</div></div>
                <div class="card"><div class="label">Total Deposits</div><div class="value">${money(view.depositsTotal)}</div></div>
                <div class="card amber"><div class="label">Interest Credited</div><div class="value">${money(view.interestTotal)}</div></div>
                <div class="card green"><div class="label">Current Balance</div><div class="value pos">${money(view.currentBalance)}</div></div>
                <div class="card"><div class="label">Maturity Date</div><div class="value">${esc(view.maturityDate || '-')}</div></div>
                <div class="card"><div class="label">FY ${esc(view.financialYear)} Deposits</div><div class="value">${money(view.financialYearDeposits)} / ${money(view.financialYearLimit)}</div></div>`;

            byId('ppfMaturityNote').textContent = view.matured
                ? 'The ' + view.lockInYears + '-year lock-in is complete. The account matures on '
                    + view.maturityDate + ' and can be extended in blocks of five years.'
                : 'Locked until ' + view.maturityDate + ' (' + view.lockInYears
                    + ' years from the opening date).';
            byId('ppfInterestTotal').textContent = money(view.interestTotal);

            interestTable.querySelector('tbody').innerHTML = view.interestCredits.map(row => `
                <tr>
                    <td>${esc(row.financialYear)}</td>
                    <td class="amt">${money(row.interestAmount)}</td>
                    <td>${esc(row.creditedDate)}</td>
                    <td class="left">${esc(row.notes)}</td>
                    <td><button type="button" class="danger small" data-delete-interest="${row.id}">Delete</button></td>
                </tr>`).join('');

            depositTable.querySelector('tbody').innerHTML = view.deposits.map(row => `
                <tr>
                    <td>${esc(row.depositDate)}</td>
                    <td class="amt">${money(row.amount)}</td>
                    <td>${typeLabel(row.depositType)}</td>
                </tr>`).join('');
        }

        try {
            await refresh();
        } catch (err) {
            banner(err.message, true);
        }

        interestForm.addEventListener('submit', async e => {
            e.preventDefault();
            const data = Object.fromEntries(new FormData(interestForm));
            data.interestAmount = num(data.interestAmount);
            try {
                await Api.post('/api/ppf/interest', data);
                interestForm.reset();
                creditedDate.value = today();
                await refresh();
                banner('Interest credit added.', false);
            } catch (err) {
                banner(err.message, true);
            }
        });

        interestTable.addEventListener('click', async e => {
            const button = e.target.closest('[data-delete-interest]');
            if (!button) return;
            if (!confirm('Delete this interest credit?')) return;
            try {
                await Api.del('/api/ppf/interest/' + button.dataset.deleteInterest);
                await refresh();
                banner('Interest credit deleted.', false);
            } catch (err) {
                banner(err.message, true);
            }
        });
    }

    document.addEventListener('DOMContentLoaded', () => {
        setupAccountForm();
        setupDepositPage();
        setupForecastForm();
        setupViewPage();
    });
})();
