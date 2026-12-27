// SHARE_V3 2-10, SHARE_V4 #1/#2: Share Holding Configuration screen.
// Investor names come from a drop-down of the signed-in client and mapped
// family members. Saved configurations show below the form with an Edit button.
(function () {
    'use strict';

    const byId = id => document.getElementById(id);
    const esc = s => String(s == null ? '' : s)
        .replace(/&/g, '&amp;').replace(/</g, '&lt;')
        .replace(/>/g, '&gt;').replace(/"/g, '&quot;');

    const state = { accounts: [], options: [], editingId: null };

    function banner(text, error) {
        const el = byId('shcBanner');
        if (!el) return;
        el.textContent = text;
        el.className = 'status-banner ' + (error ? 'banner-RED' : 'banner-GREEN');
        el.style.display = 'block';
        el.scrollIntoView({ block: 'nearest' });
    }

    function optionHtml(selectedId) {
        const head = '<option value="">Select family member</option>';
        return head + state.options.map(o =>
            `<option value="${o.id}"${String(o.id) === String(selectedId) ? ' selected' : ''}>`
            + `${esc(o.name)}</option>`).join('');
    }

    function addInvestorRow(focus, id, clientId, primary) {
        const list = byId('shcInvestorList');
        const row = document.createElement('div');
        row.className = 'sc-investor-row shc-investor-row';
        if (id != null) {
            row.dataset.id = String(id);
        }
        row.innerHTML = `<select class="shc-investor-client" aria-label="Investor name">${optionHtml(clientId)}</select>`
            + '<label class="shc-primary-label"><input type="radio" class="shc-investor-primary" '
            + 'name="shcPrimaryInvestor"> Primary</label>'
            + '<button type="button" class="danger small shc-remove-investor">Remove</button>';
        const radio = row.querySelector('.shc-investor-primary');
        const anyChecked = list.querySelector('.shc-investor-primary:checked');
        radio.checked = !!primary || (!anyChecked && !list.querySelector('.shc-investor-row'));
        list.appendChild(row);
        if (focus) {
            row.querySelector('.shc-investor-client').focus();
        }
    }

    function resetForm() {
        const form = byId('shcForm');
        form.reset();
        byId('shcInvestorList').innerHTML = '';
        addInvestorRow(false, null, '', true);
        state.editingId = null;
        byId('shcSubmit').innerHTML = '<i data-lucide="save"></i>Save Configuration';
        byId('shcCancel').style.display = 'none';
        if (window.App && window.App.renderIcons) window.App.renderIcons();
    }

    function renderAccounts() {
        const body = document.querySelector('#shcTable tbody');
        if (!body) return;
        if (!state.accounts.length) {
            body.innerHTML = '<tr><td colspan="6" class="hint">No share holding configuration saved yet.</td></tr>';
            return;
        }
        body.innerHTML = state.accounts.map(acc => {
            const investors = (acc.investors || []).map(inv =>
                esc(inv.name || 'Unassigned')
                + (inv.primaryInvestor ? ' <strong>(Primary)</strong>' : '')
            ).join(', ');
            return `<tr>
                <td class="left">${esc(acc.brokerName || '-')}</td>
                <td class="left">${esc(acc.dematAccountNumber || '-')}</td>
                <td class="left">${investors || '-'}</td>
                <td>${acc.primaryDemat ? 'Yes' : 'No'}</td>
                <td class="left">${esc(acc.notes || '-')}</td>
                <td><button type="button" class="small secondary shc-edit-account"
                    data-id="${acc.id}">Edit</button></td>
            </tr>`;
        }).join('');
    }

    function editAccount(id) {
        const acc = state.accounts.find(a => String(a.id) === String(id));
        if (!acc) return;
        state.editingId = acc.id;
        byId('shcBroker').value = acc.brokerName || '';
        byId('shcDemat').value = acc.dematAccountNumber || '';
        byId('shcNotes').value = acc.notes || '';
        byId('shcPrimaryDemat').checked = !!acc.primaryDemat;
        byId('shcInvestorList').innerHTML = '';
        (acc.investors || []).forEach(inv =>
            addInvestorRow(false, inv.id, inv.clientId, inv.primaryInvestor));
        if (!(acc.investors || []).length) {
            addInvestorRow(false, null, '', true);
        }
        byId('shcSubmit').innerHTML = '<i data-lucide="save"></i>Update Configuration';
        byId('shcCancel').style.display = '';
        if (window.App && window.App.renderIcons) window.App.renderIcons();
        byId('shcDemat').focus();
        byId('shcForm').scrollIntoView({ block: 'start', behavior: 'smooth' });
    }

    async function loadOptions() {
        const list = await Api.get('/api/clients/family-options');
        state.options = list || [];
    }

    async function loadAccounts() {
        const list = await Api.get('/api/shares/demat-accounts');
        state.accounts = list || [];
        renderAccounts();
    }

    function setup() {
        const form = byId('shcForm');
        if (!form) return;

        byId('shcAddInvestor').addEventListener('click', () => addInvestorRow(true));

        byId('shcInvestorList').addEventListener('click', e => {
            const button = e.target.closest('.shc-remove-investor');
            if (!button) return;
            const list = byId('shcInvestorList');
            const rows = list.querySelectorAll('.shc-investor-row');
            if (rows.length <= 1) {
                rows[0].querySelector('.shc-investor-client').value = '';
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

        byId('shcCancel').addEventListener('click', () => {
            resetForm();
            banner('Edit cancelled.', false);
        });

        const table = byId('shcTable');
        if (table) {
            table.addEventListener('click', e => {
                const button = e.target.closest('.shc-edit-account');
                if (!button) return;
                editAccount(button.dataset.id);
            });
        }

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
            const seen = new Set();
            let primaryFound = false;
            for (const row of rows) {
                const clientId = row.querySelector('.shc-investor-client').value;
                if (!clientId) continue;
                if (seen.has(clientId)) {
                    banner('Each investor must be unique.', true);
                    return;
                }
                seen.add(clientId);
                const primary = row.querySelector('.shc-investor-primary').checked;
                if (primary) primaryFound = true;
                investors.push({
                    id: row.dataset.id ? Number(row.dataset.id) : null,
                    clientId: Number(clientId),
                    primaryInvestor: primary
                });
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
                if (state.editingId != null) {
                    await Api.put('/api/shares/demat-accounts/' + state.editingId, data);
                    banner('Share holding configuration updated.', false);
                } else {
                    await Api.post('/api/shares/demat-accounts', data);
                    banner('Share holding configuration saved.', false);
                }
                resetForm();
                dematInput.focus();
                await loadAccounts();
            } catch (err) {
                banner(err.message, true);
            }
        });

        Promise.all([loadOptions(), loadAccounts()])
            .then(() => {
                if (!byId('shcInvestorList').children.length) {
                    addInvestorRow(false, null, '', true);
                }
            })
            .catch(err => banner(err.message, true));
    }

    document.addEventListener('DOMContentLoaded', setup);
})();
