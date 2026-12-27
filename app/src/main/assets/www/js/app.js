import { TOOLS, ICONS, detectPlatformClient, getTool } from './tools.js'

const HISTORY_KEY = 'shadow_tools_history_v1'
const THEME_KEY = 'shadow_tools_theme_v1'
const SESSION_KEY = 'shadow_tools_amprem_session_v1'

const state = {
  activeId: 'auto',
  ytFormat: 'mp4',
  ytMode: 'auto',
  ytLimit: 15,
  spMode: 'auto',
  loading: false,
  ampremMode: 'guided', // guided | quick
  ampremExpiresAt: null,
  ampremTimerId: null,
  sessionId: (() => {
    let id = localStorage.getItem(SESSION_KEY)
    if (!id) {
      id = `web_${Date.now()}_${Math.random().toString(36).slice(2, 9)}`
      localStorage.setItem(SESSION_KEY, id)
    }
    return id
  })(),
}

// DOM Refs
const el = {
  sidebar: document.getElementById('sidebar'),
  sidebarBackdrop: document.getElementById('sidebar-backdrop'),
  sidebarNav: document.getElementById('sidebar-nav'),
  btnMenuToggle: document.getElementById('btn-menu-toggle'),
  btnSidebarClose: document.getElementById('btn-sidebar-close'),
  btnThemeToggle: document.getElementById('btn-theme-toggle'),
  btnThemeMobile: document.getElementById('btn-theme-mobile'),
  themeLabel: document.getElementById('theme-label'),

  viewDownloader: document.getElementById('view-downloader'),
  viewAmprem: document.getElementById('view-amprem'),
  viewHistory: document.getElementById('view-history'),

  toolCategoryLabel: document.getElementById('tool-category-label'),
  toolHeading: document.getElementById('tool-heading'),
  toolDescription: document.getElementById('tool-description'),
  downloadForm: document.getElementById('download-form'),
  mediaInput: document.getElementById('media-input'),
  btnClearInput: document.getElementById('btn-clear-input'),
  btnPasteInput: document.getElementById('btn-paste-input'),
  btnSubmitDownload: document.getElementById('btn-submit-download'),
  composerOptions: document.getElementById('composer-options'),
  detectBar: document.getElementById('detect-bar'),
  detectText: document.getElementById('detect-text'),
  toolNotice: document.getElementById('tool-notice'),
  resultArea: document.getElementById('result-area'),
  emptyState: document.getElementById('empty-state'),
  platformStrip: document.getElementById('platform-strip'),
  btnUseExample: document.getElementById('btn-use-example'),

  ampremModeGuided: document.getElementById('amprem-mode-guided'),
  ampremModeQuick: document.getElementById('amprem-mode-quick'),
  ampremTimerBox: document.getElementById('amprem-timer-box'),
  ampremCountdown: document.getElementById('amprem-countdown'),
  ampremSteps: document.getElementById('amprem-steps'),
  ampremFormLink: document.getElementById('amprem-form-link'),
  ampremFormClaim: document.getElementById('amprem-form-claim'),
  ampremEmail: document.getElementById('amprem-email'),
  ampremEmailConfirm: document.getElementById('amprem-email-confirm'),
  ampremLink: document.getElementById('amprem-link'),
  btnAmpremSend: document.getElementById('btn-amprem-send'),
  btnAmpremClaim: document.getElementById('btn-amprem-claim'),
  btnAmpremCancel: document.getElementById('btn-amprem-cancel'),
  ampremFeedback: document.getElementById('amprem-feedback'),

  historyList: document.getElementById('history-list'),
  btnClearHistory: document.getElementById('btn-clear-history'),

  lightbox: document.getElementById('lightbox'),
  lightboxImg: document.getElementById('lightbox-img'),
  lightboxDownload: document.getElementById('lightbox-download'),
  btnLightboxClose: document.getElementById('btn-lightbox-close'),

  toastStack: document.getElementById('toast-stack'),
}

