// SC_V3 #7: Smallcase Setup screen. Saves one smallcase scheme with its
// company, investor names, broker, optional demat account number and notes.
// SC_V4 #1: lists every saved scheme below the form; Edit loads one scheme
// into the form and saves it with PUT /api/smallcases/{id}.
(function () {
    'use strict';

    const byId = id => document.getElementById(id);
    const esc = s => String(s == null ? '' : s)
        .replace(/&/g, '&amp;').replace(/</g, '&lt;')
        .replace(/>/g, '&gt;').replace(/"/g, '&quot;');

    const state = {
        schemes: [],
        editingId: null
    };

    function banner(text, error) {
        const el = byId('scSetupBanner');
        if (!el) return;
        el.textContent = text;
        el.className = 'status-banner ' + (error ? 'banner-RED' : 'banner-GREEN');
        el.style.display = 'block';
        el.scrollIntoView({ block: 'nearest' });
    }

    function addInvestorRow(focus, id, name) {
        const list = byId('scInvestorList');
        const row = document.createElement('div');
        row.className = 'sc-investor-row';
        if (id != null) {
            row.dataset.id = String(id);
        }
        row.innerHTML = '<input type="text" class="sc-investor-name" maxlength="80" '
            + 'placeholder="Investor name" aria-label="Investor name">'
            + '<button type="button" class="danger small sc-remove-investor">Remove</button>';
        row.querySelector('.sc-investor-name').value = name || '';
        list.appendChild(row);
        if (focus) {
            row.querySelector('.sc-investor-name').focus();
        }
    }

    function resetForm() {
        const form = byId('scSetupForm');
        form.reset();
        byId('scInvestorList').innerHTML = '';
        addInvestorRow(false);
        state.editingId = null;
        byId('scSetupSubmit').innerHTML = '<i data-lucide="save"></i>Save Smallcase';
        byId('scSetupCancel').style.display = 'none';
        if (window.App && window.App.renderIcons) window.App.renderIcons();
    }

    function editScheme(id) {
        const scheme = state.schemes.find(s => String(s.id) === String(id));
        if (!scheme) return;
        state.editingId = scheme.id;
        byId('scSchemeName').value = scheme.name || '';
        byId('scCompanyName').value = scheme.companyName || '';
        byId('scBrokerName').value = scheme.brokerName || '';
        byId('scDemat').value = scheme.dematAccountNumber || '';
        byId('scNotes').value = scheme.notes || '';
        byId('scInvestorList').innerHTML = '';
        (scheme.investors || []).forEach(inv => addInvestorRow(false, inv.id, inv.name));
        if (!(scheme.investors || []).length) {
            addInvestorRow(false);
        }
        byId('scSetupSubmit').innerHTML = '<i data-lucide="save"></i>Update Smallcase';
        byId('scSetupCancel').style.display = '';
        if (window.App && window.App.renderIcons) window.App.renderIcons();
        byId('scSchemeName').focus();
        byId('scSetupForm').scrollIntoView({ block: 'start', behavior: 'smooth' });
    }

    function renderSchemes() {
        const body = document.querySelector('#scSchemeTable tbody');
        if (!body) return;
        if (!state.schemes.length) {
            body.innerHTML = '<tr><td colspan="7" class="hint">No smallcase scheme saved yet.</td></tr>';
            return;
        }
        body.innerHTML = state.schemes.map(sc => {
            const investors = (sc.investors || []).map(inv => esc(inv.name)).join(', ');
            return `<tr>
                <td class="left">${esc(sc.name)}</td>
                <td class="left">${esc(sc.companyName || '-')}</td>
                <td class="left">${investors || '-'}</td>
                <td class="left">${esc(sc.brokerName || '-')}</td>
                <td class="left">${esc(sc.dematAccountNumber || '-')}</td>
                <td class="left">${esc(sc.notes || '-')}</td>
                <td><button type="button" class="small secondary sc-edit-scheme" data-id="${sc.id}">Edit</button></td>
            </tr>`;
        }).join('');
    }

    async function loadSchemes() {
        const list = await Api.get('/api/smallcases');
        state.schemes = list || [];
        renderSchemes();
    }

    function setup() {
        const form = byId('scSetupForm');
        if (!form) return;

        addInvestorRow(false);

        byId('scAddInvestor').addEventListener('click', () => addInvestorRow(true));

        byId('scInvestorList').addEventListener('click', e => {
            const button = e.target.closest('.sc-remove-investor');
            if (!button) return;
            const rows = byId('scInvestorList').querySelectorAll('.sc-investor-row');
            if (rows.length <= 1) {
                byId('scInvestorList').querySelector('.sc-investor-name').value = '';
                return;
            }
            button.closest('.sc-investor-row').remove();
        });

        byId('scSetupCancel').addEventListener('click', () => {
            resetForm();
            banner('Edit cancelled.', false);
        });

        const table = byId('scSchemeTable');
        if (table) {
            table.addEventListener('click', e => {
                const button = e.target.closest('.sc-edit-scheme');
                if (!button) return;
                editScheme(button.dataset.id);
            });
        }

        form.addEventListener('submit', async e => {
            e.preventDefault();
            const nameInput = byId('scSchemeName');
            const name = nameInput.value.trim();
            if (!name) {
                banner('Smallcase scheme name is required.', true);
                nameInput.focus();
                return;
            }
            const rows = Array.from(byId('scInvestorList').querySelectorAll('.sc-investor-row'));
            const investors = rows
                .map(row => ({
                    id: row.dataset.id ? Number(row.dataset.id) : null,
                    name: row.querySelector('.sc-investor-name').value.trim()
                }))
                .filter(inv => inv.name);
            const data = {
                name: name,
                companyName: byId('scCompanyName').value.trim(),
                brokerName: byId('scBrokerName').value.trim(),
                dematAccountNumber: byId('scDemat').value.trim(),
                notes: byId('scNotes').value.trim(),
                investors: investors
            };
            try {
                if (state.editingId != null) {
                    await Api.put('/api/smallcases/' + state.editingId, data);
                    banner('Smallcase scheme updated.', false);
                } else {
                    data.investors = investors.map(inv => inv.name);
                    await Api.post('/api/smallcases', data);
                    banner('Smallcase scheme saved.', false);
                }
                resetForm();
                nameInput.focus();
                await loadSchemes();
            } catch (err) {
                banner(err.message, true);
            }
        });

        loadSchemes().catch(err => banner(err.message, true));
    }

    document.addEventListener('DOMContentLoaded', setup);
})();
