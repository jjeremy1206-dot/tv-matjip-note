/* TV맛집노트 지도 (Leaflet 1.9.4 + OpenStreetMap France 타일 + MarkerCluster 1.5.3)
 *
 * Kotlin(WebView) 쪽에서 호출하는 전역 함수:
 *   window.setItems(arrayOrJsonString)  — 마커 목록을 통째로 교체하고 전체 범위에 맞춘다
 *   window.syncFavorites([id, ...])     — 찜 상태만 갱신한다(화면 위치는 유지)
 *   window.jumpToRegion('서울')          — 지역(전국/서울/인천/경기/강원/충청/전라/경상/제주)으로 이동
 *
 * JS 에서 Kotlin(AndroidBridge) 으로 알리는 것:
 *   AndroidBridge.onMapReady() / onDetail(id) / onNaverMap(id) / onToggleFavorite(id)
 */
(function () {
  'use strict';

  var REGIONS = {
    '전국': [36.4, 127.8, 7],
    '서울': [37.5665, 126.9780, 11],
    '인천': [37.4563, 126.7052, 11],
    '경기': [37.4138, 127.5183, 10],
    '강원': [37.8228, 128.1555, 9],
    '충청': [36.5184, 126.8000, 9],
    '전라': [35.2000, 127.0000, 9],
    '경상': [35.5000, 128.5000, 9],
    '제주': [33.4996, 126.5312, 10]
  };

  var map = L.map('map', {
    zoomControl: false,
    minZoom: 6,
    maxZoom: 19,
    attributionControl: true
  }).setView([36.4, 127.8], 7);

  L.control.zoom({ position: 'bottomright' }).addTo(map);

  // 타일: OpenStreetMap France(osmfr) — API 키 없이 쓸 수 있는 무료 OSM 타일.
  // OSM France 정책상 무료 모바일 앱이 앱을 식별하는 User-Agent(WebView 쪽에서
  // "TVMatjipNote/0.7.1" 를 덧붙임)와 출처 표시를 지키면 사용할 수 있다.
  // (기존 OpenStreetMap 재단 공개 타일은 앱에서의 대량 사용이 정책상 제한되어 제거함.
  //  CartoDB Voyager 는 2026-12 현재 API 키가 없으면 빈 "API KEY REQUIRED" 타일만 돌려줌.)
  L.tileLayer('https://{s}.tile.openstreetmap.fr/osmfr/{z}/{x}/{y}.png', {
    subdomains: ['a', 'b', 'c'],
    maxZoom: 19,
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a> contributors · Tiles <a href="https://openstreetmap.fr/" target="_blank" rel="noopener">OpenStreetMap France</a>'
  }).addTo(map);

  var cluster = L.markerClusterGroup({
    showCoverageOnHover: false,
    maxClusterRadius: 48,
    disableClusteringAtZoom: 17,
    spiderfyOnMaxZoom: true
  });
  map.addLayer(cluster);

  var markers = {}; // id -> L.Marker
  var items = {};   // id -> 데이터(찜 상태 포함)

  function esc(value) {
    return String(value == null ? '' : value)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  // 2026-12-18 → 12.18 (금)
  var WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토'];
  function formatDate(iso) {
    var m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(iso || ''));
    if (!m) return iso || '';
    var date = new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]));
    var wd = WEEKDAYS[date.getDay()];
    return Number(m[2]) + '.' + m[3] + ' (' + wd + ')';
  }

  // 좌표 정밀도가 exact 가 아니면(동·구·시 단위 등) 대략적 위치 표시를 붙인다.
  function isApproxPrecision(precision) {
    var p = String(precision == null ? '' : precision).trim().toLowerCase();
    return p !== '' && p !== 'exact' && p !== 'none' && p !== 'unknown';
  }

  function pinIcon(fav) {
    return L.divIcon({
      className: 'tv-pin-wrap',
      html: '<div class="tv-pin' + (fav ? ' fav' : '') + '"><span>' + (fav ? '★' : '•') + '</span></div>',
      iconSize: [26, 26],
      iconAnchor: [13, 13],
      popupAnchor: [0, -13]
    });
  }

  function popupHtml(m) {
    // v0.8.0: 미쉐린 항목은 방영일 대신 "미쉐린 3스타 · 서울" / "빕 구르망 · 부산"처럼 보여 준다.
    var isMichelin = String(m.broadcaster || '') === '미쉐린';
    var meta = isMichelin
      ? [m.program, m.region].filter(Boolean).join(' · ')
      : [m.broadcaster, m.program].filter(Boolean).join(' ');
    var sub = isMichelin
      ? '미쉐린 가이드 서울 & 부산 2026'
      : [formatDate(m.airDate), m.region].filter(Boolean).join(' · ');
    var html = '<div class="tv-card">';
    html += '<div class="tv-badge">' + esc(meta || '방송 맛집') + '</div>';
    html += '<div class="tv-title">' + esc(m.name) + '</div>';
    if (sub) html += '<div class="tv-sub">' + esc(sub) + '</div>';
    if (isApproxPrecision(m.coordPrecision)) {
      html += '<div class="tv-approx">📍 대략적 위치<span>동·구 단위 근사값</span></div>';
    }
    if (m.menu) html += '<div class="tv-menu">🍽 ' + esc(m.menu) + '</div>';
    if (m.address) html += '<div class="tv-addr">' + esc(m.address) + '</div>';
    html += '<div class="tv-actions">';
    html += '<button type="button" class="primary" data-action="detail" data-id="' + esc(m.id) + '">상세 보기</button>';
    html += '<button type="button" data-action="naver" data-id="' + esc(m.id) + '">네이버 지도</button>';
    html += '<button type="button" data-action="fav" data-id="' + esc(m.id) + '">' + (m.fav ? '★ 찜 해제' : '☆ 찜하기') + '</button>';
    html += '</div></div>';
    return html;
  }

  function bindPopupButtons(root) {
    if (!root) return;
    var buttons = root.querySelectorAll('button[data-action]');
    for (var i = 0; i < buttons.length; i++) {
      (function (btn) {
        btn.addEventListener('click', function () {
          var id = btn.getAttribute('data-id');
          var action = btn.getAttribute('data-action');
          if (action === 'detail') notify('onDetail', id);
          else if (action === 'naver') notify('onNaverMap', id);
          else if (action === 'fav') notify('onToggleFavorite', id);
        });
      })(buttons[i]);
    }
  }

  function notify(name, id) {
    try {
      if (window.AndroidBridge && typeof window.AndroidBridge[name] === 'function') {
        window.AndroidBridge[name](String(id));
      }
    } catch (e) { /* 브라우저 미리보기에서는 무시 */ }
  }

  window.setItems = function (payload) {
    var list = payload;
    if (typeof payload === 'string') {
      try { list = JSON.parse(payload); } catch (e) { list = []; }
    }
    if (!Array.isArray(list)) list = [];

    cluster.clearLayers();
    markers = {};
    items = {};

    var latlngs = [];
    for (var i = 0; i < list.length; i++) {
      var m = list[i];
      if (!m || typeof m.lat !== 'number' || typeof m.lng !== 'number') continue;
      if (m.lat < 33 || m.lat > 39 || m.lng < 124 || m.lng > 132) continue;

      items[m.id] = m;
      var marker = L.marker([m.lat, m.lng], {
        icon: pinIcon(!!m.fav),
        title: m.name || '',
        keyboard: false
      });
      marker.bindPopup(popupHtml(m), {
        maxWidth: 270,
        minWidth: 220,
        autoPanPadding: [18, 18],
        className: 'tv-popup'
      });
      marker.on('popupopen', function (e) {
        bindPopupButtons(e.popup.getElement());
      });
      markers[m.id] = marker;
      cluster.addLayer(marker);
      latlngs.push([m.lat, m.lng]);
    }

    if (latlngs.length === 1) {
      map.setView(latlngs[0], 14);
    } else if (latlngs.length > 1) {
      map.fitBounds(L.latLngBounds(latlngs), { padding: [24, 24], maxZoom: 12 });
    }
  };

  window.syncFavorites = function (ids) {
    var favSet = {};
    if (Array.isArray(ids)) {
      for (var i = 0; i < ids.length; i++) favSet[String(ids[i])] = true;
    }
    for (var id in items) {
      if (!Object.prototype.hasOwnProperty.call(items, id)) continue;
      var m = items[id];
      var fav = !!favSet[id];
      if (!!m.fav === fav) continue;
      m.fav = fav;
      var marker = markers[id];
      if (!marker) continue;
      marker.setIcon(pinIcon(fav));
      var popup = marker.getPopup();
      if (popup) {
        popup.setContent(popupHtml(m));
        if (popup.isOpen()) bindPopupButtons(popup.getElement());
      }
    }
  };

  window.jumpToRegion = function (name) {
    var region = REGIONS[String(name || '')];
    if (!region) return;
    map.closePopup();
    map.setView([region[0], region[1]], region[2], { animate: true });
  };

  // Kotlin(WebView) 쪽에 지도 준비 완료 알림
  try {
    if (window.AndroidBridge && typeof window.AndroidBridge.onMapReady === 'function') {
      window.AndroidBridge.onMapReady();
    }
  } catch (e) { /* ignore */ }
})();