// Helpers
function escapeHtml(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

function toast(msg, type = 'default') {
  const node = document.createElement('div')
  node.className = `toast ${type === 'error' ? 'is-error' : type === 'success' ? 'is-success' : ''}`
  node.textContent = msg
  el.toastStack.appendChild(node)
  setTimeout(() => {
    node.style.opacity = '0'
    node.style.transition = 'opacity 0.2s ease'
    setTimeout(() => node.remove(), 220)
  }, 3200)
}

function setLoading(btn, isLoading, loadingText) {
  btn.disabled = isLoading
  const sp = btn.querySelector('.spinner')
  const tx = btn.querySelector('.btn-text')
  if (sp) sp.classList.toggle('hidden', !isLoading)
  if (tx && loadingText) {
    if (isLoading) {
      tx.dataset.orig = tx.textContent
      tx.textContent = loadingText
    } else if (tx.dataset.orig) {
      tx.textContent = tx.dataset.orig
    }
  }
}

function showNotice(msg, type = 'info') {
  if (!msg) {
    el.toolNotice.classList.add('hidden')
    el.toolNotice.textContent = ''
    return
  }
  el.toolNotice.className = `notice-banner is-${type}`
  el.toolNotice.textContent = msg
}

function triggerDownloadUrl(url, filename = '') {
  const a = document.createElement('a')
  a.href = url
  if (filename) a.download = filename
  a.rel = 'noopener'
  document.body.appendChild(a)
  a.click()
  a.remove()
}

async function copyText(text) {
  try {
    await navigator.clipboard.writeText(text)
    toast('Tautan disalin ke clipboard', 'success')
  } catch {
    toast('Gagal menyalin teks', 'error')
  }
}

// Theme
function applyTheme(theme) {
  document.documentElement.setAttribute('data-theme', theme)
  localStorage.setItem(THEME_KEY, theme)
  if (el.themeLabel) el.themeLabel.textContent = theme === 'dark' ? 'Mode Terang' : 'Mode Gelap'
}

function initTheme() {
  const saved = localStorage.getItem(THEME_KEY)
  if (saved === 'dark' || saved === 'light') {
    applyTheme(saved)
  } else {
    applyTheme('dark')
  }
}

// History
function loadHistory() {
  try {
    return JSON.parse(localStorage.getItem(HISTORY_KEY) || '[]')
  } catch {
    return []
  }
}

function pushHistory({ platform, title, url, kind }) {
  if (!url) return
  const list = loadHistory().filter((x) => x.url !== url || x.platform !== platform)
  list.unshift({
    platform,
    title: title || url,
    url,
    kind: kind || 'single',
    at: new Date().toISOString(),
  })
  localStorage.setItem(HISTORY_KEY, JSON.stringify(list.slice(0, 40)))
}

function renderHistory() {
  const list = loadHistory()
  if (!list.length) {
    el.historyList.innerHTML = `<div class="empty-history">Belum ada riwayat unduhan. Proses tautan pertamamu dari menu Auto-Detect atau salah satu platform.</div>`
    return
  }
  el.historyList.innerHTML = list
    .map((it) => {
      const tool = getTool(it.platform)
      const time = new Date(it.at).toLocaleString('id-ID', {
        day: '2-digit',
        month: 'short',
        hour: '2-digit',
        minute: '2-digit',
      })
      return `
        <div class="history-row">
          <div class="nav-icon">${ICONS[tool.icon] || ICONS.sparkles}</div>
          <div class="history-meta">
            <div class="history-title">${escapeHtml(it.title)}</div>
            <div class="history-sub">${escapeHtml(tool.shortName || it.platform)} · ${escapeHtml(it.kind)} · ${escapeHtml(time)}</div>
          </div>
          <button type="button" class="btn-secondary btn-sm" data-history-open="${escapeHtml(it.platform)}" data-history-url="${escapeHtml(it.url)}">Buka</button>
        </div>`
    })
    .join('')

  el.historyList.querySelectorAll('[data-history-open]').forEach((btn) => {
    btn.addEventListener('click', () => {
      selectTool(btn.dataset.historyOpen)
      el.mediaInput.value = btn.dataset.historyUrl
      updateInputHints()
      el.downloadForm.requestSubmit()
    })
  })
}

// Sidebar & Navigation
function renderSidebar() {
  const groups = []
  for (const tool of TOOLS) {
    let g = groups.find((x) => x.label === tool.group)
    if (!g) {
      g = { label: tool.group, items: [] }
      groups.push(g)
    }
    g.items.push(tool)
  }

  el.sidebarNav.innerHTML = groups
    .map(
      (g) => `
      <div class="nav-group">
        <div class="nav-group-label">${escapeHtml(g.label)}</div>
        ${g.items
          .map(
            (t) => `
          <button
            type="button"
            class="nav-item ${t.highlight === 'teal' ? 'nav-item-teal' : ''} ${state.activeId === t.id ? 'active' : ''}"
            data-tool-id="${t.id}"
            id="nav-${t.id}"
          >
            <span class="nav-icon">${ICONS[t.icon] || ICONS.sparkles}</span>
            <span>${escapeHtml(t.name)}</span>
            ${t.badge ? `<span class="nav-badge">${escapeHtml(t.badge)}</span>` : ''}
          </button>`
          )
          .join('')}
      </div>`
    )
    .join('')

  el.sidebarNav.querySelectorAll('[data-tool-id]').forEach((btn) => {
    btn.addEventListener('click', () => {
      selectTool(btn.dataset.toolId)
      closeMobileSidebar()
    })
  })
}

function renderPlatformStrip() {
  const stripTools = TOOLS.filter((t) => !t.view && t.id !== 'auto')
  el.platformStrip.innerHTML = stripTools
    .map(
      (t) =>
        `<button type="button" class="platform-chip" data-pick-platform="${t.id}">${escapeHtml(t.shortName || t.name)}</button>`
    )
    .join('')
  el.platformStrip.querySelectorAll('[data-pick-platform]').forEach((btn) => {
    btn.addEventListener('click', () => {
      selectTool(btn.dataset.pickPlatform)
      el.mediaInput.focus()
    })
  })
}

function closeMobileSidebar() {
  el.sidebar.classList.remove('open')
  el.sidebarBackdrop.classList.remove('open')
}

function renderComposerOptions() {
  const detected = state.activeId === 'auto' ? detectPlatformClient(el.mediaInput.value) : null
  const effective = state.activeId === 'auto' ? detected : state.activeId

  if (effective === 'youtube' || effective === 'ytmusic') {
    const isMusic = /music\.youtube\.com/i.test(el.mediaInput.value)
    if (isMusic) state.ytFormat = 'mp3'
    el.composerOptions.classList.remove('hidden')
    el.composerOptions.innerHTML = `
      <div class="opt-group">
        <span class="opt-label">Format</span>
        <div class="segmented" role="group" aria-label="Format YouTube">
          <button type="button" class="seg-btn ${state.ytFormat === 'mp4' ? 'active' : ''}" data-yt-fmt="mp4" ${isMusic ? 'disabled title="YouTube Music hanya mendukung MP3"' : ''}>MP4 Video</button>
          <button type="button" class="seg-btn ${state.ytFormat === 'mp3' ? 'active' : ''}" data-yt-fmt="mp3">MP3 Audio</button>
        </div>
      </div>
      <div class="opt-group">
        <span class="opt-label">Mode</span>
        <div class="segmented" role="group" aria-label="Mode YouTube">
          <button type="button" class="seg-btn ${state.ytMode === 'auto' ? 'active' : ''}" data-yt-mode="auto">Auto</button>
          <button type="button" class="seg-btn ${state.ytMode === 'single' ? 'active' : ''}" data-yt-mode="single">Single</button>
          <button type="button" class="seg-btn ${state.ytMode === 'playlist' ? 'active' : ''}" data-yt-mode="playlist">Playlist</button>
        </div>
      </div>
      <div class="opt-group">
        <label class="opt-label" for="yt-limit-select">Maks Playlist</label>
        <select id="yt-limit-select" class="opt-select">
          <option value="5" ${state.ytLimit === 5 ? 'selected' : ''}>5 item</option>
          <option value="10" ${state.ytLimit === 10 ? 'selected' : ''}>10 item</option>
          <option value="15" ${state.ytLimit === 15 ? 'selected' : ''}>15 item</option>
          <option value="25" ${state.ytLimit === 25 ? 'selected' : ''}>25 item</option>
        </select>
      </div>`

    el.composerOptions.querySelectorAll('[data-yt-fmt]').forEach((b) => {
      b.addEventListener('click', () => {
        state.ytFormat = b.dataset.ytFmt
        renderComposerOptions()
      })
    })
    el.composerOptions.querySelectorAll('[data-yt-mode]').forEach((b) => {
      b.addEventListener('click', () => {
        state.ytMode = b.dataset.ytMode
        renderComposerOptions()
      })
    })
    const sel = document.getElementById('yt-limit-select')
    if (sel) {
      sel.addEventListener('change', () => {
        state.ytLimit = Number(sel.value) || 15
      })
    }
    return
  }

  if (effective === 'spotify') {
    el.composerOptions.classList.remove('hidden')
    el.composerOptions.innerHTML = `
      <div class="opt-group">
        <span class="opt-label">Mode Spotify</span>
        <div class="segmented" role="group" aria-label="Mode Spotify">
          <button type="button" class="seg-btn ${state.spMode === 'auto' ? 'active' : ''}" data-sp-mode="auto">Unduh / Play</button>
          <button type="button" class="seg-btn ${state.spMode === 'search' ? 'active' : ''}" data-sp-mode="search">Cari Lagu</button>
        </div>
      </div>`
    el.composerOptions.querySelectorAll('[data-sp-mode]').forEach((b) => {
      b.addEventListener('click', () => {
        state.spMode = b.dataset.spMode
        renderComposerOptions()
      })
    })
    return
  }

  el.composerOptions.classList.add('hidden')
  el.composerOptions.innerHTML = ''
}

function updateInputHints() {
  const val = el.mediaInput.value.trim()
  el.btnClearInput.classList.toggle('hidden', !val)

  if (state.activeId === 'auto' && val) {
    const det = detectPlatformClient(val)
    if (det) {
      const tool = getTool(det)
      const extra =
        det === 'youtube' && /music\.youtube\.com/i.test(val)
          ? ' (YT Music · MP3)'
          : det === 'youtube' && /[?&]list=/i.test(val)
            ? ' (terdeteksi parameter playlist)'
            : ''
      el.detectText.textContent = `Terdeteksi: ${tool.name}${extra}`
      el.detectBar.classList.remove('hidden')
    } else {
      el.detectBar.classList.add('hidden')
    }
  } else {
    el.detectBar.classList.add('hidden')
  }
  renderComposerOptions()
}

function selectTool(id) {
  state.activeId = id
  const tool = getTool(id)

  document.querySelectorAll('#sidebar-nav .nav-item').forEach((n) => {
    n.classList.toggle('active', n.dataset.toolId === id)
  })

  el.viewDownloader.classList.add('hidden')
  el.viewAmprem.classList.add('hidden')
  el.viewHistory.classList.add('hidden')

  if (tool.view === 'amprem') {
    el.viewAmprem.classList.remove('hidden')
    checkAmpremSession()
    return
  }

  if (tool.view === 'history') {
    el.viewHistory.classList.remove('hidden')
    renderHistory()
    return
  }

  el.viewDownloader.classList.remove('hidden')
  el.toolCategoryLabel.textContent = tool.category || 'Downloader'
  el.toolHeading.textContent = tool.title || tool.name
  el.toolDescription.textContent = tool.description || ''
  el.mediaInput.placeholder = tool.placeholder || 'Tempel link media...'
  showNotice('')
  updateInputHints()
}

// Renderers for Downloader Results
function showSkeleton() {
  el.emptyState.classList.add('hidden')
  el.resultArea.classList.remove('hidden')
  el.resultArea.innerHTML = `
    <div class="skeleton-card" aria-label="Memuat hasil...">
      <div class="skel-line w-40"></div>
      <div class="skel-line w-70"></div>
      <div class="skel-line h-lg"></div>
    </div>`
}

function renderResult(data) {
  el.emptyState.classList.add('hidden')
  el.resultArea.classList.remove('hidden')

  if (data.notice) {
    showNotice(data.notice, 'info')
  } else if (data.switchedToMp3) {
    showNotice('Link YouTube Music hanya mendukung audio MP3. Otomatis dialihkan ke MP3.', 'info')
  }

  if (data.kind === 'search') {
    renderSearchResult(data)
    return
  }

  if (data.kind === 'playlist') {
    renderPlaylistResult(data)
    return
  }

  if (data.kind === 'file') {
    renderFileResult(data)
    return
  }

  if (data.kind === 'gallery') {
    renderGalleryResult(data)
    return
  }

  renderSingleResult(data)
}

function renderStats(stats) {
  if (!stats || typeof stats !== 'object') return ''
  const labels = { views: 'Views', likes: 'Likes', comments: 'Komen', shares: 'Share', plays: 'Putar', collects: 'Simpan' }
  const parts = Object.entries(stats)
    .filter(([, v]) => v !== undefined && v !== null && v !== '')
    .map(([k, v]) => `<span>${labels[k] || k}: ${escapeHtml(v)}</span>`)
  return parts.length ? `<div class="stats-row">${parts.join('')}</div>` : ''
}

function renderSingleResult(data) {
  const media = data.media || []
  const primary = media[0] || data.audio
  if (!primary) {
    if (data.isHlsOnly && data.sourceUrl) {
      el.resultArea.innerHTML = `
        <div class="result-card" style="padding: 22px">
          <h2 class="result-title">${escapeHtml(data.title)}</h2>
          <p class="result-author">${escapeHtml(data.author || '')}</p>
          <p class="view-subtitle">Track ini hanya tersedia dalam stream HLS dari SoundCloud.</p>
          <div style="margin-top: 14px">
            <a href="${escapeHtml(data.sourceUrl)}" target="_blank" rel="noopener" class="btn-primary btn-sm">Buka di SoundCloud</a>
          </div>
        </div>`
      return
    }
    el.resultArea.innerHTML = `<div class="notice-banner is-error">Tidak ada media yang dapat ditampilkan.</div>`
    return
  }

  const isAudio = primary.type === 'audio'
  const isVideo = primary.type === 'video'
  const previewSrc = primary.previewUrl || primary.url
  const downloadSrc = primary.proxyUrl || primary.url

  const previewHtml = isAudio
    ? `
      <div class="media-audio-pane">
        ${data.thumbnail ? `<img src="${escapeHtml(data.thumbnail)}" alt="${escapeHtml(data.title)}" />` : ''}
        <audio controls preload="metadata" src="${escapeHtml(previewSrc)}"></audio>
      </div>`
    : isVideo
      ? `
      <div class="media-preview-pane">
        <video controls playsinline preload="metadata" ${data.thumbnail ? `poster="${escapeHtml(data.thumbnail)}"` : ''} src="${escapeHtml(previewSrc)}"></video>
      </div>`
      : `
      <div class="media-preview-pane">
        <img src="${escapeHtml(previewSrc)}" alt="${escapeHtml(data.title)}" data-zoom-src="${escapeHtml(previewSrc)}" data-zoom-dl="${escapeHtml(downloadSrc)}" style="cursor:zoom-in" />
      </div>`

  const altButtons = media
    .slice(1)
    .map(
      (m) =>
        `<a class="btn-secondary btn-sm" href="${escapeHtml(m.proxyUrl || m.url)}" download="${escapeHtml(m.filename || '')}">${escapeHtml(m.label || m.quality || 'Unduh Alternatif')}</a>`
    )
    .join('')

  const audioBtn =
    !isAudio && data.audio
      ? `<a class="btn-secondary btn-sm" href="${escapeHtml(data.audio.proxyUrl || data.audio.url)}" download="${escapeHtml(data.audio.filename || '')}">Unduh Audio (MP3)</a>`
      : ''

  const switchFormatBtn =
    data.hasPlaylistAlso && data.sourceUrl
      ? `<button type="button" class="btn-secondary btn-sm" id="btn-load-as-playlist">Muat sebagai Playlist</button>`
      : ''

  el.resultArea.innerHTML = `
    <article class="result-card">
      <div class="media-result-layout">
        ${previewHtml}
        <div class="media-meta-pane">
          <div>
            <div class="result-tag-row">
              <span class="meta-tag">${escapeHtml(data.platform)}</span>
              ${data.format ? `<span class="meta-tag meta-tag-teal">${escapeHtml(data.format.toUpperCase())}</span>` : ''}
              ${data.cached ? `<span class="meta-tag meta-tag-teal">Cache</span>` : ''}
              ${data.duration && data.duration !== '-' ? `<span class="meta-tag">${escapeHtml(data.duration)}</span>` : ''}
            </div>
            <h2 class="result-title" style="margin-top:10px">${escapeHtml(data.title)}</h2>
            <p class="result-author">${escapeHtml(data.author || '')}${data.album && data.album !== '-' ? ` · ${escapeHtml(data.album)}` : ''}</p>
            ${renderStats(data.stats)}
          </div>

          <div class="dl-list">
            <div class="dl-row">
              <a class="btn-primary" href="${escapeHtml(downloadSrc)}" download="${escapeHtml(primary.filename || '')}">Unduh ${escapeHtml(primary.label || (isAudio ? 'MP3' : isVideo ? 'Video' : 'Gambar'))}</a>
              <button type="button" class="btn-secondary" data-copy-url="${escapeHtml(primary.url)}">Salin Link</button>
            </div>
            ${altButtons || audioBtn || switchFormatBtn ? `<div class="alt-links">${altButtons}${audioBtn}${switchFormatBtn}</div>` : ''}
            ${
              data.sourceUrl
                ? `<a class="link-btn" style="align-self:flex-start;padding-left:0;font-size:12.5px" href="${escapeHtml(data.sourceUrl)}" target="_blank" rel="noopener">Buka sumber asli ↗</a>`
                : ''
            }
          </div>
        </div>
      </div>
    </article>`

  bindCommonResultActions(data)

  const plBtn = document.getElementById('btn-load-as-playlist')
  if (plBtn) {
    plBtn.addEventListener('click', () => {
      state.ytMode = 'playlist'
      el.mediaInput.value = data.sourceUrl
      renderComposerOptions()
      el.downloadForm.requestSubmit()
    })
  }
}

function renderGalleryResult(data) {
  const items = data.media || []
  el.resultArea.innerHTML = `
    <article class="result-card">
      <div class="gallery-header">
        <div>
          <div class="result-tag-row">
            <span class="meta-tag">${escapeHtml(data.platform)}</span>
            <span class="meta-tag meta-tag-teal">${items.length} media</span>
          </div>
          <h2 class="result-title" style="margin-top:6px">${escapeHtml(data.title)}</h2>
          <p class="result-author">${escapeHtml(data.author || '')}</p>
        </div>
        <div style="display:flex;gap:8px;flex-wrap:wrap">
          <button type="button" class="btn-primary btn-sm" id="btn-download-all-slides">Unduh Semua (${items.length})</button>
          ${data.audio ? `<a class="btn-secondary btn-sm" href="${escapeHtml(data.audio.proxyUrl || data.audio.url)}" download="${escapeHtml(data.audio.filename || '')}">Unduh Audio</a>` : ''}
        </div>
      </div>
      <div class="gallery-grid">
        ${items
          .map((item, i) => {
            const pSrc = item.previewUrl || item.url
            const dSrc = item.proxyUrl || item.url
            return `
            <div class="gallery-item">
              ${
                item.type === 'video'
                  ? `<video class="gallery-video" controls playsinline preload="metadata" src="${escapeHtml(pSrc)}"></video>`
                  : `<img class="gallery-thumb" src="${escapeHtml(pSrc)}" alt="${escapeHtml(item.label || `Slide ${i + 1}`)}" data-zoom-src="${escapeHtml(pSrc)}" data-zoom-dl="${escapeHtml(dSrc)}" />`
              }
              <div class="gallery-item-foot">
                <span>${escapeHtml(item.label || `#${i + 1}`)}</span>
                <a class="link-btn" href="${escapeHtml(dSrc)}" download="${escapeHtml(item.filename || '')}">Unduh</a>
              </div>
            </div>`
          })
          .join('')}
      </div>
    </article>`

  bindCommonResultActions(data)

  document.getElementById('btn-download-all-slides')?.addEventListener('click', () => {
    items.forEach((item, idx) => {
      setTimeout(() => triggerDownloadUrl(item.proxyUrl || item.url, item.filename || ''), idx * 450)
    })
    toast(`Mengunduh ${items.length} file...`, 'success')
  })
}

function renderSearchResult(data) {
  const items = data.items || []
  el.resultArea.innerHTML = `
    <article class="result-card">
      <div class="playlist-header">
        <div>
          <span class="meta-tag">${escapeHtml(data.platform)}</span>
          <h2 class="result-title" style="margin-top:6px">Hasil pencarian: "${escapeHtml(data.query)}"</h2>
          <p class="result-author">${items.length} hasil ditemukan — klik Unduh untuk mengambil media.</p>
        </div>
      </div>
      <div class="track-list">
        ${items
          .map(
            (it) => `
          <div class="track-row">
            ${it.thumbnail ? `<img class="track-thumb ${data.platform === 'spotify' ? 'track-thumb-sq' : ''}" src="${escapeHtml(it.thumbnail)}" alt="" />` : ''}
            <div class="track-meta">
              <div class="track-title">${escapeHtml(it.title)}</div>
              <div class="track-sub">${escapeHtml(it.author || '')}${it.album && it.album !== '-' ? ` · ${escapeHtml(it.album)}` : ''}${it.views ? ` · ${escapeHtml(it.views)} views` : ''}</div>
            </div>
            ${it.duration ? `<span class="track-dur">${escapeHtml(it.duration)}</span>` : ''}
            <div class="track-actions">
              <button type="button" class="btn-primary btn-sm" data-pick-item-url="${escapeHtml(it.url)}" data-pick-item-platform="${escapeHtml(data.platform)}">Unduh</button>
            </div>
          </div>`
          )
          .join('')}
      </div>
    </article>`

  el.resultArea.querySelectorAll('[data-pick-item-url]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const targetUrl = btn.dataset.pickItemUrl
      const targetPlat = btn.dataset.pickItemPlatform
      if (!targetUrl) return
      selectTool(targetPlat)
      el.mediaInput.value = targetUrl
      if (targetPlat === 'spotify') state.spMode = 'auto'
      updateInputHints()
      el.downloadForm.requestSubmit()
    })
  })
}

