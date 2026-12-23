'use strict';

const $ = id => document.getElementById(id);

/** Only in this variable: not in a cookie, not in localStorage. */
let authorization = null;
let phones = [];
let balances = new Map();
let busy = false;

/** Where each phone is drawn. Which phones exist and who can reach whom comes from the API. */
const POSITIONS = {
    'phone-alice': [70, 120], 'phone-bob': [70, 300], 'phone-carol': [590, 105], 'phone-dave': [290, 365],
    'relay-1': [280, 50], 'relay-2': [270, 210], 'relay-3': [480, 185], 'relay-4': [480, 325],
    'bridge-1': [700, 50], 'bridge-2': [700, 195], 'bridge-3': [700, 325]
};
const SERVER = [870, 195];
const HOP_MILLIS = matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 700;

class ApiError extends Error {
    constructor(status, problem) {
        super(problem.detail ?? `The server answered ${status}`);
        this.status = status;
        this.fields = problem.fields;
    }
}

async function api(method, path, body) {
    const response = await fetch(`api/v1${path}`, {
        method,
        // Without this, a wrong password would open the browser's own login window.
        credentials: 'omit',
        headers: { Authorization: authorization, ...(body && { 'Content-Type': 'application/json' }) },
        body: body && JSON.stringify(body)
    });
    const text = await response.text();
    if (!response.ok) {
        let problem = {};
        try {
            problem = JSON.parse(text);
        } catch {
            // Not from the application, for example from a proxy.
        }
        throw new ApiError(response.status, problem);
    }
    return text ? JSON.parse(text) : null;
}

/** Runs one action at a time and shows its error. */
async function run(action) {
    if (busy) {
        return;
    }
    busy = true;
    document.querySelectorAll('button').forEach(button => button.disabled = true);
    $('message').hidden = true;
    try {
        await action();
    } catch (error) {
        showError(error);
    } finally {
        busy = false;
        document.querySelectorAll('button').forEach(button => button.disabled = false);
    }
}

function showError(error) {
    let text = error.message;
    if (error.status === 401) {
        authorization = null;
        $('demo').hidden = true;
        $('login').hidden = false;
        text = 'The user or password is wrong.';
    } else if (error.fields) {
        text += ': ' + Object.entries(error.fields).map(([field, problem]) => `${field} ${problem}`).join(', ');
    } else if (error instanceof TypeError) {
        text = 'The server cannot be reached.';
    }
    $('message').textContent = text;
    $('message').hidden = false;
}

// ---------------------------------------------------------------- actions

$('login').addEventListener('submit', event => {
    event.preventDefault();
    run(async () => {
        const login = new TextEncoder().encode(`${$('username').value}:${$('password').value}`);
        authorization = 'Basic ' + btoa(String.fromCharCode(...login));
        const accounts = await api('GET', '/accounts');
        $('password').value = '';
        $('login').hidden = true;
        try {
            phones = await api('GET', '/simulator/phones');
        } catch (error) {
            if (error.status === 404) {
                throw new Error('The simulator is off. Start the server with UPI_SIMULATOR_ENABLED=true to use this page.');
            }
            throw error;
        }
        fillCustomers();
        showBalances(accounts);
        drawMesh();
        showStatus();
        $('demo').hidden = false;
    });
});

$('pay').addEventListener('submit', event => {
    event.preventDefault();
    run(async () => {
        await api('POST', '/simulator/payments', {
            senderVpa: $('sender').value,
            receiverVpa: $('receiver').value,
            amount: $('amount').value,
            pin: $('pin').value
        });
        await refreshPhones();
        $('status').textContent = 'Signed and encrypted. The payment is only on the sender\'s phone; the server knows nothing.';
    });
});

$('round').addEventListener('click', () => run(async () => {
    const before = new Map(phones.map(phone => [phone.name, phone.packets]));
    const round = await api('POST', '/simulator/rounds');
    const after = await api('GET', '/simulator/phones');
    const hops = [];
    for (const phone of after) {
        if (phone.packets > before.get(phone.name)) {
            const from = phone.linkedTo.filter(name => before.get(name) > 0);
            from.forEach(name => hops.push([POSITIONS[name], POSITIONS[phone.name]]));
        }
    }
    await animate(hops);
    phones = after;
    drawMesh();
    showStatus(round);
}));

$('upload').addEventListener('click', () => run(async () => {
    const carrying = phones.filter(phone => phone.bridge && phone.packets > 0);
    const [response] = await Promise.all([
        api('POST', '/simulator/uploads'),
        animate(carrying.map(phone => [POSITIONS[phone.name], SERVER]))
    ]);
    showUploads(response);
    showBalances(await api('GET', '/accounts'));
    await refreshPhones();
    $('status').textContent = response.uploads === 0
        ? 'No bridge has a packet yet. Pass it on first.'
        : 'The bridges have their answers and deleted their copies.';
}));

$('clear').addEventListener('click', () => run(async () => {
    await api('DELETE', '/simulator/packets');
    await refreshPhones();
    $('status').textContent = 'All phones are empty. Accounts and payments stay as they are.';
}));

async function refreshPhones() {
    phones = await api('GET', '/simulator/phones');
    drawMesh();
}

// ---------------------------------------------------------------- display

