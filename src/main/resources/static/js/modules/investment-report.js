// SHARE_V4 #5: investment vs return report shared by the Smallcase and Shares
// report pages. The page sets data-endpoint on #irPage. The API returns totals,
// one row per investor and one row per stock/smallcase for the selected period.
(function () {
    'use strict';

    const byId = id => document.getElementById(id);
    const esc = s => String(s == null ? '' : s)
        .replace(/&/g, '&amp;').replace(/</g, '&lt;')
        .replace(/>/g, '&gt;').replace(/"/g, '&quot;');
    const num = v => Number(v) || 0;
    const money = v => num(v).toLocaleString('en-IN', {
        minimumFractionDigits: 2, maximumFractionDigits: 2
    });
    const pctText = v => num(v).toLocaleString('en-IN', {
        minimumFractionDigits: 2, maximumFractionDigits: 2
    }) + '%';
    const tone = v => num(v) > 0 ? 'gain' : (num(v) < 0 ? 'loss' : '');
    const fmtDate = iso => {
        if (!iso) return '-';
        const p = String(iso).split('-');
        return p.length === 3 ? p[2] + '/' + p[1] + '/' + p[0] : iso;
    };

    let endpoint = '';

    function banner(text, error) {
        const el = byId('irBanner');
        if (!el) return;
        if (!text) {
            el.style.display = 'none';
            return;
        }
        el.textContent = text;
        el.className = 'status-banner ' + (error ? 'banner-RED' : 'banner-GREEN');
        el.style.display = 'block';
        el.scrollIntoView({ block: 'nearest' });
    }

    function populateInvestors(investors, selectedId) {
        const select = byId('irInvestor');
        const current = selectedId != null ? String(selectedId) : '';
        select.innerHTML = '<option value="">All Investors</option>'
            + (investors || []).map(inv =>
                `<option value="${inv.id}">${esc(inv.name || 'Unassigned')}</option>`).join('');
        select.value = current;
    }

    function render(report) {
        populateInvestors(report.investors, report.investorId);
        byId('irFrom').value = report.from || '';
        byId('irTo').value = report.to || '';
        const period = (report.from || report.to)
            ? 'Period: ' + (report.from ? fmtDate(report.from) : 'Start')
                + ' to ' + (report.to ? fmtDate(report.to) : 'Today')
            : 'Period: All dates';
        byId('irPeriod').textContent = period + ' · Investor: ' + (report.investorName || 'All Investors');

        byId('irTotalInvestment').textContent = money(report.totalInvestment);
        byId('irCurrentValue').textContent = money(report.currentValue);
        const ret = byId('irTotalReturn');
        ret.textContent = money(report.totalReturn);
        ret.className = tone(report.totalReturn);
        byId('irReturnCard').className = 'sc-metric'
            + (num(report.totalReturn) < 0 ? ' red' : (num(report.totalReturn) > 0 ? ' green' : ''));
        const pct = byId('irReturnPct');
        pct.textContent = pctText(report.returnPct);
        pct.className = tone(report.returnPct);
        byId('irPctCard').className = 'sc-metric'
            + (num(report.returnPct) < 0 ? ' red' : (num(report.returnPct) > 0 ? ' green' : ''));

        const summary = report.investorSummary || [];
        byId('irInvestorTable').querySelector('tbody').innerHTML = summary.length
            ? summary.map(s => `<tr>
                <td class="left">${esc(s.investorName || 'Unassigned')}</td>
                <td class="amt">${money(s.investment)}</td>
                <td class="amt">${money(s.currentValue)}</td>
                <td class="amt ${tone(s.returns)}">${money(s.returns)}</td>
                <td class="amt ${tone(s.returnPct)}">${pctText(s.returnPct)}</td>
            </tr>`).join('')
            : '<tr><td colspan="5" class="hint">No investments found for the selected filter.</td></tr>';

        const rows = report.rows || [];
        byId('irRowCount').textContent = rows.length
            ? rows.length + ' row' + (rows.length === 1 ? '' : 's') : '';
        byId('irDetailTable').querySelector('tbody').innerHTML = rows.length
            ? rows.map(r => `<tr>
                <td>${esc(fmtDate(r.date))}</td>
                <td class="left">${esc(r.name || '-')}</td>
                <td class="left">${esc(r.details || '-')}</td>
                <td class="left">${esc(r.investorName || 'Unassigned')}</td>
                <td class="amt">${money(r.investment)}</td>
                <td class="amt">${money(r.currentValue)}</td>
                <td class="amt ${tone(r.returns)}">${money(r.returns)}</td>
                <td class="amt ${tone(r.returnPct)}">${pctText(r.returnPct)}</td>
            </tr>`).join('')
            : '<tr><td colspan="8" class="hint">No investments found for the selected filter.</td></tr>';
    }

    async function load() {
        const investor = byId('irInvestor').value;
        const from = byId('irFrom').value;
        const to = byId('irTo').value;
        if (from && to && from > to) {
            banner('From date cannot be after To date.', true);
            return;
        }
        const params = new URLSearchParams();
        if (investor) params.set('investorId', investor);
        if (from) params.set('from', from);
        if (to) params.set('to', to);
        const query = params.toString();
        try {
            banner('', false);
            const report = await Api.get(endpoint + (query ? '?' + query : ''));
            render(report);
        } catch (err) {
            banner(err.message, true);
        }
    }

    function setup() {
        const page = document.querySelector('[data-ir-page]');
        if (!page) return;
        endpoint = page.dataset.endpoint;
        byId('irApply').addEventListener('click', () => {
            load().catch(err => banner(err.message, true));
        });
        byId('irReset').addEventListener('click', () => {
            byId('irInvestor').value = '';
            byId('irFrom').value = '';
            byId('irTo').value = '';
            load().catch(err => banner(err.message, true));
        });
        load().catch(err => banner(err.message, true));
    }

    document.addEventListener('DOMContentLoaded', setup);
})();