function renderPlaylistResult(data) {
  const items = data.items || []
  const isYt = data.platform === 'youtube' || data.platform === 'ytmusic'
  const isMusic = Boolean(data.isMusic)

  el.resultArea.innerHTML = `
    <article class="result-card">
      <div class="playlist-header">
        <div class="playlist-info">
          ${data.thumbnail || items[0]?.thumbnail ? `<img class="playlist-cover" src="${escapeHtml(data.thumbnail || items[0]?.thumbnail)}" alt="" />` : ''}
          <div style="min-width:0">
            <div class="result-tag-row">
              <span class="meta-tag">${escapeHtml(data.platform)}</span>
              <span class="meta-tag meta-tag-teal">Playlist · ${items.length} item</span>
            </div>
            <h2 class="result-title" style="margin-top:5px">${escapeHtml(data.title)}</h2>
            <p class="result-author">${escapeHtml(data.author || '')}</p>
          </div>
        </div>
        ${
          data.hasVideoAlso && data.sourceUrl
            ? `<button type="button" class="btn-secondary btn-sm" id="btn-load-as-single">Unduh 1 Video Saja</button>`
            : ''
        }
      </div>

      ${
        isYt
          ? `
        <div class="playlist-toolbar">
          <label style="display:flex;align-items:center;gap:8px;font-size:13px;font-weight:600;cursor:pointer">
            <input type="checkbox" id="pl-select-all" class="track-check" checked />
            <span>Pilih semua (${items.length})</span>
          </label>
          <div style="display:flex;gap:8px;flex-wrap:wrap">
            ${!isMusic ? `<button type="button" class="btn-primary btn-sm" id="pl-batch-mp4">Unduh Terpilih (MP4)</button>` : ''}
            <button type="button" class="btn-secondary btn-sm" id="pl-batch-mp3">Unduh Terpilih (MP3)</button>
          </div>
        </div>
        <div id="pl-progress" class="playlist-progress hidden">
          <span id="pl-progress-text">Menyiapkan...</span>
          <div class="progress-track"><div id="pl-progress-fill" class="progress-fill" style="width:0%"></div></div>
        </div>`
          : ''
      }

      <div class="track-list">
        ${items
          .map(
            (it, idx) => `
          <div class="track-row" data-pl-row="${idx}">
            ${isYt ? `<input type="checkbox" class="track-check pl-item-check" data-idx="${idx}" checked />` : ''}
            ${it.thumbnail ? `<img class="track-thumb ${data.platform === 'soundcloud' ? 'track-thumb-sq' : ''}" src="${escapeHtml(it.thumbnail)}" alt="" />` : ''}
            <div class="track-meta">
              <div class="track-title">${it.index || idx + 1}. ${escapeHtml(it.title)}</div>
              <div class="track-sub">${escapeHtml(it.author || '')}</div>
            </div>
            <span class="track-dur">${escapeHtml(it.duration || '-')}</span>
            <div class="track-actions">
              ${
                isYt
                  ? `
                ${!isMusic ? `<button type="button" class="btn-secondary btn-sm" data-yt-one="${escapeHtml(it.url)}" data-yt-one-fmt="mp4">MP4</button>` : ''}
                <button type="button" class="btn-primary btn-sm" data-yt-one="${escapeHtml(it.url)}" data-yt-one-fmt="mp3">MP3</button>`
                  : `
                <button type="button" class="btn-primary btn-sm" data-sc-one="${escapeHtml(it.url)}">Ambil MP3</button>`
              }
            </div>
          </div>`
          )
          .join('')}
      </div>
    </article>`

  document.getElementById('btn-load-as-single')?.addEventListener('click', () => {
    state.ytMode = 'single'
    el.mediaInput.value = data.sourceUrl
    renderComposerOptions()
    el.downloadForm.requestSubmit()
  })

  // Individual SoundCloud playlist item
  el.resultArea.querySelectorAll('[data-sc-one]').forEach((btn) => {
    btn.addEventListener('click', () => {
      el.mediaInput.value = btn.dataset.scOne
      selectTool('soundcloud')
      el.downloadForm.requestSubmit()
    })
  })

  // Individual YouTube playlist item
  el.resultArea.querySelectorAll('[data-yt-one]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const orig = btn.textContent
      btn.disabled = true
      btn.textContent = '...'
      try {
        const res = await fetch('/api/youtube/item', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ url: btn.dataset.ytOne, format: btn.dataset.ytOneFmt }),
        })
        const json = await res.json()
        if (!res.ok || !json.ok) throw new Error(json.error || 'Gagal mengambil item')
        const m = json.data?.media?.[0]
        if (m) {
          triggerDownloadUrl(m.proxyUrl || m.url, m.filename)
          toast(`Mengunduh: ${json.data.title}`, 'success')
        }
      } catch (err) {
        toast(err.message, 'error')
      } finally {
        btn.disabled = false
        btn.textContent = orig
      }
    })
  })

  // Select all & batch download for YouTube playlist
  const selectAll = document.getElementById('pl-select-all')
  if (selectAll) {
    selectAll.addEventListener('change', () => {
      el.resultArea.querySelectorAll('.pl-item-check').forEach((c) => {
        c.checked = selectAll.checked
      })
    })
  }

  async function runBatch(fmt) {
    const selectedIdxs = [...el.resultArea.querySelectorAll('.pl-item-check')]
      .filter((c) => c.checked)
      .map((c) => Number(c.dataset.idx))
    if (!selectedIdxs.length) {
      toast('Pilih minimal 1 item terlebih dahulu', 'error')
      return
    }
    const progBox = document.getElementById('pl-progress')
    const progText = document.getElementById('pl-progress-text')
    const progFill = document.getElementById('pl-progress-fill')
    progBox.classList.remove('hidden')

    let done = 0
    let okCount = 0
    for (const idx of selectedIdxs) {
      const item = items[idx]
      progText.textContent = `Memproses ${done + 1}/${selectedIdxs.length}: ${item.title}`
      progFill.style.width = `${Math.round((done / selectedIdxs.length) * 100)}%`
      try {
        const res = await fetch('/api/youtube/item', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ url: item.url, format: fmt }),
        })
        const json = await res.json()
        if (res.ok && json.ok && json.data?.media?.[0]) {
          const m = json.data.media[0]
          triggerDownloadUrl(m.proxyUrl || m.url, m.filename)
          okCount++
        }
      } catch {}
      done++
      progFill.style.width = `${Math.round((done / selectedIdxs.length) * 100)}%`
    }
    progText.textContent = `Selesai: ${okCount}/${selectedIdxs.length} item berhasil dipicu unduhannya (${fmt.toUpperCase()}).`
    toast(`Batch selesai: ${okCount}/${selectedIdxs.length} berhasil`, okCount ? 'success' : 'error')
  }

  document.getElementById('pl-batch-mp4')?.addEventListener('click', () => runBatch('mp4'))
  document.getElementById('pl-batch-mp3')?.addEventListener('click', () => runBatch('mp3'))
}

