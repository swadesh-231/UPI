(() => {
    'use strict';

    const REFRESH_INTERVAL_MS = 3000;
    const PIN_DEFAULT_TTL = 5;
    const START_DEVICE = 'phone-alice';

    // ---- thin API client ----------------------------------------------------
    const api = {
        getJson: (url) => fetch(url).then(r => r.json()),
        postJson: (url, body) => fetch(url, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: body ? JSON.stringify(body) : undefined
        }).then(r => r.json()),
        meshState:    ()  => api.getJson('/api/mesh/state'),
        accounts:     ()  => api.getJson('/api/accounts'),
        transactions: ()  => api.getJson('/api/transactions'),
        gossip:       ()  => api.postJson('/api/mesh/gossip'),
        flush:        ()  => api.postJson('/api/mesh/flush'),
        reset:        ()  => api.postJson('/api/mesh/reset'),
        send:         (b) => api.postJson('/api/demo/send', b)
    };

    // ---- DOM helpers --------------------------------------------------------
    const $  = (sel) => document.querySelector(sel);
    const escapeHtml = (s) => String(s).replace(/[&<>"']/g, c => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    })[c]);

    function log(msg) {
        const el = $('#log');
        el.textContent = '[' + new Date().toLocaleTimeString() + '] ' + msg + '\n' + el.textContent;
    }

    // ---- renderers ----------------------------------------------------------
    function renderDevices(state) {
        $('#devices').innerHTML = state.devices.map(d => `
            <div class="device ${d.hasInternet ? 'bridge' : 'offline'}">
                <strong>${escapeHtml(d.deviceId)}</strong>
                <span class="badge ${d.hasInternet ? 'badge-online' : 'badge-offline'}">
                    ${d.hasInternet ? '🌐 4G' : '🚫 OFFLINE'}
                </span>
                <span class="small">holding ${d.packetCount} packet(s)</span>
                <div>${d.packetIds.map(id => `<span class="packet-id">${escapeHtml(id)}</span>`).join('')}</div>
            </div>
        `).join('');
        $('#cacheInfo').textContent = `Idempotency cache size: ${state.idempotencyCacheSize}`;
    }

    function renderAccounts(accs) {
        $('#accounts-table tbody').innerHTML = accs.map(a => `
            <tr>
                <td>${escapeHtml(a.vpa)}</td>
                <td>${escapeHtml(a.holderName)}</td>
                <td class="balance">₹${parseFloat(a.balance).toFixed(2)}</td>
            </tr>
        `).join('');
    }

    function renderTransactions(txs) {
        $('#tx-table tbody').innerHTML = txs.map(t => `
            <tr>
                <td>${t.id}</td>
                <td>${escapeHtml(t.senderVpa)}</td>
                <td>${escapeHtml(t.receiverVpa)}</td>
                <td class="balance">₹${parseFloat(t.amount).toFixed(2)}</td>
                <td class="status-${escapeHtml(t.status)}">${escapeHtml(t.status)}</td>
                <td>${escapeHtml(t.bridgeNodeId)}</td>
                <td>${t.hopCount}</td>
                <td class="small">${new Date(t.settledAt).toLocaleTimeString()}</td>
            </tr>
        `).join('');
    }

    async function refresh() {
        try {
            const [state, accs, txs] = await Promise.all([
                api.meshState(),
                api.accounts(),
                api.transactions()
            ]);
            renderDevices(state);
            renderAccounts(accs);
            renderTransactions(txs);
        } catch (e) {
            log('⚠ refresh failed: ' + e.message);
        }
    }

    // ---- actions ------------------------------------------------------------
    async function sendPacket() {
        const body = {
            senderVpa:   $('#senderVpa').value,
            receiverVpa: $('#receiverVpa').value,
            amount:      parseFloat($('#amount').value),
            pin:         $('#pin').value,
            ttl:         PIN_DEFAULT_TTL,
            startDevice: START_DEVICE
        };
        const r = await api.send(body);
        log(`📤 Packet ${r.packetId.substring(0, 8)} encrypted & injected at ${r.injectedAt} (TTL ${r.ttl})`);
        log(`   ciphertext (truncated): ${r.ciphertextPreview}`);
        refresh();
    }

    async function gossip() {
        const r = await api.gossip();
        log(`🔄 Gossip: ${r.transfers} transfer(s) — ${JSON.stringify(r.deviceCounts)}`);
        refresh();
    }

    async function flushBridges() {
        const r = await api.flush();
        log(`📡 ${r.uploadsAttempted} bridge upload(s):`);
        r.results.forEach(res => {
            log(`   ${res.bridgeNode} packet ${res.packetId} → ${res.outcome}` +
                (res.reason ? ` (${res.reason})` : ''));
        });
        refresh();
    }

    async function resetMesh() {
        await api.reset();
        log('🗑 mesh + idempotency cache cleared');
        refresh();
    }

    // ---- wire up ------------------------------------------------------------
    document.addEventListener('DOMContentLoaded', () => {
        $('#btn-send').addEventListener('click',   sendPacket);
        $('#btn-gossip').addEventListener('click', gossip);
        $('#btn-flush').addEventListener('click',  flushBridges);
        $('#btn-reset').addEventListener('click',  resetMesh);

        refresh();
        setInterval(refresh, REFRESH_INTERVAL_MS);
    });
})();