function fillCustomers() {
    const customers = phones.filter(phone => phone.name.startsWith('phone-'))
        .map(phone => `${phone.name.substring('phone-'.length)}@demo`);
    for (const id of ['sender', 'receiver']) {
        $(id).replaceChildren(...customers.map(vpa => new Option(vpa)));
    }
    $('receiver').selectedIndex = 1;
}

function showStatus(round) {
    const bridges = phones.filter(phone => phone.bridge);
    const reached = bridges.filter(phone => phone.packets > 0).length;
    let text;
    if (phones.every(phone => phone.packets === 0)) {
        text = 'No payment is travelling. Start with step 1.';
    } else {
        text = `${reached} of ${bridges.length} bridges have a packet.`;
        if (round) {
            text = `${round.delivered} transfers in this round${round.lost ? `, ${round.lost} lost` : ''}. ${text}`;
        }
    }
    $('status').textContent = text;
}

function showUploads(response) {
    if (response.uploads === 0) {
        return;
    }
    const rejected = response.results.filter(result => !result.duplicate && result.status === 'REJECTED').length;
    const parts = [`${response.uploads} uploads`, `${response.settled} settled`, `${response.duplicates} duplicates`];
    if (rejected) {
        parts.push(`${rejected} rejected`);
    }
    if (response.failed) {
        parts.push(`${response.failed} refused`);
    }
    $('summary').replaceChildren(element('strong', parts.join(' · ')));
    $('results').hidden = false;
    $('results').tBodies[0].replaceChildren(...response.results.map(result => {
        const row = element('tr');
        row.append(element('td', result.bridge), element('td', result.hops),
            element('td', result.paymentId?.substring(0, 8) ?? '–', 'muted'), resultCell(result));
        return row;
    }));
}

function resultCell(result) {
    if (result.error) {
        return element('td', result.error, 'bad');
    }
    const text = result.rejectionReason ? `${result.status}: ${result.rejectionReason}` : result.status;
    return result.duplicate
        ? element('td', `Duplicate (${text})`, 'muted')
        : element('td', text, result.status === 'SETTLED' ? 'good' : 'bad');
}

function showBalances(accounts) {
    $('balances').tBodies[0].replaceChildren(...accounts.filter(account => account.vpa.endsWith('@demo')).map(account => {
        const change = account.balance - (balances.get(account.vpa) ?? account.balance);
        const row = element('tr');
        row.append(element('td', account.vpa), element('td', money(account.balance), 'number'),
            element('td', change ? (change > 0 ? '+' : '−') + money(Math.abs(change)) : '–',
                'number ' + (change > 0 ? 'good' : change < 0 ? 'bad' : 'muted')));
        return row;
    }));
    balances = new Map(accounts.map(account => [account.vpa, account.balance]));
}

function money(value) {
    return value.toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

function drawMesh() {
    const mesh = $('mesh');
    mesh.replaceChildren();
    for (const phone of phones) {
        for (const other of phone.linkedTo) {
            if (phone.name < other) { // every link is listed at both ends
                mesh.append(line(POSITIONS[phone.name], POSITIONS[other]));
            }
        }
        if (phone.bridge) {
            mesh.append(line(POSITIONS[phone.name], SERVER, 'internet'));
        }
    }
    for (const phone of phones) {
        const [x, y] = POSITIONS[phone.name];
        const group = svg('g', { class: `${phone.bridge ? 'bridge' : ''} ${phone.packets ? 'carrying' : ''}` });
        group.append(svg('circle', { cx: x, cy: y, r: 17 }),
            svg('text', { x, y: y + 5, class: 'count' }, phone.packets || ''),
            svg('text', { x, y: phone.name === 'phone-carol' ? y - 26 : y + 36 }, phone.name));
        mesh.append(group);
    }
    mesh.append(svg('rect', { x: SERVER[0] - 45, y: SERVER[1] - 24, width: 90, height: 48, rx: 8 }),
        svg('text', { x: SERVER[0], y: SERVER[1] + 5 }, 'server'));
}

/** Moves one dot along each path and marks the links that were used. */
async function animate(paths) {
    const dots = paths.map(([from, to]) => {
        const used = line(from, to, 'used');
        const dot = svg('circle', { cx: from[0], cy: from[1], r: 7, class: 'moving' });
        $('mesh').querySelector('g').before(used, dot); // behind the phones, so their names stay readable
        return dot.animate(
            [{ transform: 'none' }, { transform: `translate(${to[0] - from[0]}px, ${to[1] - from[1]}px)` }],
            { duration: HOP_MILLIS, easing: 'ease-in-out', fill: 'forwards' }).finished;
    });
    await Promise.all(dots);
}

function line(from, to, className = '') {
    return svg('line', { x1: from[0], y1: from[1], x2: to[0], y2: to[1], class: className });
}

function svg(name, attributes, text) {
    const node = document.createElementNS('http://www.w3.org/2000/svg', name);
    Object.entries(attributes).forEach(([key, value]) => node.setAttribute(key, value));
    if (text !== undefined) {
        node.textContent = text;
    }
    return node;
}

function element(name, text = '', className = '') {
    const node = document.createElement(name);
    node.textContent = text; // never innerHTML: names come from the database
    node.className = className;
    return node;
}