function renderFileResult(data) {
  const f = data.file || {}
  el.resultArea.innerHTML = `
    <article class="result-card">
      <div class="file-card">
        <div class="file-icon-box">${escapeHtml((f.ext || 'FILE').slice(0, 4))}</div>
        <div class="file-meta">
          <div class="result-tag-row">
            <span class="meta-tag">${escapeHtml(data.platform)}</span>
            ${f.size ? `<span class="meta-tag meta-tag-teal">${escapeHtml(f.size)}</span>` : ''}
          </div>
          <h2 class="result-title" style="margin-top:6px">${escapeHtml(f.name || data.title)}</h2>
          <p class="result-author">Tipe: ${escapeHtml(f.type || '-')} · Upload: ${escapeHtml(f.uploaded || '-')}</p>
        </div>
        <div class="file-actions">
          ${
            f.proxyUrl
              ? `<a class="btn-primary btn-sm" href="${escapeHtml(f.proxyUrl)}" download="${escapeHtml(f.name || '')}">Unduh via Server</a>`
              : ''
          }
          <a class="btn-secondary btn-sm" href="${escapeHtml(f.directUrl)}" target="_blank" rel="noopener">Link Langsung ↗</a>
          <button type="button" class="btn-secondary btn-sm" data-copy-url="${escapeHtml(f.directUrl)}">Salin Link</button>
        </div>
      </div>
      ${
        f.tooLargeForProxy
          ? `<div style="padding:0 22px 18px;font-size:12.5px;color:var(--warn)">Ukuran file melebihi batas proxy 100 MB. Gunakan tombol <strong>Link Langsung</strong> di atas.</div>`
          : ''
      }
    </article>`

  bindCommonResultActions(data)
}

