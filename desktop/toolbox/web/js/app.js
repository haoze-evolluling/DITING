window.App = {
  activeTab: 'dns',
  isBusy: false,

  init() {
    this.bindNavigation();
    this.bindTheme();
    this.bindTerminal();
    this.bindModuleEvents();

    window.addEventListener('pywebviewready', () => {
      this.log('system', 'PyWebView API 桥接层已成功挂载。');
      LogoModule.refreshPreview();
      VersionModule.refreshAndroidVersions();
    });

    window.onBackendEvent = (payload) => {
      this.handleBackendEvent(payload);
    };
  },

  bindNavigation() {
    document.querySelectorAll('.nav-item').forEach(btn => {
      btn.addEventListener('click', () => {
        const targetTab = btn.getAttribute('data-tab');
        this.switchTab(targetTab);
      });
    });
  },

  switchTab(tabId) {
    this.activeTab = tabId;
    document.querySelectorAll('.nav-item').forEach(b => {
      b.classList.toggle('active', b.getAttribute('data-tab') === tabId);
    });
    document.querySelectorAll('.tab-pane').forEach(p => {
      p.classList.toggle('active', p.id === `pane-${tabId}`);
    });
    if (tabId === 'logo') {
      LogoModule.refreshPreview();
    } else if (tabId === 'version') {
      VersionModule.refreshAndroidVersions();
    }
  },

  bindTheme() {
    const toggle = document.getElementById('theme-toggle');
    toggle.addEventListener('click', () => {
      const current = document.documentElement.getAttribute('data-theme');
      const next = current === 'dark' ? 'light' : 'dark';
      window.__applyTheme(next);
      try { localStorage.setItem('diting_theme_mode', next); } catch (e) {   }
    });
  },

  toast(message, type = 'ok') {
    const host = document.getElementById('toast-host');
    if (!host) return;
    const el = document.createElement('div');
    el.className = `toast ${type}`;
    el.textContent = message;
    host.appendChild(el);
    setTimeout(() => {
      el.style.transition = 'opacity 0.2s ease';
      el.style.opacity = '0';
      setTimeout(() => el.remove(), 220);
    }, 2600);
  },

  logCount: 0,

  bindTerminal() {
    document.getElementById('btn-log-clear').addEventListener('click', () => {
      const output = document.getElementById('terminal-output');
      output.textContent = '';
      this.logCount = 0;
      const badge = document.getElementById('terminal-badge');
      if (badge) badge.style.display = 'none';
    });

    document.getElementById('btn-log-copy').addEventListener('click', () => {
      const text = document.getElementById('terminal-output').innerText;
      navigator.clipboard.writeText(text).then(() => {
        this.toast('日志内容已复制到剪贴板', 'ok');
      }).catch((e) => {
        this.log('error', `复制日志失败: ${e}`);
      });
    });

    document.getElementById('btn-log-toggle').addEventListener('click', () => {
      const sec = document.getElementById('terminal-section');
      sec.classList.toggle('collapsed');
    });
  },

  async openPath(path) {
    try {
      const res = await window.pywebview.api.open_explorer(path);
      if (!res.success) this.toast(res.message || '无法打开路径', 'error');
    } catch (e) {
      this.log('error', `打开路径异常: ${e}`);
    }
  },

  setBusy(busy, label = '') {
    this.isBusy = busy;
    const indicator = document.getElementById('global-status');
    if (!indicator) return;
    const dot = indicator.querySelector('.dot');
    const text = indicator.querySelector('.text');
    const spinner = document.getElementById('terminal-spinner');
    const sec = document.getElementById('terminal-section');

    if (busy) {
      dot.className = 'dot busy';
      text.textContent = label || '处理中...';
      if (spinner) spinner.style.display = 'inline-block';
      if (sec && sec.classList.contains('collapsed')) {
        sec.classList.remove('collapsed');
      }
    } else {
      dot.className = 'dot idle';
      text.textContent = '就绪';
      if (spinner) spinner.style.display = 'none';
    }
  },

  reportError(label, error) {
    this.log('error', `${label}异常: ${error}`);
    this.toast(`${label}异常: ${error}`, 'error');
  },

  /** 同步请求：执行期间显示忙碌，结束后恢复。 */
  async runRequest(busyLabel, errorLabel, action) {
    this.setBusy(true, busyLabel);
    try {
      return await action();
    } catch (e) {
      this.reportError(errorLabel, e);
    } finally {
      this.setBusy(false);
    }
  },

  /** 后台任务：成功启动后保持忙碌，由完成事件复位；未启动或抛错时立即复位。 */
  async startTask(busyLabel, errorLabel, notStartedMessage, action) {
    this.setBusy(true, busyLabel);
    try {
      const res = await action();
      if (!res.started) {
        this.setBusy(false);
        this.toast(res.message || notStartedMessage, 'warn');
      }
      return res;
    } catch (e) {
      this.setBusy(false);
      this.reportError(errorLabel, e);
    }
  },

  log(level, msg) {
    const output = document.getElementById('terminal-output');
    if (!output) return;
    const timeStr = new Date().toTimeString().split(' ')[0];
    const div = document.createElement('div');
    div.className = `log-line log-${level}`;
    div.textContent = `[${timeStr}] [${level.toUpperCase()}] ${msg}`;
    output.appendChild(div);

    while (output.childElementCount > 1200) {
      output.removeChild(output.firstElementChild);
    }
    output.scrollTop = output.scrollHeight;

    this.logCount += 1;
    const badge = document.getElementById('terminal-badge');
    if (badge) {
      badge.style.display = 'inline-block';
      badge.textContent = `${this.logCount} 条`;
    }
  },

  handleBackendEvent(event) {
    if (!event || !event.type) return;
    const { type, data } = event;

    if (type === 'log') {
      this.log(data.level, data.message);
    } else if (type === 'dns_benchmark_done') {
      DNSModule.onBenchmarkDone(data);
    } else if (type === 'scan_done') {
      ScannerModule.onScanDone(data);
    } else if (type === 'logo_export_done') {
      LogoModule.onExportDone(data);
    } else if (type === 'version_sync_done') {
      VersionModule.onSyncDone(data);
    }
  },

  bindModuleEvents() {
    document.getElementById('btn-dns-query').addEventListener('click', () => DNSModule.query());
    document.getElementById('btn-dns-bench').addEventListener('click', () => DNSModule.benchmark());
    document.querySelectorAll('.dns-preset-row button').forEach(btn => {
      btn.addEventListener('click', () => DNSModule.setPreset(btn.getAttribute('data-dns')));
    });
    const copyAnsBtn = document.getElementById('btn-dns-copy-answers');
    if (copyAnsBtn) copyAnsBtn.addEventListener('click', () => DNSModule.copyAnswers());

    document.getElementById('btn-scan-start').addEventListener('click', () => ScannerModule.startScan());
    const filterAllBtn = document.getElementById('btn-filter-all');
    if (filterAllBtn) filterAllBtn.addEventListener('click', () => ScannerModule.setFilter('all'));
    const filterExcBtn = document.getElementById('btn-filter-exceeded');
    if (filterExcBtn) filterExcBtn.addEventListener('click', () => ScannerModule.setFilter('exceeded'));

    document.getElementById('btn-logo-export').addEventListener('click', () => LogoModule.exportAssets());
    document.getElementById('btn-logo-open-res').addEventListener('click', () => {
      App.openPath('android/app/assets/images');
    });
    const openBrandBtn = document.getElementById('btn-logo-open-brand');
    if (openBrandBtn) {
      openBrandBtn.addEventListener('click', () => App.openPath('desktop/toolbox/assets/brand'));
    }

    document.getElementById('btn-android-refresh').addEventListener('click', () => VersionModule.refreshAndroidVersions());
    document.getElementById('btn-android-sync').addEventListener('click', () => VersionModule.syncAndroidVersion());
    const androidBumpPatch = document.getElementById('btn-android-bump-patch');
    if (androidBumpPatch) androidBumpPatch.addEventListener('click', () => VersionModule.bumpAndroidVersion('patch'));
    const androidBumpMinor = document.getElementById('btn-android-bump-minor');
    if (androidBumpMinor) androidBumpMinor.addEventListener('click', () => VersionModule.bumpAndroidVersion('minor'));
  }
};

window.addEventListener('DOMContentLoaded', () => {
  App.init();
});
