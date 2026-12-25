/* MENS STORE Admin UI refresh. Progressive enhancement only; no API calls. */
(function () {
  'use strict';

  function pathOf(link) {
    try { return new URL(link.getAttribute('href'), window.location.href).pathname.replace(/\/+$/, '') || '/'; }
    catch (e) { return ''; }
  }
  function category(link) {
    var path = pathOf(link);
    var name = (link.textContent || '').toLocaleLowerCase('vi').trim();
    if (path === '/quan-tri') return 'overview';
    if (path.indexOf('/quan-tri/don-hang') === 0 || name.includes('quản lý đơn hàng')) return 'orders';
    if (path.indexOf('/quan-tri/san-pham') === 0) return 'products';
    if (path.indexOf('/quan-tri/tai-khoan') === 0 || name.includes('khách hàng')) return 'customers';
    if (path.indexOf('/quan-tri/binh-luan') === 0 || name.includes('hỏi đáp') || name.includes('đánh giá') || name.includes('trả hàng') || name.includes('hỗ trợ khách')) return 'customers';
    if (path.indexOf('/quan-tri/danh-muc') === 0 || path.indexOf('/quan-tri/khuyen-mai') === 0 || path.indexOf('/quan-tri/ai') === 0 || path.indexOf('/quan-tri/cau-hinh-van-chuyen') === 0 || name.includes('vận chuyển') || name.includes('ưu đãi') || name.includes('trợ lý')) return 'operations';
    return 'more';
  }
  function current(link, type) {
    var where = window.location.pathname.replace(/\/+$/, '') || '/';
    var target = pathOf(link);
    if (!target) return false;
    if (type === 'overview') return where === '/quan-tri';
    return where === target || where.indexOf(target + '/') === 0;
  }
  function newEl(name, cls, txt) {
    var el = document.createElement(name);
    if (cls) el.className = cls;
    if (txt !== undefined) el.textContent = txt;
    return el;
  }
  function organizeAdminNav() {
    var nav = document.querySelector('nav.adminnav');
    if (!nav || nav.classList.contains('ms-admin-ready')) return;
    // Do not remove unknown custom controls or complex markup.
    var all = Array.from(nav.children);
    if (all.some(function (el) { return el.tagName !== 'A' && el.tagName !== 'FORM'; })) return;
    var links = all.filter(function (el) { return el.tagName === 'A' && el.getAttribute('href'); });
    var forms = all.filter(function (el) { return el.tagName === 'FORM'; });
    if (links.length < 4) return;

    var brand = newEl('div', 'ms-admin-brand');
    brand.append(newEl('span', 'ms-admin-brand-logo', 'MS'), newEl('span', 'ms-admin-brand-text', 'QUẢN TRỊ'));
    var primary = newEl('div', 'ms-admin-primary');
    var menus = newEl('div', 'ms-admin-menus');
    var actions = newEl('div', 'ms-admin-actions');
    var primaryLinks = { overview: null, orders: null, products: null };
    // Instantiate groups on each page instead of sharing state across page loads.
    var groups = {
      customers: { title: 'Khách hàng', items: [] },
      operations: { title: 'Vận hành', items: [] },
      more: { title: 'Khác', items: [] }
    };

    links.forEach(function (link) {
      var kind = category(link);
      if ((kind === 'overview' || kind === 'orders' || kind === 'products') && !primaryLinks[kind]) {
        primaryLinks[kind] = link;
      } else {
        if (!groups[kind]) kind = 'more';
        groups[kind].items.push(link);
      }
    });
    var captions = { overview: 'Tổng quan', orders: 'Đơn hàng', products: 'Sản phẩm' };
    ['overview', 'orders', 'products'].forEach(function (kind) {
      var link = primaryLinks[kind];
      if (!link) return;
      link.title = link.textContent.trim();
      link.textContent = captions[kind];
      link.classList.add('ms-admin-primary-link');
      if (current(link, kind)) { link.classList.add('ms-is-active'); link.setAttribute('aria-current', 'page'); }
      primary.appendChild(link);
    });
    ['customers', 'operations', 'more'].forEach(function (kind) {
      if (!groups[kind].items.length) return;
      var details = newEl('details', 'ms-admin-menu');
      var title = newEl('summary', 'ms-admin-menu-summary', groups[kind].title);
      var box = newEl('div', 'ms-admin-menu-items');
      groups[kind].items.forEach(function (link) {
        link.classList.add('ms-admin-menu-link');
        if (current(link, kind)) { link.classList.add('ms-is-active'); title.classList.add('ms-is-active'); link.setAttribute('aria-current', 'page'); }
        box.appendChild(link);
      });
      details.append(title, box);
      menus.appendChild(details);
    });
    forms.forEach(function (form) {
      form.classList.add('ms-admin-logout');
      actions.appendChild(form);
    });
    var shell = newEl('div', 'ms-admin-nav-shell');
    shell.append(brand, primary, menus, actions);
    nav.replaceChildren(shell);
    nav.classList.add('ms-admin-ready');
    // Close open menus when clicking elsewhere or pressing Escape.
    document.addEventListener('click', function (event) {
      if (event.target.closest('.ms-admin-menu')) {
        document.querySelectorAll('.ms-admin-menu[open]').forEach(function (item) {
          if (!item.contains(event.target)) item.open = false;
        });
        return;
      }
      document.querySelectorAll('.ms-admin-menu[open]').forEach(function (item) { item.open = false; });
    });
    document.addEventListener('keydown', function (event) {
      if (event.key === 'Escape') document.querySelectorAll('.ms-admin-menu[open]').forEach(function (item) { item.open = false; });
    });
  }

  function enhanceDashboard() {
    var form = document.querySelector('main form.report-filters');
    if (!form || form.closest('.ms-admin-filter-panel')) return;
    var heading = document.querySelector('.report-heading .admin-title');
    if (heading) heading.textContent = 'Tổng quan cửa hàng';
    var desc = document.querySelector('.report-heading .muted');
    if (desc) desc.textContent = 'Doanh thu, đơn hàng và hiệu quả kinh doanh';
    var details = newEl('details', 'ms-admin-filter-panel');
    var summary = newEl('summary', 'ms-admin-filter-summary');
    var left = newEl('span', 'ms-admin-filter-summary-title', 'Bộ lọc báo cáo');
    var right = newEl('span', 'ms-admin-filter-summary-hint', 'Bấm để thay đổi thời gian và danh mục');
    summary.append(left, right);
    form.parentElement.insertBefore(details, form);
    details.append(summary, form);
    var period = details.nextElementSibling;
    if (period && period.tagName === 'P' && period.querySelector('b')) period.classList.add('ms-admin-current-period');

    var range = form.querySelector('select[name="range"]');
    var anchor = form.querySelector('[name="anchor"]');
    var from = form.querySelector('[name="from"]');
    var to = form.querySelector('[name="to"]');
    function toggleDates() {
      if (!range) return;
      var custom = range.value === 'custom';
      if (anchor && anchor.closest('label')) anchor.closest('label').classList.toggle('ms-admin-hidden', custom);
      [from, to].forEach(function (node) {
        if (node && node.closest('label')) node.closest('label').classList.toggle('ms-admin-hidden', !custom);
      });
    }
    if (range) { range.addEventListener('change', toggleDates); toggleDates(); }
    if (range && range.value === 'custom') details.open = true;

    var statuses = document.querySelector('.status-list');
    if (statuses) {
      var codes = ['CHO_XAC_NHAN', 'DA_XAC_NHAN', 'DANG_GIAO', 'HOAN_TAT', 'DA_HUY'];
      Array.from(statuses.children).forEach(function (li, index) {
        if (!codes[index] || li.querySelector('a')) return;
        var link = newEl('a', 'ms-admin-status-link');
        link.href = '/quan-tri/don-hang?status=' + encodeURIComponent(codes[index]);
        while (li.firstChild) link.appendChild(li.firstChild);
        li.appendChild(link);
      });
      var explainer = statuses.nextElementSibling;
      if (explainer && explainer.classList.contains('report-note')) {
        var disclosure = newEl('details', 'ms-admin-disclosure');
        var summ = newEl('summary', '', 'Cách tính các chỉ số');
        explainer.parentElement.insertBefore(disclosure, explainer);
        disclosure.append(summ, explainer);
      }
    }
  }

  function init() {
    if (!document.querySelector('nav.adminnav')) return;
    document.body.classList.add('ms-admin-skin');
    organizeAdminNav();
    enhanceDashboard();
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
}());