function bindCommonResultActions() {
  el.resultArea.querySelectorAll('[data-copy-url]').forEach((btn) => {
    btn.addEventListener('click', () => copyText(btn.dataset.copyUrl))
  })
  el.resultArea.querySelectorAll('[data-zoom-src]').forEach((img) => {
    img.addEventListener('click', () => {
      el.lightboxImg.src = img.dataset.zoomSrc
      el.lightboxDownload.href = img.dataset.zoomDl || img.dataset.zoomSrc
      el.lightbox.classList.remove('hidden')
    })
  })
}

// Download Form Submit
el.downloadForm.addEventListener('submit', async (e) => {
  e.preventDefault()
  const input = el.mediaInput.value.trim()
  if (!input) {
    showNotice('Masukkan URL atau kata kunci terlebih dahulu.', 'warn')
    el.mediaInput.focus()
    return
  }

  const platform = state.activeId === 'auto' ? 'auto' : state.activeId
  const mode = platform === 'youtube' || platform === 'ytmusic' ? state.ytMode : platform === 'spotify' ? state.spMode : 'auto'

  state.loading = true
  setLoading(el.btnSubmitDownload, true, 'Memproses...')
  showNotice('')
  showSkeleton()

  try {
    const res = await fetch('/api/download', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        platform,
        input,
        format: state.ytFormat,
        mode,
        limit: state.ytLimit,
      }),
    })
    const json = await res.json()
    if (!res.ok || !json.ok) {
      throw new Error(json.error || 'Gagal memproses permintaan.')
    }
    renderResult(json.data)
    pushHistory({
      platform: json.platform,
      title: json.data?.title || input,
      url: input,
      kind: json.data?.kind || 'single',
    })
  } catch (err) {
    el.resultArea.classList.add('hidden')
    el.emptyState.classList.remove('hidden')
    showNotice(err.message, 'error')
  } finally {
    state.loading = false
    setLoading(el.btnSubmitDownload, false)
  }
})

