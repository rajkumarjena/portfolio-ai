// APY-NPS.md 1, 2: Atal Pension Yojana - the account and contribution plan
// screen, and the returns report with the year-wise table, a custom date range
// and the contribution schedule. One script serves both APY pages.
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
    const field = (form, name) => form.querySelector('[name="' + name + '"]');
    const periodLabel = p => p === 'MONTHLY' ? 'Monthly' : (p === 'YEARLY' ? 'Yearly' : 'Half Yearly');

    function today() {
        const d = new Date();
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

    // ------------------------------------------------------- account screen
    async function setupAccountPage() {
        const form = byId('apyAccountForm');
        if (!form) return;
        const bankSelect = byId('apyBankSelect');

        function fillBanks(view) {
            const banks = view.bankAccounts || [];
            bankSelect.innerHTML = '<option value="">Not linked - type the bank details below</option>'
                + banks.map(bank => `<option value="${bank.id}" data-bank="${esc(bank.bankName || '')}" data-account="${esc(bank.accountNumber || '')}">${esc(bank.bankName || 'Bank')} - ${esc(bank.accountNumber || '')}${bank.ifsc ? ' (' + esc(bank.ifsc) + ')' : ''}</option>`).join('');
        }

        function renderTotals(view) {
            byId('apyTotalCount').value = view.totalContributions || 0;
            byId('apyTotalContribution').value = money(view.totalContribution);
            byId('apyCurrentValue').value = money(view.currentValue);
            byId('apyGain').value = money(view.gain);
            byId('apyAsOn').textContent = view.configured && view.asOn
                ? 'Value as on ' + fmtDate(view.asOn) + ' at ' + money(view.interestRate) + '% p.a.'
                : '';
        }

        async function refresh() {
            const view = await Api.get('/api/apy');
            fillBanks(view);
            if (view.configured) {
                ['pran', 'registrationDate', 'dateOfBirth', 'iraStatus', 'nomineeName',
                    'nomineePercentage', 'mobile', 'email', 'savingBankAccountNumber', 'apyBankName',
                    'apyBankAccountNumber', 'apyBankBranch', 'apyBankBranchAddress', 'apySpRegNo',
                    'contributionAmount', 'periodicity', 'contributionStartDate', 'interestRate',
                    'pensionAmount', 'notes'].forEach(name => {
                    const input = field(form, name);
                    if (input) input.value = view[name] == null ? '' : view[name];
                });
                field(form, 'bankAccountId').value = view.bankAccountId || '';
                form.querySelector('button[type="submit"]').textContent = 'Update APY Account';
            }
            renderTotals(view);
        }

        try {
            await refresh();
        } catch (err) {
            banner(err.message, true);
        }

        bankSelect.addEventListener('change', () => {
            const option = bankSelect.options[bankSelect.selectedIndex];
            if (!option || !option.value) return;
            if (option.dataset.bank && !field(form, 'apyBankName').value) {
                field(form, 'apyBankName').value = option.dataset.bank;
            }
            if (option.dataset.account && !field(form, 'savingBankAccountNumber').value) {
                field(form, 'savingBankAccountNumber').value = option.dataset.account;
            }
        });

        form.addEventListener('submit', async e => {
            e.preventDefault();
            const data = Object.fromEntries(new FormData(form));
            ['nomineePercentage', 'pensionAmount', 'contributionAmount', 'interestRate']
                .forEach(name => { data[name] = num(data[name]); });
            data.bankAccountId = parseInt(data.bankAccountId, 10) || null;
            ['registrationDate', 'dateOfBirth', 'contributionStartDate']
                .forEach(name => { if (!data[name]) data[name] = null; });
            try {
                await Api.post('/api/apy/account', data);
                banner('APY account saved.', false);
                await refresh();
            } catch (err) {
                banner(err.message, true);
            }
        });
    }

    // -------------------------------------------------------- report screen
    async function setupViewPage() {
        const cards = byId('apyCards');
        if (!cards) return;

        const select = byId('apyFinancialYear');
        const rangeForm = byId('apyRangeForm');
        let rangeActive = false;

        function renderRange(report) {
            if (!report.rangeTo || !rangeActive) {
                byId('apyRangeContributions').value = '0';
                byId('apyRangeOpening').value = '0';
                byId('apyRangeGrowth').value = '0';
                byId('apyRangeClosing').value = '0';
                byId('apyRangeNote').textContent = 'Pick two dates to see how much you contributed and how much value grew between them.';
                return;
            }
            byId('apyRangeContributions').value = report.rangeContributions
                + ' x ' + money(report.contributionAmount);
            byId('apyRangeOpening').value = money(report.rangeOpeningValue);
            byId('apyRangeGrowth').value = money(report.rangeGrowth);
            byId('apyRangeClosing').value = money(report.rangeClosingValue);
            byId('apyRangeNote').textContent = 'Between ' + fmtDate(report.rangeFrom)
                + ' and ' + fmtDate(report.rangeTo) + ' you contributed '
                + money(report.rangeContribution) + ' and the value grew by '
                + money(report.rangeGrowth) + '.';
        }

        function render(report) {
            byId('apyCards').innerHTML = `
                <div class="card"><div class="label">Total Contribution</div><div class="value">${money(report.totalContribution)}</div></div>
                <div class="card green"><div class="label">Total Value as of ${fmtDate(report.asOn)}</div><div class="value pos">${money(report.currentValue)}</div></div>
                <div class="card amber"><div class="label">Gain</div><div class="value">${money(report.gain)}</div></div>
                <div class="card"><div class="label">Pension Selected</div><div class="value">${money(report.pensionAmount)}</div></div>`;

            byId('apyPran').textContent = report.pran || '-';
            byId('apySubscriber').textContent = report.subscriberName || '-';
            byId('apyRegistration').textContent = fmtDate(report.registrationDate);
            byId('apyPeriodicity').textContent = periodLabel(report.periodicity);
            byId('apyContribution').textContent = money(report.contributionAmount);
            byId('apyPension').textContent = money(report.pensionAmount);
            byId('apyBank').textContent = report.apyBankName || report.bankName || '-';

            const years = report.financialYears || [];
            if (select.options.length !== years.length) {
                select.innerHTML = years.map(y => `<option value="${y}">${y}</option>`).join('');
            }
            select.value = report.financialYear;

            byId('apyYearTable').querySelector('tbody').innerHTML = report.years.map(row => `
                <tr${row.inProgress ? ' class="pf-forecast-row"' : ''}>
                    <td>${esc(row.financialYear)}${row.inProgress ? ' <span class="hint">(to date)</span>' : ''}</td>
                    <td class="amt">${money(row.openingValue)}</td>
                    <td class="amt">${money(row.contributions)}</td>
                    <td class="amt">${money(row.growth)}</td>
                    <td class="amt">${money(row.closingValue)}</td>
                </tr>`).join('');

            byId('apyYearTotals').innerHTML = `<div class="row head"><span></span>
                    <span class="amt">Opening</span><span class="amt">Contributions</span>
                    <span class="amt">Growth</span><span class="amt">Closing</span></div>
                <div class="row">
                    <span>Total up to ${esc(report.financialYear)}</span>
                    <span class="amt" data-label="Opening">${money(report.periodOpeningValue)}</span>
                    <span class="amt" data-label="Contributions">${money(report.periodContribution)}</span>
                    <span class="amt" data-label="Growth">${money(report.periodGrowth)}</span>
                    <span class="amt" data-label="Closing">${money(report.periodClosingValue)}</span>
                </div>`;

            byId('apyRateNote').textContent = 'Each contribution (' + periodLabel(report.periodicity)
                + ' of ' + money(report.contributionAmount) + ' from '
                + fmtDate(report.contributionStartDate) + ') grows at '
                + money(report.interestRate) + '% p.a., compounded yearly, from its own date.';

            const schedule = report.schedule || [];
            byId('apyScheduleTable').querySelector('tbody').innerHTML = schedule.length
                ? schedule.slice().reverse().map(row => `
                    <tr>
                        <td>${fmtDate(row.dueDate)}</td>
                        <td class="amt">${money(row.amount)}</td>
                    </tr>`).join('')
                : '<tr><td colspan="2" class="hint">No contribution due yet.</td></tr>';
            byId('apyScheduleNote').textContent = schedule.length
                ? schedule.length + ' contributions of ' + money(report.contributionAmount)
                    + ' each up to ' + fmtDate(report.asOn) + '.'
                : 'No contribution is due up to today.';

            if (!rangeForm.from.value) rangeForm.from.value = report.contributionStartDate || '';
            if (!rangeForm.to.value) rangeForm.to.value = report.asOn || today();
            renderRange(report);
        }

        async function load(fy, from, to) {
            const params = new URLSearchParams();
            if (fy) params.set('financialYear', fy);
            if (from) params.set('from', from);
            if (to) params.set('to', to);
            const query = params.toString() ? '?' + params.toString() : '';
            const report = await Api.get('/api/apy/report' + query);
            if (!report.configured) {
                banner('Set up the APY account first.', true);
                cards.innerHTML = '';
                byId('apyYearTable').querySelector('tbody').innerHTML = '';
                byId('apyYearTotals').innerHTML = '';
                byId('apyScheduleTable').querySelector('tbody').innerHTML = '';
                return;
            }
            render(report);
        }

        try {
            await load();
        } catch (err) {
            banner(err.message, true);
        }

        select.addEventListener('change', () => {
            rangeActive = false;
            load(select.value).catch(err => banner(err.message, true));
        });

        rangeForm.addEventListener('submit', e => {
            e.preventDefault();
            rangeActive = true;
            load(select.value, rangeForm.from.value, rangeForm.to.value)
                .catch(err => banner(err.message, true));
        });
    }

    document.addEventListener('DOMContentLoaded', () => {
        setupAccountPage();
        setupViewPage();
    });
})();
