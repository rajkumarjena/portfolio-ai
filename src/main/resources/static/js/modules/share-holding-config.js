// SHARE_V3 2-10: Share Holding Configuration screen.
// Saves one demat account with its broker, investor names, notes and primary
// flags. At least one investor name is required. One investor of the demat
// account is primary, and one demat account of the client is primary. Saved
// configurations show below the form, like Smallcase Setup.
(function () {
    'use strict';

    const byId = id => document.getElementById(id);
    const esc = s => String(s == null ? '' : s)
        .replace(/&/g, '&amp;').replace(/</g, '&lt;')
        .replace(/>/g, '&gt;').replace(/"/g, '&quot;');

    const state = { accounts: [] };

    function banner(text, error) {
        const el = byId('shcBanner');
        if (!el) return;
        el.textContent = text;
        el.className = 'status-banner ' + (error ? 'banner-RED' : 'banner-GREEN');
        el.style.display = 'block';
        el.scrollIntoView({ block: 'nearest' });
    }

    function addInvestorRow(focus, name, primary) {
        const list = byId('shcInvestorList');
        const row = document.createElement('div');
        row.className = 'sc-investor-row shc-investor-row';
        row.innerHTML = '<input type="text" class="sc-investor-name shc-investor-name" maxlength="120" '
            + 'placeholder="Investor name" aria-label="Investor name">'
            + '<label class="shc-primary-label"><input type="radio" class="shc-investor-primary" '
            + 'name="shcPrimaryInvestor"> Primary</label>'
            + '<button type="button" class="danger small shc-remove-investor">Remove</button>';
        row.querySelector('.shc-investor-name').value = name || '';
        const radio = row.querySelector('.shc-investor-primary');
        const listEl = byId('shcInvestorList');
        const anyChecked = listEl.querySelector('.shc-investor-primary:checked');
        radio.checked = !!primary || (!anyChecked && !listEl.querySelector('.shc-investor-row'));
        list.appendChild(row);
        if (focus) {
            row.querySelector('.shc-investor-name').focus();
        }
    }

    function resetForm() {
        const form = byId('shcForm');
        form.reset();
        byId('shcInvestorList').innerHTML = '';
        addInvestorRow(false, '', true);
        if (window.App && window.App.renderIcons) window.App.renderIcons();
    }

    function renderAccounts() {
        const body = document.querySelector('#shcTable tbody');
        if (!body) return;
        if (!state.accounts.length) {
            body.innerHTML = '<tr><td colspan="5" class="hint">No share holding configuration saved yet.</td></tr>';
            return;
        }
        body.innerHTML = state.accounts.map(acc => {
            const investors = (acc.investors || []).map(inv =>
                esc(inv.name) + (inv.primaryInvestor ? ' <strong>(Primary)</strong>' : '')
            ).join(', ');
            return `<tr>
                <td class="left">${esc(acc.brokerName || '-')}</td>
                <td class="left">${esc(acc.dematAccountNumber || '-')}</td>
                <td class="left">${investors || '-'}</td>
                <td>${acc.primaryDemat ? 'Yes' : 'No'}</td>
                <td class="left">${esc(acc.notes || '-')}</td>
            </tr>`;
        }).join('');
    }

    async function loadAccounts() {
        const list = await Api.get('/api/shares/demat-accounts');
        state.accounts = list || [];
        renderAccounts();
    }

    function setup() {
        const form = byId('shcForm');
        if (!form) return;

        addInvestorRow(false, '', true);
        byId('shcAddInvestor').addEventListener('click', () => addInvestorRow(true));

        byId('shcInvestorList').addEventListener('click', e => {
            const button = e.target.closest('.shc-remove-investor');
            if (!button) return;
            const list = byId('shcInvestorList');
            const rows = list.querySelectorAll('.shc-investor-row');
            if (rows.length <= 1) {
                rows[0].querySelector('.shc-investor-name').value = '';
                rows[0].querySelector('.shc-investor-primary').checked = true;
                return;
            }
            const row = button.closest('.shc-investor-row');
            const removedPrimary = row.querySelector('.shc-investor-primary').checked;
            row.remove();
            if (removedPrimary) {
                const first = list.querySelector('.shc-investor-row');
                if (first) first.querySelector('.shc-investor-primary').checked = true;
            }
        });

        form.addEventListener('submit', async e => {
            e.preventDefault();
            const dematInput = byId('shcDemat');
            const demat = dematInput.value.trim();
            if (!demat) {
                banner('Demat Account Number is required.', true);
                dematInput.focus();
                return;
            }
            const rows = Array.from(byId('shcInvestorList').querySelectorAll('.shc-investor-row'));
            const investors = [];
            let primaryFound = false;
            for (const row of rows) {
                const name = row.querySelector('.shc-investor-name').value.trim();
                if (!name) continue;
                const primary = row.querySelector('.shc-investor-primary').checked;
                if (primary) primaryFound = true;
                investors.push({ name: name, primaryInvestor: primary });
            }
            if (!investors.length) {
                banner('Investor Name is missing or not entered.', true);
                return;
            }
            if (!primaryFound) {
                banner('Select one investor as the Primary Investor.', true);
                return;
            }
            const data = {
                brokerName: byId('shcBroker').value.trim(),
                dematAccountNumber: demat,
                notes: byId('shcNotes').value.trim(),
                primaryDemat: byId('shcPrimaryDemat').checked,
                investors: investors
            };
            try {
                await Api.post('/api/shares/demat-accounts', data);
                banner('Share holding configuration saved.', false);
                resetForm();
                dematInput.focus();
                await loadAccounts();
            } catch (err) {
                banner(err.message, true);
            }
        });

        loadAccounts().catch(err => banner(err.message, true));
    }

    document.addEventListener('DOMContentLoaded', setup);
})();