// Input helpers
el.mediaInput.addEventListener('input', updateInputHints)
el.btnClearInput.addEventListener('click', () => {
  el.mediaInput.value = ''
  updateInputHints()
  el.mediaInput.focus()
})
el.btnPasteInput.addEventListener('click', async () => {
  try {
    const txt = await navigator.clipboard.readText()
    if (txt) {
      el.mediaInput.value = txt.trim()
      updateInputHints()
      toast('Tautan ditempel', 'success')
    }
  } catch {
    toast('Izinkan akses clipboard di browser atau gunakan Ctrl+V', 'error')
  }
})
el.btnUseExample.addEventListener('click', () => {
  const tool = getTool(state.activeId)
  if (tool.example) {
    el.mediaInput.value = tool.example
    updateInputHints()
    el.mediaInput.focus()
  }
})

// AM Premium Logic
function setAmpremFeedback(msg, type = 'info') {
  if (!msg) {
    el.ampremFeedback.classList.add('hidden')
    el.ampremFeedback.textContent = ''
    return
  }
  el.ampremFeedback.className = `amprem-feedback is-${type}`
  el.ampremFeedback.textContent = msg
}

function setAmpremStep(step) {
  const step1 = el.ampremSteps.querySelector('[data-step="1"]')
  const step2 = el.ampremSteps.querySelector('[data-step="2"]')
  step1.classList.remove('active', 'done')
  step2.classList.remove('active', 'done')

  if (state.ampremMode === 'quick') {
    el.ampremSteps.classList.add('hidden')
    el.ampremFormLink.classList.add('hidden')
    el.ampremFormClaim.classList.remove('hidden')
    return
  }

  el.ampremSteps.classList.remove('hidden')
  if (step === 1) {
    step1.classList.add('active')
    el.ampremFormLink.classList.remove('hidden')
    el.ampremFormClaim.classList.add('hidden')
  } else if (step === 2) {
    step1.classList.add('done')
    step2.classList.add('active')
    el.ampremFormLink.classList.add('hidden')
    el.ampremFormClaim.classList.remove('hidden')
  } else if (step === 3) {
    step1.classList.add('done')
    step2.classList.add('done')
  }
}

