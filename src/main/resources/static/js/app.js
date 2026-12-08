/* mytaxi single-page UI: talks to the Spring Boot REST API and listens on STOMP /topic/map. */
(() => {
  'use strict';

  const $ = (sel) => document.querySelector(sel);
  const money = (v) => 'R ' + Number(v || 0).toFixed(2);
  const time = (iso) => iso ? new Date(iso).toLocaleTimeString('en-ZA', {hour: '2-digit', minute: '2-digit'}) : '';

  const state = {
    token: localStorage.getItem('mytaxi.token'),
    role: localStorage.getItem('mytaxi.role'),
    name: localStorage.getItem('mytaxi.name'),
    username: localStorage.getItem('mytaxi.username'),
    map: {waitingPassengers: [], onlineDrivers: [], locations: []},
    driver: null,
    passenger: null,
    stomp: null,
  };

  /* ---------------- api ---------------- */
  async function api(path, {method = 'GET', body} = {}) {
    const res = await fetch('/api' + path, {
      method,
      headers: Object.assign({'Content-Type': 'application/json'},
        state.token ? {Authorization: 'Bearer ' + state.token} : {}),
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    if (res.status === 401) {
      logout();
      throw new Error('Session expired, sign in again');
    }
    const text = await res.text();
    const data = text ? JSON.parse(text) : null;
    if (!res.ok) throw new Error((data && data.message) || res.statusText);
    return data;
  }

  function toast(msg, isErr = false) {
    const el = $('#toast');
    el.textContent = msg;
    el.className = 'toast' + (isErr ? ' err' : '');
    clearTimeout(toast.t);
    toast.t = setTimeout(() => el.classList.add('hidden'), 4200);
  }

  const guard = (fn) => async (...args) => {
    try { return await fn(...args); } catch (e) { toast(e.message, true); }
  };

  /* ---------------- auth ---------------- */
  async function login(username, password) {
    const data = await api('/auth/login', {method: 'POST', body: {username, password}});
    state.token = data.token; state.role = data.role; state.name = data.fullName; state.username = data.username;
    localStorage.setItem('mytaxi.token', data.token);
    localStorage.setItem('mytaxi.role', data.role);
    localStorage.setItem('mytaxi.name', data.fullName);
    localStorage.setItem('mytaxi.username', data.username);
    start();
  }

  function logout() {
    localStorage.clear();
    state.token = state.role = null;
    if (state.stomp) { try { state.stomp.deactivate(); } catch (e) {} state.stomp = null; }
    $('#main-view').classList.add('hidden');
    $('#login-view').classList.remove('hidden');
  }

  /* ---------------- live map ---------------- */
  async function loadMap() {
    state.map = await api('/map/state');
    renderMaps();
  }

  function connectLive() {
    if (state.stomp) { try { state.stomp.deactivate(); } catch (e) {} }
    const client = new StompJs.Client({
      webSocketFactory: () => new SockJS('/ws'),
      reconnectDelay: 4000,
      onConnect: () => {
        $('#live').classList.add('on');
        client.subscribe('/topic/map', (frame) => {
          const evt = JSON.parse(frame.body);
          if (evt.type.startsWith('DRIVER')) {
            if (evt.type === 'DRIVER_MOVED' || evt.type === 'DRIVER_ONLINE') upsertDriver(evt.payload);
            else if (evt.type === 'DRIVER_OFFLINE') {
              state.map.onlineDrivers = state.map.onlineDrivers.filter(d => d.driverId !== evt.payload);
            }
            renderMaps();
          } else {
            loadMap().catch(() => {});
            if (evt.type === 'TRIP_ACCEPTED' || evt.type === 'TRIP_STARTED' || evt.type === 'TRIP_COMPLETED'
                || evt.type === 'TRIP_CANCELLED') refreshCurrent();
            if (evt.type === 'PASSENGER_WAITING' && state.role === 'DRIVER') {
              toast('New passenger waiting: ' + evt.payload.passengerName);
            }
            if (evt.type === 'TRIP_ACCEPTED' && state.role === 'PASSENGER') {
              toast('A taxi accepted your trip!');
            }
          }
        });
      },
      onWebSocketClose: () => $('#live').classList.remove('on'),
    });
    client.activate();
    state.stomp = client;
  }

  function upsertDriver(d) {
    const list = state.map.onlineDrivers.filter(x => x.driverId !== d.driverId);
    list.push(d);
    state.map.onlineDrivers = list;
  }

  /* ---------------- drawing ---------------- */
  const LAYOUT = {padX: 70, roadY: 210, height: 420, width: 1000};

  function project(lat, lng) {
    const stops = state.map.locations || [];
    if (!stops.length) return {x: LAYOUT.width / 2, y: LAYOUT.roadY};
    const minLat = Math.min(...stops.map(s => s.lat)), maxLat = Math.max(...stops.map(s => s.lat));
    const minLng = Math.min(...stops.map(s => s.lng)), maxLng = Math.max(...stops.map(s => s.lng));
    const latSpan = (maxLat - minLat) || 1e-6, lngSpan = (maxLng - minLng) || 1e-6;
    const t = ((lng - minLng) / lngSpan);
    const x = LAYOUT.padX + t * (LAYOUT.width - LAYOUT.padX * 2);
    const y = LAYOUT.roadY + ((maxLat - lat) / latSpan) * 90 - 45;
    return {x, y};
  }

  function roundRect(ctx, x, y, w, h, r) {
    ctx.beginPath();
    ctx.moveTo(x + r, y);
    ctx.arcTo(x + w, y, x + w, y + h, r);
    ctx.arcTo(x + w, y + h, x, y + h, r);
    ctx.arcTo(x, y + h, x, y, r);
    ctx.arcTo(x, y, x + w, y, r);
    ctx.closePath();
  }

  function drawMap(canvasId, opts) {
    const canvas = document.getElementById(canvasId);
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    const W = LAYOUT.width, H = LAYOUT.height;
    ctx.clearRect(0, 0, W, H);

    // background blocks
    ctx.fillStyle = '#12171d';
    ctx.fillRect(0, 0, W, H);
    ctx.fillStyle = '#161d25';
    for (let x = 20; x < W; x += 90) ctx.fillRect(x, 30, 62, 120);
    for (let x = 30; x < W; x += 110) ctx.fillRect(x, 280, 74, 110);

    // the main road
    ctx.strokeStyle = '#2f3945';
    ctx.lineWidth = 34;
    ctx.lineCap = 'round';
    ctx.beginPath();
    ctx.moveTo(LAYOUT.padX, LAYOUT.roadY);
    ctx.lineTo(W - LAYOUT.padX, LAYOUT.roadY);
    ctx.stroke();
    ctx.strokeStyle = '#8a7420';
    ctx.lineWidth = 2;
    ctx.setLineDash([16, 14]);
    ctx.beginPath();
    ctx.moveTo(LAYOUT.padX, LAYOUT.roadY);
    ctx.lineTo(W - LAYOUT.padX, LAYOUT.roadY);
    ctx.stroke();
    ctx.setLineDash([]);

    const stops = state.map.locations || [];
    stops.forEach((s) => {
      const p = project(s.lat, s.lng);
      ctx.fillStyle = '#6b7684';
      ctx.beginPath();
      ctx.arc(p.x, p.y, 5, 0, Math.PI * 2);
      ctx.fill();
      ctx.save();
      ctx.translate(p.x, p.y);
      ctx.rotate(-Math.PI / 5);
      ctx.fillStyle = '#93a0ae';
      ctx.font = '12px -apple-system, Segoe UI, Roboto, sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText(s.name.replace('Main Rd & ', ''), 0, 26);
      ctx.restore();
    });

    // waiting passengers
    (state.map.waitingPassengers || []).forEach((w) => {
      const p = project(w.lat, w.lng);
      ctx.fillStyle = '#3b82f6';
      ctx.beginPath();
      ctx.arc(p.x, p.y - 26, 9, 0, Math.PI * 2);
      ctx.fill();
      ctx.strokeStyle = '#93c5fd';
      ctx.lineWidth = 2;
      ctx.beginPath();
      ctx.arc(p.x, p.y - 26, 14 + Math.sin(Date.now() / 300) * 2, 0, Math.PI * 2);
      ctx.stroke();
      ctx.fillStyle = '#dbeafe';
      ctx.font = '600 12px -apple-system, Segoe UI, Roboto, sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText(w.passengerName, p.x, p.y - 46);
    });

    // online drivers
    (state.map.onlineDrivers || []).forEach((d) => {
      const p = project(d.lat, d.lng);
      ctx.fillStyle = '#f5c518';
      roundRect(ctx, p.x - 12, p.y - 8, 24, 16, 4);
      ctx.fill();
      ctx.fillStyle = '#1a1400';
      ctx.fillRect(p.x - 7, p.y - 3, 14, 5);
      ctx.fillStyle = '#e9edf2';
      ctx.font = '11px -apple-system, Segoe UI, Roboto, sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText(d.taxiRegistration, p.x, p.y + 24);
    });

    if (opts && opts.me) {
      const p = project(opts.me.lat, opts.me.lng);
      ctx.fillStyle = '#22c55e';
      ctx.beginPath();
      ctx.arc(p.x, p.y, 8, 0, Math.PI * 2);
      ctx.fill();
      ctx.strokeStyle = 'rgba(34,197,94,.35)';
      ctx.lineWidth = 8;
      ctx.beginPath();
      ctx.arc(p.x, p.y, 14, 0, Math.PI * 2);
      ctx.stroke();
    }
    if (opts && opts.pickup) {
      const p = project(opts.pickup.lat, opts.pickup.lng);
      ctx.strokeStyle = '#f5c518';
      ctx.lineWidth = 3;
      ctx.beginPath();
      ctx.arc(p.x, p.y, 20, 0, Math.PI * 2);
      ctx.stroke();
    }
  }

  function renderMaps() {
    if (state.role === 'PASSENGER') {
      const pickup = selectedStop('#pickup-select');
      drawMap('map', {pickup: pickup, me: state.passenger && state.passenger.onRoad ? pickup : null});
    } else if (state.role === 'DRIVER') {
      drawMap('driver-map', state.driver && state.driver.lat != null ? {me: {lat: state.driver.lat, lng: state.driver.lng}} : {});
    }
  }
  setInterval(renderMaps, 600);

  function selectedStop(sel) {
    const id = Number($(sel).value);
    return (state.map.locations || []).find(l => l.id === id);
  }

  /* ---------------- passenger ---------------- */
  function fillStopSelects() {
    const stops = state.map.locations || [];
    const options = stops.map(s => `<option value="${s.id}">${s.name}</option>`).join('');
    const keep = (el, def) => {
      const v = el.value;
      el.innerHTML = options;
      if (v && [...el.options].some(o => o.value === v)) el.value = v;
      else if (def) el.value = def;
    };
    keep($('#pickup-select'), stops[2] ? String(stops[2].id) : undefined);
    const drop = $('#dropoff-select');
    const dv = drop.value;
    drop.innerHTML = '<option value="">Not sure yet</option>' + options;
    drop.value = dv;
    const planFrom = $('#plan-from'), planTo = $('#plan-to');
    const pv = planFrom.value, tv = planTo.value;
    planFrom.innerHTML = options; planTo.innerHTML = options;
    planFrom.value = pv || (stops[0] ? String(stops[0].id) : '');
    planTo.value = tv || (stops[4] ? String(stops[4].id) : '');
  }

  const loadPassenger = guard(async () => {
    state.passenger = await api('/passenger/me');
    $('#wallet-balance').textContent = money(state.passenger.walletBalance);
    $('#trip-count').textContent = state.passenger.tripCount;
    renderDiscounts(state.passenger.discounts);
    renderActiveTrip(state.passenger.activeTrip);
    renderHistory(await api('/passenger/trips'));
  });

  function renderDiscounts(list) {
    const el = $('#discounts');
    el.classList.remove('muted');
    el.innerHTML = (list || []).length ? list.map(d => `
      <div class="item">
        <div class="main">
          <div class="title">${d.label}</div>
          <div class="sub">${d.validFrom} → ${d.validTo}</div>
        </div>
        <span class="badge ${d.active ? 'ok' : ''}">${d.active ? 'active' : 'expired'}</span>
        <div class="amount">-${Number(d.percentage).toFixed(0)}%</div>
      </div>`).join('') : '<span class="muted">No discounts yet.</span>';
  }

  const STATUS_LABEL = {
    REQUESTED: 'Waiting for a taxi', ACCEPTED: 'Taxi on the way', IN_PROGRESS: 'On the trip',
    COMPLETED: 'Completed', CANCELLED: 'Cancelled',
  };

  function renderActiveTrip(trip) {
    const el = $('#active-trip');
    el.classList.remove('muted');
    if (!trip) {
      el.innerHTML = '<span class="muted">No trip yet. Pick a stop on the map and request a pickup.</span>';
      return;
    }
    el.innerHTML = `
      <div class="item">
        <div class="main">
          <div class="title">${STATUS_LABEL[trip.status] || trip.status} · #${trip.id}</div>
          <div class="sub">${trip.pickupName}${trip.dropoffName ? ' → ' + trip.dropoffName : ''}
            ${trip.driverName ? ' · ' + trip.driverName + ' (' + trip.taxiRegistration + ')' : ''}</div>
          <div class="sub">${Number(trip.distanceKm).toFixed(1)} km · fare ${money(trip.fare)}
            ${Number(trip.discountAmount) > 0 ? '− discount ' + money(trip.discountAmount) : ''}
            · <b>${money(trip.amountDue)}</b> <span class="badge ${trip.paymentMethod.toLowerCase()}">${trip.paymentMethod}</span></div>
        </div>
        <button class="btn small danger" id="cancel-trip">Cancel</button>
      </div>`;
    $('#cancel-trip').onclick = guard(async () => {
      await api('/passenger/trips/' + trip.id + '/cancel', {method: 'POST', body: {reason: 'Cancelled by passenger'}});
      toast('Trip cancelled');
      loadPassenger(); loadMap();
    });
  }

  function renderHistory(trips) {
    const el = $('#history');
    el.classList.remove('muted');
    el.innerHTML = trips.length ? trips.slice(0, 25).map(t => `
      <div class="item">
        <div class="main">
          <div class="title">${t.pickupName}${t.dropoffName ? ' → ' + t.dropoffName : ''}</div>
          <div class="sub">${new Date(t.createdAt).toLocaleString('en-ZA', {day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit'})}
            · ${t.status} ${t.driverName ? '· ' + t.driverName : ''}</div>
        </div>
        <span class="badge ${(t.paymentMethod || '').toLowerCase()}">${t.paymentMethod}</span>
        <div class="amount">${money(t.amountDue)}</div>
      </div>`).join('') : '<span class="muted">No trips yet.</span>';
  }

  async function previewFare() {
    const from = $('#pickup-select').value, to = $('#dropoff-select').value;
    if (!from || !to) {
      $('#fare-preview').innerHTML = 'Pick a destination to see the fare, or request and tell the driver on the way.';
      return;
    }
    const p = await api(`/passenger/plan?from=${from}&to=${to}`);
    $('#fare-preview').innerHTML = `<b>${Number(p.distanceKm).toFixed(1)} km</b> · fare ${money(p.fare)}
      ${Number(p.discountAmount) > 0 ? '− ' + p.discountLabel + ' ' + money(p.discountAmount) : ''}
      · you pay <b>${money(p.amountDue)}</b> · wallet ${money(p.walletBalance)}`;
  }

  /* ---------------- driver ---------------- */
  const loadDriver = guard(async () => {
    state.driver = await api('/driver/me');
    const d = state.driver;
    const pill = $('#driver-state');
    pill.textContent = d.online ? (d.activeTripStatus ? STATUS_LABEL[d.activeTripStatus] : 'online') : 'offline';
    pill.className = 'pill' + (d.online ? (d.activeTripStatus ? ' busy' : ' on') : '');
    $('#toggle-online').textContent = d.online ? 'Go offline' : 'Go online';
    $('#toggle-online').className = 'btn ' + (d.online ? '' : 'primary');

    const trip = await api('/driver/active');
    renderDriverTrip(trip);
    renderDriverHistory(await api('/driver/trips'));
    await renderCheckInState(d);
    loadWaiting();
  });

  function renderWaiting() {
    const el = $('#waiting-list');
    const list = state.map.waitingPassengers || [];
    el.classList.remove('muted');
    el.innerHTML = list.length ? list.map(w => `
      <div class="item">
        <div class="main">
          <div class="title">${w.passengerName}</div>
          <div class="sub">${w.pickupName} · waiting since ${time(w.requestedAt)}</div>
        </div>
        <span class="badge ${w.paymentMethod.toLowerCase()}">${w.paymentMethod}</span>
        <div class="amount">${money(w.estimatedFare)}</div>
        <button class="btn small primary" data-accept="${w.tripId}" ${state.driver && !state.driver.online ? 'disabled' : ''}>Accept</button>
      </div>`).join('') : '<span class="muted">Nobody waiting right now.</span>';
    el.querySelectorAll('[data-accept]').forEach(btn => {
      btn.onclick = guard(async () => {
        await api('/driver/trips/' + btn.dataset.accept + '/accept', {method: 'POST'});
        toast('Passenger accepted');
        loadDriver(); loadMap();
      });
    });
  }

  async function loadWaiting() {
    try { state.map = await api('/map/state'); } catch (e) { /* keep last state */ }
    renderWaiting();
    renderMaps();
  }

  function renderDriverTrip(trip) {
    const el = $('#driver-trip');
    el.classList.remove('muted');
    if (!trip) {
      el.innerHTML = '<span class="muted">No trip. Accept a passenger to start.</span>';
      return;
    }
    const stops = (state.map.locations || []);
    const dropOptions = stops.map(s => `<option value="${s.name}" ${trip.dropoffName === s.name ? 'selected' : ''}>${s.name}</option>`).join('');
    let actions = '';
    if (trip.status === 'ACCEPTED') actions = `<button class="btn primary" id="start-trip">Start trip</button>`;
    if (trip.status === 'IN_PROGRESS') actions = `
      <select id="drop-select" class="grow"><option value="">End at…</option>${dropOptions}</select>
      <button class="btn primary" id="end-trip">End trip</button>`;
    el.innerHTML = `
      <div class="item">
        <div class="main">
          <div class="title">${trip.passengerName} · ${STATUS_LABEL[trip.status]}</div>
          <div class="sub">Pickup: ${trip.pickupName}${trip.dropoffName ? ' → ' + trip.dropoffName : ''}</div>
          <div class="sub">${Number(trip.distanceKm).toFixed(1)} km · ${money(trip.amountDue)}
            <span class="badge ${trip.paymentMethod.toLowerCase()}">${trip.paymentMethod}</span></div>
        </div>
      </div>
      <div class="row" style="margin-top:10px">${actions}</div>`;
    const start = $('#start-trip');
    if (start) start.onclick = guard(async () => {
      await api('/driver/trips/' + trip.id + '/start', {method: 'POST'});
      toast('Trip started'); loadDriver(); loadMap();
    });
    const end = $('#end-trip');
    if (end) end.onclick = guard(async () => {
      const drop = $('#drop-select').value || trip.dropoffName;
      await api('/driver/trips/' + trip.id + '/complete', {method: 'POST', body: {dropoffName: drop}});
      toast('Trip ended and paid'); loadDriver(); loadMap();
    });
  }

  async function renderCheckInState(d) {
    const pill = $('#checkin-state');
    const summary = $('#checkin-summary');
    const list = await api('/driver/check-ins');
    const today = new Date().toISOString().slice(0, 10);
    const done = list.find(c => c.date === today) || (d.checkedInToday ? null : null);
    if (done) {
      pill.textContent = done.status.toLowerCase();
      pill.className = 'pill on';
      summary.innerHTML = `Checked in for ${done.date}: ${done.tripsDone} trips · cash ${money(done.cashTaken)} ·
        in-app ${money(done.inAppTaken)} · handed over ${money(done.amountHandedOver)}`;
      $('#checkin-form').classList.add('hidden');
    } else {
      pill.textContent = 'not done';
      pill.className = 'pill';
      summary.innerHTML = 'File your report when you finish for the day.';
      $('#checkin-form').classList.remove('hidden');
    }
    if (!done) {
      const trips = await api('/driver/trips');
      const todays = trips.filter(t => t.status === 'COMPLETED' && t.completedAt && t.completedAt.slice(0, 10) === today);
      const cash = todays.filter(t => t.paymentMethod === 'CASH').reduce((s, t) => s + Number(t.amountDue), 0);
      const app = todays.filter(t => t.paymentMethod === 'WALLET').reduce((s, t) => s + Number(t.amountDue), 0);
      summary.innerHTML = `Today so far: <b>${todays.length}</b> trips · cash <b>${money(cash)}</b> · in-app <b>${money(app)}</b>`;
      if (!document.activeElement || !['cash-taken', 'cash-handover'].includes(document.activeElement.id)) {
        $('#cash-taken').value = cash.toFixed(2);
        $('#cash-handover').value = cash.toFixed(2);
      }
    }
  }

  function renderDriverHistory(trips) {
    const el = $('#driver-history');
    el.classList.remove('muted');
    el.innerHTML = trips.length ? trips.slice(0, 20).map(t => `
      <div class="item">
        <div class="main">
          <div class="title">${t.passengerName} · ${t.pickupName}</div>
          <div class="sub">${new Date(t.createdAt).toLocaleString('en-ZA', {day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit'})}
            · ${t.status}</div>
        </div>
        <span class="badge ${t.paymentMethod.toLowerCase()}">${t.paymentMethod}</span>
        <div class="amount">${money(t.amountDue)}</div>
      </div>`).join('') : '<span class="muted">No trips yet.</span>';
  }

  /* ---------------- owner ---------------- */
  const loadOwner = guard(async () => {
    const d = await api('/owner/dashboard');
    $('#today-cash').textContent = money(d.todayCash);
    $('#today-inapp').textContent = money(d.todayInApp);
    $('#today-trips').textContent = d.todayTrips;
    $('#total-earnings').textContent = money(d.totalEarnings);
    $('#active-taxis').textContent = d.activeTaxiCount;

    const max = Math.max(1, ...d.byDay.map(x => Number(x.total)));
    $('#by-day').innerHTML = d.byDay.slice().reverse().map(x => `
      <div class="item">
        <div class="main">
          <div class="title">${x.date} <span class="sub">· ${x.trips} trips</span></div>
          <div class="bar" style="margin-top:6px">
            <div class="cash" style="width:${(Number(x.cash) / max * 100).toFixed(1)}%"></div>
            <div class="app" style="width:${(Number(x.inApp) / max * 100).toFixed(1)}%"></div>
          </div>
        </div>
        <div class="amount">${money(x.total)}</div>
      </div>`).join('');

    $('#by-driver').innerHTML = d.byDriver.map(x => `
      <div class="item">
        <div class="main">
          <div class="title">${x.driverName} <span class="sub">· ${x.taxiRegistration}</span></div>
          <div class="sub">${x.trips} trips · cash ${money(x.cash)} · in-app ${money(x.inApp)}</div>
        </div>
        <div class="amount">${money(x.total)}</div>
      </div>`).join('');

    $('#by-taxi').innerHTML = d.byTaxi.map(x => `
      <div class="item">
        <div class="main">
          <div class="title">${x.registration} <span class="sub">· ${x.model}</span></div>
          <div class="sub">driver ${x.driverName} · ${x.trips} trips</div>
        </div>
        <div class="amount">${money(x.total)}</div>
      </div>`).join('');

    const occ = await api('/owner/taxi-occupancy');
    $('#occupancy').innerHTML = occ.map(t => `
      <div class="item">
        <div class="main">
          <div class="title">${t.registration} <span class="badge ${t.status === 'ON_TRIP' ? 'cash' : ''}">${t.status}</span></div>
          <div class="sub">${t.driverName}${t.driverOnline ? ' · online' : ' · offline'}</div>
          ${t.passengers.length ? t.passengers.map(p => `<div class="sub">👤 ${p.passengerName} — ${p.pickupName}${p.dropoffName ? ' → ' + p.dropoffName : ''} (${STATUS_LABEL[p.status] || p.status})</div>`).join('')
            : '<div class="sub">No passengers on board</div>'}
        </div>
      </div>`).join('');

    const checkins = await api('/owner/check-ins');
    $('#checkins').innerHTML = checkins.length ? checkins.map(c => `
      <div class="item">
        <div class="main">
          <div class="title">${c.driverName} <span class="badge ${c.status === 'RECEIVED' ? 'ok' : ''}">${c.status}</span></div>
          <div class="sub">${c.date} · ${c.tripsDone} trips · cash ${money(c.cashTaken)} · in-app ${money(c.inAppTaken)}
            · to hand over ${money(c.amountToHandOver)} · handed ${money(c.amountHandedOver)}</div>
          ${c.notes ? `<div class="sub">“${c.notes}”</div>` : ''}
        </div>
        ${c.status !== 'RECEIVED' ? `<button class="btn small" data-recv="${c.id}">Mark received</button>` : ''}
      </div>`).join('') : '<span class="muted">No check-ins yet.</span>';
    document.querySelectorAll('[data-recv]').forEach(b => {
      b.onclick = guard(async () => {
        await api('/owner/check-ins/' + b.dataset.recv + '/received', {method: 'POST'});
        toast('Marked as received'); loadOwner();
      });
    });
  });

  /* ---------------- wiring ---------------- */
  function start() {
    $('#login-view').classList.add('hidden');
    $('#main-view').classList.remove('hidden');
    $('#who-name').textContent = state.name || state.username;
    $('#who-role').textContent = state.role;
    ['passenger-view', 'driver-view', 'owner-view'].forEach(id => $('#' + id).classList.add('hidden'));

    if (state.role === 'PASSENGER') {
      $('#passenger-view').classList.remove('hidden');
      loadMap().then(() => { fillStopSelects(); previewFare().catch(() => {}); }).catch(e => toast(e.message, true));
      loadPassenger();
      loadPassenger.interval = setInterval(loadPassenger, 8000);
    } else if (state.role === 'DRIVER') {
      $('#driver-view').classList.remove('hidden');
      loadMap().then(loadDriver);
      loadDriver.interval = setInterval(loadDriver, 8000);
    } else if (state.role === 'OWNER') {
      $('#owner-view').classList.remove('hidden');
      loadOwner();
      loadOwner.interval = setInterval(loadOwner, 8000);
    }
    connectLive();
  }

  function stopIntervals() {
    [loadPassenger, loadDriver, loadOwner].forEach(f => { clearInterval(f.interval); f.interval = null; });
  }

  $('#login-form').addEventListener('submit', guard(async (e) => {
    e.preventDefault();
    const f = new FormData(e.target);
    $('#login-error').textContent = '';
    try { await login(f.get('username').trim(), f.get('password')); }
    catch (err) { $('#login-error').textContent = err.message; }
  }));

  document.querySelectorAll('.chip[data-user]').forEach(chip => {
    chip.onclick = guard(async () => {
      const u = chip.dataset.user;
      $('#login-form').username.value = u;
      try { await login(u, 'mytaxi123'); } catch (err) { $('#login-error').textContent = err.message; }
    });
  });

  $('#logout').onclick = () => { stopIntervals(); logout(); };

  // passenger: tapping the map pins the nearest stop
  $('#map').addEventListener('click', (e) => {
    const stops = state.map.locations || [];
    if (!stops.length) return;
    const rect = e.target.getBoundingClientRect();
    const x = (e.clientX - rect.left) * (LAYOUT.width / rect.width);
    const y = (e.clientY - rect.top) * (LAYOUT.height / rect.height);
    let best = null, bestD = Infinity;
    stops.forEach(s => {
      const p = project(s.lat, s.lng);
      const d = Math.hypot(p.x - x, p.y - y);
      if (d < bestD) { bestD = d; best = s; }
    });
    if (best) { $('#pickup-select').value = String(best.id); renderMaps(); previewFare().catch(() => {}); }
  });

  $('#pickup-select').onchange = () => { renderMaps(); previewFare().catch(() => {}); };
  $('#dropoff-select').onchange = () => previewFare().catch(() => {});

  $('#request-form').addEventListener('submit', guard(async (e) => {
    e.preventDefault();
    const stop = selectedStop('#pickup-select');
    if (!stop) return toast('Pick a stop on the main road', true);
    const drop = $('#dropoff-select').value ? selectedStop('#dropoff-select') : null;
    await api('/passenger/trips', {method: 'POST', body: {
      lat: stop.lat, lng: stop.lng, pickupName: stop.name,
      paymentMethod: $('#pay-method').value,
      dropoffName: drop ? drop.name : null,
    }});
    toast('Pickup requested — a taxi will accept shortly');
    loadPassenger(); loadMap();
  }));

  $('#topup-form').addEventListener('submit', guard(async (e) => {
    e.preventDefault();
    const amount = Number($('#topup-amount').value);
    await api('/passenger/wallet/top-up', {method: 'POST', body: {amount}});
    toast('Wallet topped up with ' + money(amount));
    loadPassenger();
  }));

  $('#plan-form').addEventListener('submit', guard(async (e) => {
    e.preventDefault();
    const from = $('#plan-from').value, to = $('#plan-to').value;
    const p = await api(`/passenger/plan?from=${from}&to=${to}`);
    $('#plan-result').innerHTML = `${p.from.name} → ${p.to.name}: <b>${Number(p.distanceKm).toFixed(1)} km</b>,
      fare ${money(p.fare)}${Number(p.discountAmount) > 0 ? `, ${p.discountLabel} −${money(p.discountAmount)}` : ''}
      → <b>${money(p.amountDue)}</b>${p.canPayWithWallet ? ' (wallet covers it)' : ' (top up or pay cash)'}`;
  }));

  $('#toggle-online').onclick = guard(async () => {
    if (state.driver && state.driver.online) {
      await api('/driver/offline', {method: 'POST'});
      toast('You are offline');
    } else {
      const stops = state.map.locations || [];
      const at = stops[Math.floor(Math.random() * stops.length)] || {lat: -26.2041, lng: 28.0473};
      await api(`/driver/online?lat=${at.lat}&lng=${at.lng}`, {method: 'POST'});
      toast('You are online — you appear on the map');
    }
    loadDriver(); loadMap();
  });

  $('#checkin-form').addEventListener('submit', guard(async (e) => {
    e.preventDefault();
    await api('/driver/check-in', {method: 'POST', body: {
      cashTaken: Number($('#cash-taken').value),
      amountHandedOver: Number($('#cash-handover').value),
      notes: $('#checkin-notes').value || null,
    }});
    toast('Check-in sent to the owner');
    $('#checkin-notes').value = '';
    loadDriver();
  }));

  // boot
  if (state.token && state.role) start();
})();
