// mf-import-view.js - the four reconciliation reports of MF_R_V2 and the
// accept / discard actions.
//
// MF_R_V2 14: the sections are shown in this order - AMC, new schemes, new
// transactions, scheme valuation updates. Selecting an AMC row narrows the
// three reports under it to that AMC (MF_R_V2 10); selecting a scheme row
// then narrows the transactions and valuations to that scheme (MF_R_V2 11).
// The selection is sent to the report endpoint, so the tables are refreshed
// from the server - the scheme and AMC filters of the two lower tables were
// removed from the screen and from the backend (MF_R_V2 12/13).
//
// MF_V2 3/4: the long reports are drawn in windows of 50 rows - the next
// window is appended when the bottom of the table scrolls into view - so a
// report with thousands of rows never puts thousands of <tr> on the page.
function esc(s) {
    var A = String.fromCharCode(38);
    return String(s == null ? '' : s)
        .replace(/&/g, A + 'amp;')
        .replace(/</g, A + 'lt;')
        .replace(/>/g, A + 'gt;')
        .replace(/"/g, A + 'quot;')
        .replace(/'/g, A + '#39;');
}

async function getJson(url, init) {
    const res = await fetch(url, init);
    const text = await res.text();
    let body = null;
    try { body = text ? JSON.parse(text) : null; } catch (e) { body = text; }
    if (!res.ok) {
        throw new Error((body && body.message) ? body.message : (text || ('HTTP ' + res.status)));
    }
    return body;
}

// Columns of each report of MF_R_V2, so the screen stays generic when a row
// carries more detail than the previous report did. Report ids follow the
// order of the page: 1 AMC, 2 new schemes, 3 new transactions, 4 valuation.
const REPORT_COLUMNS = {
    1: [['amc', 'AMC', 'left'], ['schemes', 'Schemes'], ['transactions', 'Transactions'],
        ['valuations', 'Valuations']],
    2: [['folio', 'Folio #', 'left'], ['scheme', 'Scheme', 'left'], ['amc', 'AMC', 'left'],
        ['isin', 'ISIN'], ['units', 'Units']],
    3: [['scheme', 'Scheme', 'left'], ['amc', 'AMC', 'left'], ['date', 'Date'],
        ['description', 'Description', 'left'], ['amount', 'Amount'], ['units', 'Units'],
        ['type', 'Type']],
    4: [['scheme', 'Scheme', 'left'], ['amc', 'AMC', 'left'],
        ['previousDate', 'Previous value date', 'left'], ['newDate', 'New value date', 'left'],
        ['cost', 'Cost'], ['market', 'Market'], ['reason', 'Reason', 'left']]
};

// MF_R_V2 12/13 - only the transaction date may still be filtered in the
// browser; the scheme and AMC controls are gone and the AMC / scheme
// selection above drives those tables from the server instead.
const REPORT_FILTERS = {
    3: [['dateFrom', 'Date from', 'date'], ['dateTo', 'Date to', 'date']]
};

// MF_V2 3 - rows drawn per window; scrolling past the last drawn row appends
// the next window.
const PAGE_SIZE = 50;

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun',
    'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

const STATUS_TEXT = {
    GREEN: 'Nothing is missing - press Accept into Portfolio to write it.',
    RED: 'Some rows need your review before accepting.'
};

let batches = [];
let currentId = null;
/** MF_R_V2 10/11 - the AMC and the scheme the reports are narrowed to. */
let selection = {amc: '', scheme: ''};
/** report id -> the windowed table of that report (rows, filters, window). */
const views = {};

// ------------------------------------------------------------------- load
function loadBatches() {
    return getJson('/api/mf/import/batches').then(list => {
        batches = list || [];
        const select = document.getElementById('batchSelect');
        select.innerHTML = batches.map(b =>
            `<option value="${b.id}">#${b.id} ${esc(b.fileName)}</option>`).join('')
            || '<option value="">No imports yet</option>';
        const wanted = new URLSearchParams(location.search).get('id');
        const pick = wanted && batches.some(b => String(b.id) === wanted)
            ? wanted
            : (batches[0] ? String(batches[0].id) : '');
        if (pick) {
            select.value = pick;
            currentId = pick;
            return reconcile();
        }
        document.getElementById('statusBanner').className = 'status-banner banner-PENDING';
        document.getElementById('statusBanner').textContent =
            'No import selected - upload a KFINTECH report first.';
        document.getElementById('reports').innerHTML = '';
        document.getElementById('batchCards').innerHTML = '';
        document.getElementById('emptyNote').style.display = 'block';
    }).catch(err => banner('RED', err.message));
}

// ------------------------------------------------------------ the reports
function reconcile() {
    return loadReport(null);
}

/** Fetches the reports narrowed to the current selection (MF_R_V2 10/11). */
function loadReport(focusReportId) {
    const select = document.getElementById('batchSelect');
    if (!select.value) { banner('PENDING', 'No import selected.'); return; }
    if (select.value !== currentId) {
        selection = {amc: '', scheme: ''};       // a new import starts whole
    }
    currentId = select.value;
    document.getElementById('statusBanner').textContent = 'Reading the reconciliation report...';
    return getJson(reportUrl())
        .then(data => render(data, focusReportId))
        .catch(err => banner('RED', err.message));
}

function reportUrl() {
    const params = new URLSearchParams();
    if (selection.amc) params.set('amc', selection.amc);
    if (selection.scheme) params.set('scheme', selection.scheme);
    const query = params.toString();
    return '/api/mf/import/batches/' + encodeURIComponent(currentId) + '/report'
        + (query ? '?' + query : '');
}

function render(data, focusReportId) {
    const batch = data.batch || {};
    const counts = data.counts || {};
    // MF_R_V2 4 - is this upload the one whose end date is closest to today?
    const summaryWillUpdate = data.summaryWillUpdate === true;
    document.getElementById('emptyNote').style.display = 'none';

    banner(data.status,
        'Reconciliation ' + esc(data.status) + ' - ' + (STATUS_TEXT[data.status] || ''),
        (data.note ? esc(data.note) + '<br>' : '')
            + ['AMC: ' + counts.amc,
            'new schemes: ' + counts.newSchemes,
            'new transactions: ' + counts.newTransactions,
            'valuation updates: ' + counts.valuationUpdates].join(' &nbsp;|&nbsp; '));

    document.getElementById('batchCards').innerHTML = [
        card('Import', '#' + batch.id + ' ' + esc(batch.fileName || '')),
        card('Status', esc(batch.status)),
        // MF_V2 1 - the period exactly the way the statement prints it
        card('Period', esc(periodOf(batch))),
        card('Client', esc(batch.clientName || '')),
        card('Folios', batch.folioCount),
        card('Schemes', batch.schemeCount),
        card('Transactions', batch.txnCount),
        card('Summary', summaryWillUpdate ? 'refreshed from this upload'
            : 'kept - an accepted import ends closer to today'),
        card('Accepted data', data.hasAcceptedData ? 'present' : 'none - first import')
    ].join('');

    const host = document.getElementById('reports');
    closeViews();
    host.innerHTML = '';
    (data.reports || []).forEach(report => host.appendChild(sectionFor(report)));
    if (window.lucide && typeof window.lucide.createIcons === 'function') {
        window.lucide.createIcons();
    }

    // MF_R_V2 11 - after a scheme is chosen the transactions come into view.
    if (focusReportId && views[focusReportId]) {
        views[focusReportId].section.scrollIntoView({behavior: 'smooth', block: 'start'});
    }

    const accept = document.getElementById('acceptBtn');
    accept.disabled = batch.status === 'ACCEPTED';
    accept.textContent = batch.status === 'ACCEPTED' ? 'Already accepted' : 'Accept into Portfolio';
}

/** Builds one report section: header, optional date filter, table and sentinel. */
function sectionFor(report) {
    const columns = REPORT_COLUMNS[report.id] || [];
    const rows = report.rows || [];
    const head = columns.map(c => `<th class="${c[2] || ''}">${esc(c[1])}</th>`).join('');
    const holder = document.createElement('div');
    holder.innerHTML = `<section class="filter-section mf-report" style="display:block;">
            <h3 style="margin-bottom:6px;">
                <span class="badge badge-${esc(report.status)}">${esc(String(report.id))}</span>
                ${esc(report.name)}
                <span class="badge badge-${esc(report.status)}" style="margin-left:8px;">${esc(report.status)}</span>
            </h3>
            <div class="muted" style="margin-bottom:8px;">${esc(report.note || '')}</div>
            ${hint(report, rows)}
            ${filterBar(report, rows)}
            <div class="muted" id="range-${report.id}" style="margin-bottom:6px;"></div>
            <div class="mf-report-scroll" id="scroll-${report.id}" style="max-height:65vh; overflow-y:auto;">
                <table class="data-table">
                    <thead><tr>${head}</tr></thead>
                    <tbody id="rows-${report.id}"></tbody>
                </table>
                <div class="muted" id="more-${report.id}" style="display:none; text-align:center; padding:6px;"></div>
            </div>
        </section>`;
    const section = holder.firstElementChild;
    mount(section, report, columns, rows);
    return section;
}

/** Tells the client how the reports below react to a row of this table. */
function hint(report, rows) {
    if (!rows.length) {
        return '';
    }
    if (report.id === 1) {
        return '<div class="muted" style="margin-bottom:6px;">Select an AMC to see its '
            + 'schemes, transactions and valuation updates.</div>';
    }
    if (report.id === 2) {
        return '<div class="muted" style="margin-bottom:6px;">Select a scheme to see its '
            + 'transactions and valuation updates.</div>';
    }
    return '';
}

/** The remaining date filter of the transactions report (MF_R_V2 12/13). */
function filterBar(report, rows) {
    const defs = REPORT_FILTERS[report.id];
    if (!defs || !rows.length) {
        return '';
    }
    const controls = defs.map(([field, label, kind]) => {
        const id = 'f' + report.id + '-' + field;
        return kind === 'date'
            ? `<label for="${id}">${esc(label)}</label>` +
              `<input type="date" id="${id}" data-filter="${field}">`
            : `<label for="${id}">${esc(label)}</label>` +
              `<select id="${id}" data-filter="${field}"><option value="">All</option></select>`;
    }).join('');
    return `<div class="filter-section" style="margin:0 0 8px;">
            ${controls}
            <button class="secondary" onclick="resetFilters(${report.id})">
                <i data-lucide="filter-x"></i>Reset</button>
        </div>`;
}

function mount(section, report, columns, rows) {
    const view = {
        id: report.id,
        section: section,
        columns: columns,
        note: report.note || '',
        all: rows,
        filtered: rows,
        drawn: 0,
        body: section.querySelector('#rows-' + report.id),
        more: section.querySelector('#more-' + report.id),
        scroll: section.querySelector('#scroll-' + report.id),
        range: section.querySelector('#range-' + report.id),
        observer: null
    };
    views[report.id] = view;

    const defs = REPORT_FILTERS[report.id];
    if (defs) {
        section.querySelectorAll('[data-filter]').forEach(el =>
            el.addEventListener('change', () => refilter(view)));
    }
    // MF_R_V2 10/11 - an AMC row narrows the three reports under it, and a
    // scheme row then narrows the transactions and the valuations.
    if (report.id === 1 || report.id === 2) {
        view.body.addEventListener('click', event => {
            const row = event.target.closest('tr');
            if (!row) return;
            if (report.id === 1 && row.dataset.amc) chooseAmc(row.dataset.amc);
            if (report.id === 2 && row.dataset.scheme) chooseScheme(row.dataset.scheme);
        });
    }
    redraw(view);
    observe(view);
    watchScroll(view);
}

/** MF_R_V2 10 - narrows the reports below to one AMC, or clears it again. */
function chooseAmc(amc) {
    selection = {amc: selection.amc === amc ? '' : amc, scheme: ''};
    loadReport(null);
}

/** MF_R_V2 11 - narrows the transactions and valuations to one scheme. */
function chooseScheme(scheme) {
    selection = {scheme: selection.scheme === scheme ? '' : scheme, amc: selection.amc};
    loadReport(3);
}

function refilter(view) {
    const chosen = {};
    view.section.querySelectorAll('[data-filter]').forEach(el => {
        if (el.value) chosen[el.dataset.filter] = el.value;
    });
    view.filtered = view.all.filter(row => matches(row, chosen));
    redraw(view);
}

function matches(row, chosen) {
    if (chosen.dateFrom && (!row.date || row.date < chosen.dateFrom)) return false;
    if (chosen.dateTo && (!row.date || row.date > chosen.dateTo)) return false;
    return true;
}

function resetFilters(id) {
    const view = views[id];
    if (!view) return;
    view.section.querySelectorAll('[data-filter]').forEach(el => { el.value = ''; });
    refilter(view);
}

/** Back to the first window of the (re)filtered rows. */
function redraw(view) {
    view.drawn = 0;
    view.body.innerHTML = '';
    appendWindow(view);
}

/** Draws the next window of rows and refreshes the counter / sentinel. */
function appendWindow(view) {
    const total = view.filtered.length;
    if (!total) {
        view.body.innerHTML = `<tr><td colspan="${view.columns.length || 1}" class="muted">`
            + esc(view.all.length ? 'No row matches the selected filters.' : view.note || 'Nothing to show')
            + '</td></tr>';
    } else {
        const end = Math.min(view.drawn + PAGE_SIZE, total);
        let html = '';
        for (let i = view.drawn; i < end; i++) {
            html += rowHtml(view, view.filtered[i]);
        }
        view.body.insertAdjacentHTML('beforeend', html);
        view.drawn = end;
    }
    updateRange(view);
    updateSentinel(view);
}

function rowHtml(view, row) {
    const scheme = row.scheme == null ? '' : String(row.scheme);
    const amc = row.amc == null ? '' : String(row.amc);
    const selected = (view.id === 1 && selection.amc === amc)
        || (view.id === 2 && selection.scheme === scheme);
    const marker = view.id === 1 ? ` data-amc="${esc(amc)}"`
        : view.id === 2 ? ` data-scheme="${esc(scheme)}"` : '';
    return `<tr class="tone-${esc(row.tone || 'grey')}${selected ? ' row-selected' : ''}"${marker}>`
        + view.columns.map(c => `<td class="${c[2] || ''}">${fmt(row[c[0]])}</td>`).join('')
        + '</tr>';
}

function updateRange(view) {
    const all = view.all.length;
    const total = view.filtered.length;
    if (!all) {
        view.range.textContent = '';
    } else if (total === all) {
        view.range.textContent = total > PAGE_SIZE
            ? `Showing ${view.drawn} of ${total} rows` : '';
    } else {
        view.range.textContent =
            `${total} of ${all} rows match the filter - showing ${view.drawn}`;
    }
}

function updateSentinel(view) {
    const total = view.filtered.length;
    const windowed = view.all.length > PAGE_SIZE;
    if (view.drawn < total) {
        view.more.style.display = 'block';
        view.more.textContent =
            `Showing ${view.drawn} of ${total} - scroll down to load the next ${PAGE_SIZE}`;
    } else {
        view.more.style.display = windowed ? 'block' : 'none';
        view.more.textContent = windowed ? `End of the report - ${total} row(s) shown` : '';
    }
}

// A jump that flies past the sentinel (End key, scroll-bar drag) raises no
// intersection event, so the scroll position is checked as well - cheap, and
// it can only append while rows are left to draw.
function watchScroll(view) {
    if (!('IntersectionObserver' in window)) return; // the click fallback below covers it
    let ticking = false;
    view.onScroll = () => {
        if (ticking || view.drawn >= view.filtered.length) return;
        ticking = true;
        requestAnimationFrame(() => {
            ticking = false;
            const sentinel = view.more.getBoundingClientRect();
            const container = view.scroll.getBoundingClientRect();
            if (sentinel.top < container.bottom + 300) appendWindow(view);
        });
    };
    view.scroll.addEventListener('scroll', view.onScroll, {passive: true});
}

// MF_V2 3 - the next 50 rows are drawn only when the sentinel under the
// table comes into view, so the page never holds the whole report.
function observe(view) {
    if (!('IntersectionObserver' in window)) {
        view.more.style.cursor = 'pointer';
        view.more.onclick = () => appendWindow(view);
        return;
    }
    view.observer = new IntersectionObserver(entries => {
        for (const entry of entries) {
            if (entry.isIntersecting && view.drawn < view.filtered.length) {
                appendWindow(view);
            }
        }
    }, {root: view.scroll, rootMargin: '300px'});
    view.observer.observe(view.more);
}

function closeViews() {
    Object.values(views).forEach(view => {
        if (view.observer) view.observer.disconnect();
        if (view.onScroll) view.scroll.removeEventListener('scroll', view.onScroll);
    });
    Object.keys(views).forEach(key => delete views[key]);
}

function card(label, value) {
    return `<div class="card"><div class="label">${esc(label)}</div><div class="value">${value}</div></div>`;
}

// MF_V2 1 - the period is stored as a date, but the statement prints
// "25-Jan-2007 to 25-Oct-2026"; show it exactly the way the pdf does.
function printedDate(iso) {
    const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(String(iso || ''));
    return m ? m[3] + '-' + MONTHS[Number(m[2]) - 1] + '-' + m[1] : (iso ? String(iso) : '?');
}

function periodOf(batch) {
    return printedDate(batch.reportFrom) + ' to ' + printedDate(batch.reportTo);
}

function fmt(value) {
    if (value === null || value === undefined) return '';
    if (typeof value === 'boolean') {
        return value ? '<span class="badge badge-GREEN">yes</span>'
            : '<span class="badge badge-RED">no</span>';
    }
    if (typeof value === 'number') {
        return Number.isInteger(value) ? value.toLocaleString('en-IN')
            : value.toLocaleString('en-IN', {maximumFractionDigits: 4});
    }
    if (typeof value === 'object') return esc(JSON.stringify(value));
    return esc(value);
}

function banner(status, text, sub) {
    const node = document.getElementById('statusBanner');
    const cls = ['GREEN', 'AMBER', 'RED', 'PENDING'].includes(status) ? status : 'PENDING';
    node.className = 'status-banner banner-' + cls;
    node.innerHTML = esc(text) + (sub ? `<span class="sub">${sub}</span>` : '');
}

// --------------------------------------------------------------- actions
function acceptBatch() {
    if (!currentId) return;
    const confirmed = confirm('Accept this reconciliation? The temporary tables are copied '
        + 'into your portfolio and become the data the next upload is compared with (MF.md 13).');
    if (!confirmed) return;
    getJson('/api/mf/import/batches/' + currentId + '/accept', {method: 'POST'})
        .then(() => {
            banner('GREEN', 'Import accepted into your portfolio.');
            selection = {amc: '', scheme: ''};
            return loadBatches();
        })
        .catch(err => banner('RED', err.message));
}

function discardBatch() {
    if (!currentId) return;
    if (!confirm('Discard this upload? The temporary tables are emptied; accepted data is untouched.')) return;
    getJson('/api/mf/import/batches/' + currentId, {method: 'DELETE'})
        .then(() => {
            selection = {amc: '', scheme: ''};
            return loadBatches();
        })
        .catch(err => banner('RED', err.message));
}

function downloadJson() {
    if (currentId) window.location.href = '/api/mf/import/batches/' + currentId + '/json';
}

document.getElementById('batchSelect').addEventListener('change', reconcile);

loadBatches();