function stopCountdown() {
  if (state.ampremTimerId) clearInterval(state.ampremTimerId)
  state.ampremTimerId = null
  state.ampremExpiresAt = null
  el.ampremTimerBox.classList.add('hidden')
}

function startCountdown(expiresAt) {
  stopCountdown()
  state.ampremExpiresAt = expiresAt
  el.ampremTimerBox.classList.remove('hidden')

  const tick = () => {
    const rem = Math.max(0, state.ampremExpiresAt - Date.now())
    const s = Math.ceil(rem / 1000)
    el.ampremCountdown.textContent = `${String(Math.floor(s / 60)).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`
    if (rem <= 0) {
      stopCountdown()
      setAmpremStep(1)
      setAmpremFeedback('Proses dibatalkan otomatis karena waktu 5 menit sudah habis.', 'error')
    }
  }
  tick()
  state.ampremTimerId = setInterval(tick, 1000)
}

async function checkAmpremSession() {
  try {
    const res = await fetch(`/api/amprem/status?sessionId=${encodeURIComponent(state.sessionId)}`)
    const json = await res.json()
    if (json.ok && json.active && json.session) {
      el.ampremEmail.value = json.session.email
      el.ampremEmailConfirm.value = json.session.email
      if (state.ampremMode === 'guided') setAmpremStep(2)
      startCountdown(json.session.expiresAt)
    }
  } catch {}
}

