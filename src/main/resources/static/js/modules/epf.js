// FIX_INCOME_V2: EPF carried-forward balances, the declared interest rates, the
// monthly / transfer-in / withdrawal transactions and the member passbook.
// One script serves the three EPF pages - each setup function returns at once
// when its form or table is not on the page.
(function () {
    'use strict';

    const money = n => (Number(n) || 0).toLocaleString('en-IN', { maximumFractionDigits: 2 });
    const num = v => {
        const n = parseFloat(v);
        return isNaN(n) ? 0 : n;
    };
    const byId = id => document.getElementById(id);
    const localDate = d => d.getFullYear() + '-'
        + String(d.getMonth() + 1).padStart(2, '0') + '-'
        + String(d.getDate()).padStart(2, '0');
    const displayDate = iso => {
        if (!iso) return '-';
        const parts = String(iso).split('-');
        return parts.length === 3 ? parts[2] + '/' + parts[1] + '/' + parts[0] : iso;
    };
    const esc = s => String(s == null ? '' : s)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;');

    const TYPE_LABEL = {
        CONTRIBUTION: 'Contribution',
        TRANSFER_IN: 'Transfer-In / VDR',
        WITHDRAWAL: 'Withdrawal'
    };
    const typeLabel = t => TYPE_LABEL[t] || TYPE_LABEL.CONTRIBUTION;
    // Amount with a minus sign only when it moves money out of the passbook.
    const signed = (value, out) => (out && Number(value) > 0 ? '-' : '') + money(value);

    function banner(text, error) {
        const el = byId('pfBanner');
        if (!el) return;
        el.textContent = text;
        el.className = 'status-banner ' + (error ? 'banner-RED' : 'banner-GREEN');
        el.style.display = 'block';
    }

    function today() {
        return localDate(new Date());
    }

    // First April of the running financial year.
    function financialYearStart() {
        const d = new Date();
        const start = d.getMonth() + 1 >= 4 ? d.getFullYear() : d.getFullYear() - 1;
        return start;
    }

    // ------------------------------------------------------- account screen
    async function setupAccountPage() {
        const form = byId('epfAccountForm');
        if (!form) return;

        const rateForm = byId('epfRateForm');
        const rateTable = byId('epfRateTable');

        // The passbook carry-forward line is normally the last 31 March.
        form.openingDate.value = localDate(new Date(financialYearStart() - 1, 2, 31));
        rateForm.effectiveDate.value = localDate(new Date(financialYearStart(), 3, 1));

        function renderRates(rates) {
            rateTable.querySelector('tbody').innerHTML = rates.length
                ? rates.map(row => `<tr>
                    <td>${displayDate(row.effectiveDate)}</td>
                    <td class="amt">${money(row.interestRate)}</td>
                    <td class="left">${esc(row.notes)}</td>
                    <td><button type="button" class="danger small" data-delete-rate="${row.id}">Delete</button></td>
                </tr>`).join('')
                : '<tr><td colspan="4" class="hint">No rate fed yet. The passbook uses 8.25%.</td></tr>';
        }

        async function loadRates() {
            const view = await Api.get('/api/epf');
            renderRates(view.rates || []);
        }

        try {
            const view = await Api.get('/api/epf');
            if (view.configured) {
                form.uan.value = view.uan || '';
                form.employerName.value = view.employerName || '';
                form.openingDate.value = view.openingDate || form.openingDate.value;
                form.openingEmployeeBalance.value = view.openingEmployeeBalance;
                form.openingEmployerBalance.value = view.openingEmployerBalance;
                form.notes.value = view.notes || '';
                form.querySelector('button[type="submit"]').textContent = 'Update EPF Account';
            }
            renderRates(view.rates || []);
        } catch (err) {
            banner(err.message, true);
        }

        form.addEventListener('submit', async e => {
            e.preventDefault();
            const data = Object.fromEntries(new FormData(form));
            data.openingEmployeeBalance = num(data.openingEmployeeBalance);
            data.openingEmployerBalance = num(data.openingEmployerBalance);
            try {
                await Api.post('/api/epf/account', data);
                banner('EPF account saved.', false);
            } catch (err) {
                banner(err.message, true);
            }
        });

        rateForm.addEventListener('submit', async e => {
            e.preventDefault();
            const data = Object.fromEntries(new FormData(rateForm));
            data.interestRate = num(data.interestRate);
            try {
                await Api.post('/api/epf/rates', data);
                rateForm.interestRate.value = '';
                rateForm.notes.value = '';
                await loadRates();
                banner('Interest rate saved.', false);
            } catch (err) {
                banner(err.message, true);
            }
        });

        rateTable.addEventListener('click', async e => {
            const button = e.target.closest('[data-delete-rate]');
            if (!button) return;
            if (!confirm('Delete this interest rate?')) return;
            try {
                await Api.del('/api/epf/rates/' + button.dataset.deleteRate);
                await loadRates();
                banner('Interest rate deleted.', false);
            } catch (err) {
                banner(err.message, true);
            }
        });
    }

    // -------------------------------------------------- contributions screen
    async function setupContributionPage() {
        const form = byId('epfContributionForm');
        if (!form) return;

        const table = byId('epfContributionTable');
        const syncButton = byId('epfSyncButton');
        const dateInput = form.querySelector('[name="contributionDate"]');
        dateInput.value = today();

        async function refresh() {
            const view = await Api.get('/api/epf');
            if (!view.configured) {
                form.querySelector('button[type="submit"]').disabled = true;
                if (syncButton) syncButton.disabled = true;
                banner('Feed the EPF account first, then log contributions.', true);
                table.querySelector('tbody').innerHTML = '';
                return;
            }
            byId('epfEmployeeTotal').value = money(view.employeeShareTotal);
            byId('epfEmployerTotal').value = money(view.employerShareTotal);
            byId('epfVpfTotal').value = money(view.vpfTotal);
            byId('epfTransferTotal').value = money(view.transferInTotal);
            byId('epfWithdrawalTotal').value = money(view.withdrawalTotal);
            byId('epfContributionTotal').value = money(view.contributionTotal);
            table.querySelector('tbody').innerHTML = view.contributions.map(row => {
                const withdrawal = row.transactionType === 'WITHDRAWAL';
                return `
                <tr>
                    <td>${displayDate(row.contributionDate)}</td>
                    <td>${typeLabel(row.transactionType)}</td>
                    <td class="amt${withdrawal ? ' neg' : ''}">${signed(row.employeeShare, withdrawal)}</td>
                    <td class="amt${withdrawal ? ' neg' : ''}">${signed(row.employerShare, withdrawal)}</td>
                    <td class="amt${withdrawal ? ' neg' : ''}">${signed(row.vpf, withdrawal)}</td>
                    <td class="amt${withdrawal ? ' neg' : ''}">${signed(row.total, withdrawal)}</td>
                    <td class="left">${esc(row.notes)}</td>
                    <td><button type="button" class="danger small" data-delete="${row.id}">Delete</button></td>
                </tr>`;
            }).join('');
        }

        try {
            await refresh();
        } catch (err) {
            banner(err.message, true);
        }

        if (syncButton) {
            syncButton.addEventListener('click', async () => {
                if (!confirm('Add the same contribution for every month after the last logged one, up to today?')) return;
                try {
                    const result = await Api.post('/api/epf/contributions/sync');
                    await refresh();
                    banner(result.added > 0
                        ? 'Added ' + result.added + ' contributions, from ' + displayDate(result.firstDate)
                            + ' to ' + displayDate(result.lastDate) + '.'
                        : 'No new month to add. The last contribution is already up to date.', false);
                } catch (err) {
                    banner(err.message, true);
                }
            });
        }

        form.addEventListener('submit', async e => {
            e.preventDefault();
            const data = Object.fromEntries(new FormData(form));
            data.employeeShare = num(data.employeeShare);
            data.employerShare = num(data.employerShare);
            data.vpf = num(data.vpf);
            try {
                await Api.post('/api/epf/contributions', data);
                const type = data.transactionType;
                form.reset();
                form.transactionType.value = type;
                dateInput.value = today();
                await refresh();
                banner(typeLabel(type) + ' added.', false);
            } catch (err) {
                banner(err.message, true);
            }
        });

        table.addEventListener('click', async e => {
            const button = e.target.closest('[data-delete]');
            if (!button) return;
            if (!confirm('Delete this EPF transaction?')) return;
            try {
                await Api.del('/api/epf/contributions/' + button.dataset.delete);
                await refresh();
                banner('Transaction deleted.', false);
            } catch (err) {
                banner(err.message, true);
            }
        });
    }

    // -------------------------------------------------------- passbook screen
    function renderCards(report) {
        byId('epfCards').innerHTML = `
            <div class="card"><div class="label">Employee Balance</div><div class="value">${money(report.closingEmployee)}</div></div>
            <div class="card"><div class="label">Employer Balance</div><div class="value">${money(report.closingEmployer)}</div></div>
            <div class="card amber"><div class="label">Interest to Date</div><div class="value">${money(report.totalInterest)}</div></div>
            <div class="card green"><div class="label">Total EPF Corpus</div><div class="value pos">${money(report.totalClosing)}</div></div>`;
    }

    function renderPassbook(report) {
        const table = byId('epfPassbookTable');
        const tbody = table.querySelector('tbody');
        const totals = byId('epfPassbookTotals');
        const year = report.financialYear;

        const rows = report.transactions.map(row => {
            const withdrawal = row.type === 'WITHDRAWAL';
            return `<tr>
                <td>${esc(row.wageMonth) || '-'}</td>
                <td>${displayDate(row.transactionDate)}</td>
                <td>${esc(row.particulars)}</td>
                <td class="amt${withdrawal ? ' neg' : ''}">${signed(row.employee, withdrawal)}</td>
                <td class="amt${withdrawal ? ' neg' : ''}">${signed(row.employer, withdrawal)}</td>
            </tr>`;
        }).join('');

        tbody.innerHTML = `<tr class="epf-ob-row">
                <td colspan="3"><strong>OB Int. Updated upto ${esc(report.openingAsOn)}</strong></td>
                <td class="amt"><strong>${money(report.openingEmployee)}</strong></td>
                <td class="amt"><strong>${money(report.openingEmployer)}</strong></td>
            </tr>`
            + (rows || '<tr><td colspan="5" class="hint">No transaction in this financial year.</td></tr>');

        const line = (label, employee, employer, css) => `<div class="row ${css}">
                <span>${label}</span>
                <span class="amt">${money(employee)}</span>
                <span class="amt">${money(employer)}</span>
            </div>`;

        totals.innerHTML = `<div class="row head"><span></span><span class="amt">Employee</span><span class="amt">Employer</span></div>`
            + line('Total Contributions for the year [ ' + esc(year) + ' ]',
                report.contributionEmployee, report.contributionEmployer, 'epf-total-row')
            + line('Total Transfer-Ins/VDRs for the year [ ' + esc(year) + ' ]',
                report.transferEmployee, report.transferEmployer, 'epf-total-row')
            + line('Total Withdrawals for the year [ ' + esc(year) + ' ]',
                report.withdrawalEmployee, report.withdrawalEmployer, 'epf-total-row')
            + line('Int. Updated upto ' + esc(report.interestAsOn)
                + (report.interestForecast ? ' (forecast at ' + report.interestRate + '%)' : ''),
                report.interestEmployee, report.interestEmployer, 'epf-interest-row')
            + line('Closing Balance as on ' + esc(report.interestAsOn),
                report.closingEmployee, report.closingEmployer, 'epf-closing-row');

        byId('epfEstablishment').textContent = report.employerName || '-';
        byId('epfMember').textContent = report.memberName || '-';
        byId('epfUan').textContent = report.uan || '-';

        byId('epfInterestNote').textContent = report.interestForecast
            ? 'The rate for ' + year + ' is ' + report.interestRate + '%. The government has not yet '
                + 'declared the final interest, so the amount is a forecast at the latest declared rate. '
                + 'Interest is added each month on that month\'s opening balance at rate / 12, as EPFO does.'
            : 'Interest for ' + year + ' uses the declared rate of ' + report.interestRate + '%. '
                + 'Each month earns that month\'s opening balance at rate / 12; the sum is credited on '
                + '31 March, rounded down to the rupee, as EPFO does.';
        renderCards(report);
    }

    async function loadReport(year) {
        const query = year ? '?financialYear=' + encodeURIComponent(year) : '';
        const report = await Api.get('/api/epf/report' + query);
        if (!report.configured) {
            banner('Feed the EPF account first.', true);
            byId('epfCards').innerHTML = '';
            byId('epfPassbookTable').querySelector('tbody').innerHTML = '';
            byId('epfPassbookTotals').innerHTML = '';
            byId('epfFinancialYear').innerHTML = '';
            return;
        }
        const select = byId('epfFinancialYear');
        if (select.options.length !== report.financialYears.length) {
            select.innerHTML = report.financialYears
                .map(fy => `<option value="${esc(fy)}">${esc(fy)}</option>`).join('');
        }
        select.value = report.financialYear;
        renderPassbook(report);
    }

    async function setupViewPage() {
        const table = byId('epfPassbookTable');
        if (!table) return;

        try {
            await loadReport(null);
        } catch (err) {
            banner(err.message, true);
        }

        byId('epfFinancialYear').addEventListener('change', async e => {
            try {
                await loadReport(e.target.value);
            } catch (err) {
                banner(err.message, true);
            }
        });

        setupForecast();
    }

    // FIX_INCOME_V3 #8: future monthly investment, future rate, future date.
    function setupForecast() {
        const form = byId('epfForecastForm');
        const box = byId('epfForecastResult');
        if (!form || !box) return;

        const inFiveYears = new Date();
        inFiveYears.setFullYear(inFiveYears.getFullYear() + 5);
        form.targetDate.value = inFiveYears.toISOString().slice(0, 10);

        form.addEventListener('submit', async e => {
            e.preventDefault();
            try {
                const forecast = await Api.post('/api/epf/forecast', {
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

    function renderForecast(box, f) {
        const rows = f.rows || [];
        let html = `<div class="pf-forecast-result">
            <p class="hint">Corpus on ${displayDate(f.targetDate)}</p>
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

    document.addEventListener('DOMContentLoaded', () => {
        setupAccountPage();
        setupContributionPage();
        setupViewPage();
    });
})();