el.ampremModeGuided.addEventListener('click', () => {
  state.ampremMode = 'guided'
  el.ampremModeGuided.classList.add('active')
  el.ampremModeGuided.setAttribute('aria-selected', 'true')
  el.ampremModeQuick.classList.remove('active')
  el.ampremModeQuick.setAttribute('aria-selected', 'false')
  setAmpremStep(state.ampremExpiresAt ? 2 : 1)
})

el.ampremModeQuick.addEventListener('click', () => {
  state.ampremMode = 'quick'
  el.ampremModeQuick.classList.add('active')
  el.ampremModeQuick.setAttribute('aria-selected', 'true')
  el.ampremModeGuided.classList.remove('active')
  el.ampremModeGuided.setAttribute('aria-selected', 'false')
  setAmpremStep(2)
})

el.ampremFormLink.addEventListener('submit', async (e) => {
  e.preventDefault()
  const email = el.ampremEmail.value.trim()
  if (!email) {
    setAmpremFeedback('Masukkan email terlebih dahulu.', 'error')
    return
  }

  setLoading(el.btnAmpremSend, true, 'Mengirim...')
  setAmpremFeedback('')

  try {
    const res = await fetch('/api/amprem/link', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email, sessionId: state.sessionId }),
    })
    const json = await res.json()
    if (!res.ok || !json.ok) throw new Error(json.error || 'Gagal mengirim magic link.')

    if (json.data?.status === 'premium') {
      stopCountdown()
      setAmpremStep(3)
      setAmpremFeedback(json.data.message || 'Akun ini sudah PREMIUM!', 'success')
      toast('Akun sudah premium!', 'success')
      return
    }

    el.ampremEmailConfirm.value = json.data.email || email
    setAmpremStep(2)
    startCountdown(json.data.expiresAt)
    setAmpremFeedback(json.data.message, 'info')
    toast('Magic link terkirim!', 'success')
  } catch (err) {
    setAmpremFeedback(err.message, 'error')
  } finally {
    setLoading(el.btnAmpremSend, false)
  }
})

el.ampremFormClaim.addEventListener('submit', async (e) => {
  e.preventDefault()
  const email = el.ampremEmailConfirm.value.trim() || el.ampremEmail.value.trim()
  const link = el.ampremLink.value.trim()

  setLoading(el.btnAmpremClaim, true, 'Memverifikasi...')
  setAmpremFeedback('')

  try {
    const res = await fetch('/api/amprem/claim', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email, link, sessionId: state.sessionId }),
    })
    const json = await res.json()
    if (!res.ok || !json.ok) throw new Error(json.error || 'Klaim premium gagal.')

    stopCountdown()
    setAmpremStep(3)
    el.ampremLink.value = ''
    setAmpremFeedback(`Berhasil! ${json.data.message} (${json.data.email})`, 'success')
    toast('Premium berhasil diaktifkan!', 'success')
  } catch (err) {
    setAmpremFeedback(err.message, 'error')
  } finally {
    setLoading(el.btnAmpremClaim, false)
  }
})

el.btnAmpremCancel.addEventListener('click', async () => {
  await fetch('/api/amprem/cancel', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ sessionId: state.sessionId }),
  }).catch(() => null)
  stopCountdown()
  el.ampremLink.value = ''
  setAmpremStep(1)
  setAmpremFeedback('Sesi dibatalkan. Kamu dapat mengirim magic link baru.', 'info')
})

// History Clear
el.btnClearHistory.addEventListener('click', () => {
  localStorage.removeItem(HISTORY_KEY)
  renderHistory()
  toast('Riwayat dibersihkan', 'success')
})

// Theme & Mobile Drawer & Lightbox
const toggleTheme = () => {
  const cur = document.documentElement.getAttribute('data-theme')
  applyTheme(cur === 'dark' ? 'light' : 'dark')
}
el.btnThemeToggle.addEventListener('click', toggleTheme)
el.btnThemeMobile.addEventListener('click', toggleTheme)

el.btnMenuToggle.addEventListener('click', () => {
  el.sidebar.classList.add('open')
  el.sidebarBackdrop.classList.add('open')
})
el.btnSidebarClose.addEventListener('click', closeMobileSidebar)
el.sidebarBackdrop.addEventListener('click', closeMobileSidebar)

el.btnLightboxClose.addEventListener('click', () => el.lightbox.classList.add('hidden'))
el.lightbox.addEventListener('click', (e) => {
  if (e.target === el.lightbox) el.lightbox.classList.add('hidden')
})
document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape') el.lightbox.classList.add('hidden')
})

// Boot
initTheme()
renderSidebar()
renderPlatformStrip()
selectTool('auto')
