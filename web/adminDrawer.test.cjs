const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");

function loadTsModule(relativePath, mocks = {}) {
  const src = fs.readFileSync(path.join(__dirname, relativePath), "utf8");
  const code = ts.transpileModule(src, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      jsx: ts.JsxEmit.React,
      esModuleInterop: true,
    },
  }).outputText;
  const mod = { exports: {} };
  function mockRequire(id) {
    if (Object.hasOwn(mocks, id)) return mocks[id];
    return require(id);
  }
  new Function("require", "module", "exports", code)(mockRequire, mod, mod.exports);
  return mod.exports;
}

function makeFakeControl(label, options = {}) {
  const control = {
    label,
    disabled: Boolean(options.disabled),
    hidden: Boolean(options.hidden),
    ariaHidden: options.ariaHidden ? "true" : null,
    getAttribute(name) {
      return name === "aria-hidden" ? this.ariaHidden : null;
    },
    focus() {
      if (options.onFocus) options.onFocus(control);
    },
  };
  return control;
}

function findElements(node, predicate, out = []) {
  if (!node || typeof node !== "object") return out;
  if (Array.isArray(node)) {
    for (const child of node) findElements(child, predicate, out);
    return out;
  }
  if (predicate(node)) out.push(node);
  if (node.props && node.props.children) {
    findElements(node.props.children, predicate, out);
  }
  return out;
}

function loadAdminLayoutWithDomHarness({
  role = "admin",
  initialOpen = false,
  pathname = "/admin",
} = {}) {
  let activeElement = null;
  const setActive = (el) => {
    activeElement = el;
  };

  const menuTrigger = makeFakeControl("Mở menu điều hướng", { onFocus: setActive });
  const closeButton = makeFakeControl("Đóng menu điều hướng", { onFocus: setActive });
  const navFirst = makeFakeControl("Tổng quan", { onFocus: setActive });
  const navLast = makeFakeControl("Xuất báo cáo", { onFocus: setActive });
  const portalLink = makeFakeControl("Xem Cổng Sinh viên", { onFocus: setActive });
  const backgroundLogout = makeFakeControl("Đăng xuất (nền)", { onFocus: setActive });
  const disabledButton = makeFakeControl("Disabled", { disabled: true, onFocus: setActive });

  const focusablesInDrawer = [
    closeButton,
    navFirst,
    navLast,
    portalLink,
    disabledButton,
  ];

  const dialogNode = {
    open: false,
    showModalCalled: 0,
    closeCalled: 0,
    showModal() {
      this.open = true;
      this.showModalCalled += 1;
    },
    close() {
      this.open = false;
      this.closeCalled += 1;
    },
    focus() {
      setActive(dialogNode);
    },
    querySelectorAll() {
      return focusablesInDrawer;
    },
  };

  let openState = initialOpen;
  const effects = [];
  let refSlot = 0;
  const refs = [
    { current: menuTrigger },
    { current: dialogNode },
    { current: closeButton },
  ];

  const mockReact = {
    ...React,
    useState(init) {
      return [openState, (next) => {
        openState = typeof next === "function" ? next(openState) : next;
      }];
    },
    useRef() {
      return refs[refSlot++ % refs.length];
    },
    useCallback(fn) {
      return fn;
    },
    useEffect(fn) {
      effects.push(fn);
    },
  };

  const modalFocus = loadTsModule("src/utils/modalFocus.ts");
  const roles = loadTsModule("src/utils/roles.ts");
  const announcementAccess = loadTsModule("src/utils/announcement-access.ts", {
    "@/utils/roles": roles,
  });

  const { AdminLayout } = loadTsModule("src/components/layout/AdminLayout.tsx", {
    react: mockReact,
    "next/navigation": { usePathname: () => pathname },
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "@refinedev/core": {
      useGetIdentity: () => ({ data: { id: "u-1", email: "admin@ut.edu.vn", role } }),
      useLogout: () => ({ mutate: () => {} }),
    },
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/auth/AdminGuard": { AdminGuard: ({ children }) => children },
    "@/utils/announcement-access": announcementAccess,
    "@/utils/roles": roles,
    "@/utils/modalFocus": modalFocus,
  });

  const tree = AdminLayout({
    children: React.createElement("div", null, "Nội dung chính"),
  });

  return {
    AdminLayout,
    tree,
    effects,
    dialogNode,
    menuTrigger,
    closeButton,
    navFirst,
    navLast,
    portalLink,
    backgroundLogout,
    getOpen: () => openState,
    getActive: () => activeElement,
    setActive,
    modalFocus,
  };
}

test("trapModalFocusKeyDown thực thi đúng chuẩn W3C APG cho Tab, Shift+Tab và Escape", () => {
  const modalFocus = loadTsModule("src/utils/modalFocus.ts");
  let active = null;
  const first = makeFakeControl("Đóng", { onFocus: (el) => { active = el; } });
  const middle = makeFakeControl("Sự kiện", { onFocus: (el) => { active = el; } });
  const last = makeFakeControl("Xem Cổng Sinh viên", { onFocus: (el) => { active = el; } });
  const disabled = makeFakeControl("Bị khóa", { disabled: true, onFocus: (el) => { active = el; } });
  const hidden = makeFakeControl("Ẩn", { ariaHidden: true, onFocus: (el) => { active = el; } });

  const container = {
    querySelectorAll: () => [first, middle, last, disabled, hidden],
  };

  assert.deepEqual(
    modalFocus.getFocusableElements(container).map((el) => el.label),
    ["Đóng", "Sự kiện", "Xem Cổng Sinh viên"]
  );

  // Focus ban đầu rơi vào nút Đóng
  modalFocus.focusInitialModalElement(container, first);
  assert.equal(active, first);

  // Shift+Tab từ phần tử đầu tiên (Đóng) vòng về phần tử cuối trong drawer, không lọt ra Đăng xuất
  let prevented = false;
  const wrappedBackward = modalFocus.trapModalFocusKeyDown(
    { key: "Tab", shiftKey: true, preventDefault: () => { prevented = true; } },
    container,
    first,
    () => {}
  );
  assert.equal(wrappedBackward, true);
  assert.equal(prevented, true);
  assert.equal(active, last);

  // Tab ở phần tử cuối vòng về phần tử đầu trong drawer
  prevented = false;
  const wrappedForward = modalFocus.trapModalFocusKeyDown(
    { key: "Tab", shiftKey: false, preventDefault: () => { prevented = true; } },
    container,
    last,
    () => {}
  );
  assert.equal(wrappedForward, true);
  assert.equal(prevented, true);
  assert.equal(active, first);

  // Tab ở phần tử giữa tiến tự nhiên bên trong drawer (không chặn)
  prevented = false;
  const stayedInside = modalFocus.trapModalFocusKeyDown(
    { key: "Tab", shiftKey: false, preventDefault: () => { prevented = true; } },
    container,
    middle,
    () => {}
  );
  assert.equal(stayedInside, false);
  assert.equal(prevented, false);

  // Escape gọi đóng và trả focus
  let escaped = false;
  prevented = false;
  const handledEscape = modalFocus.trapModalFocusKeyDown(
    { key: "Escape", preventDefault: () => { prevented = true; } },
    container,
    middle,
    () => { escaped = true; }
  );
  assert.equal(handledEscape, true);
  assert.equal(prevented, true);
  assert.equal(escaped, true);
});

test("AdminLayout: kích hoạt nút menu bằng bàn phím mở modal <dialog>, bẫy Tab hai chiều và trả focus khi Escape/Đóng", () => {
  // 1. Khi đóng: nút hamburger gắn aria-controls + aria-expanded=false, chưa mount <dialog>
  const closedHarness = loadAdminLayoutWithDomHarness({ initialOpen: false });
  const closedHtml = renderToStaticMarkup(closedHarness.tree);
  assert.match(closedHtml, /aria-controls="admin-mobile-drawer"/);
  assert.match(closedHtml, /aria-haspopup="dialog"/);
  assert.match(closedHtml, /aria-expanded="false"/);
  assert.doesNotMatch(closedHtml, /id="admin-mobile-drawer"/);

  const triggers = findElements(
    closedHarness.tree,
    (el) => el.type === "button" && el.props?.["aria-controls"] === "admin-mobile-drawer"
  );
  assert.equal(triggers.length, 1);

  // Mô phỏng nhấn Enter/Space kích hoạt onClick trên nút mở menu
  closedHarness.setActive(closedHarness.menuTrigger);
  triggers[0].props.onClick();
  assert.equal(closedHarness.getOpen(), true);

  // 2. Khi mở: render <dialog id="admin-mobile-drawer" aria-modal="true" aria-label="Menu quản trị">
  const openHarness = loadAdminLayoutWithDomHarness({ initialOpen: true });
  const openHtml = renderToStaticMarkup(openHarness.tree);
  assert.match(
    openHtml,
    /<dialog id="admin-mobile-drawer" aria-modal="true" aria-label="Menu quản trị"/
  );
  assert.match(openHtml, /aria-expanded="true"/);

  // Chạy effect mở modal: gọi showModal() và chuyển focus từ nút mở sang nút Đóng trong drawer
  openHarness.setActive(openHarness.menuTrigger);
  openHarness.effects[1]();
  assert.equal(openHarness.dialogNode.showModalCalled, 1);
  assert.equal(openHarness.dialogNode.open, true);
  assert.equal(openHarness.getActive(), openHarness.closeButton);

  const dialogs = findElements(
    openHarness.tree,
    (el) => el.type === "dialog" && el.props?.id === "admin-mobile-drawer"
  );
  assert.equal(dialogs.length, 1);
  const dialogProps = dialogs[0].props;

  // Thiết lập document.activeElement giả để test handler onKeyDown thực tế của AdminLayout
  const previousDocument = global.document;
  try {
    global.document = {
      get activeElement() {
        return openHarness.getActive();
      },
    };

    // Shift+Tab từ nút Đóng (phần tử đầu) phải vòng tới Xem Cổng Sinh viên (phần tử cuối), không lọt ra nút Đăng xuất nền
    let shiftPrevented = false;
    dialogProps.onKeyDown({
      key: "Tab",
      shiftKey: true,
      preventDefault: () => { shiftPrevented = true; },
    });
    assert.equal(shiftPrevented, true);
    assert.equal(openHarness.getActive(), openHarness.portalLink);
    assert.notEqual(openHarness.getActive(), openHarness.backgroundLogout);

    // Tab từ Xem Cổng Sinh viên (phần tử cuối) phải vòng về nút Đóng, không lọt ra nền
    let tabPrevented = false;
    dialogProps.onKeyDown({
      key: "Tab",
      shiftKey: false,
      preventDefault: () => { tabPrevented = true; },
    });
    assert.equal(tabPrevented, true);
    assert.equal(openHarness.getActive(), openHarness.closeButton);

    // Escape qua onCancel đóng dialog và trả focus về đúng nút hamburger
    let cancelPrevented = false;
    dialogProps.onCancel({
      preventDefault: () => { cancelPrevented = true; },
    });
    assert.equal(cancelPrevented, true);
    assert.equal(openHarness.dialogNode.closeCalled, 1);
    assert.equal(openHarness.getOpen(), false);
    assert.equal(openHarness.getActive(), openHarness.menuTrigger);
  } finally {
    global.document = previousDocument;
  }

  // Test Escape qua onKeyDown
  const escHarness = loadAdminLayoutWithDomHarness({ initialOpen: true });
  escHarness.effects[1]();
  const escDialog = findElements(escHarness.tree, (el) => el.type === "dialog")[0];
  let escPrevented = false;
  escDialog.props.onKeyDown({
    key: "Escape",
    preventDefault: () => { escPrevented = true; },
  });
  assert.equal(escPrevented, true);
  assert.equal(escHarness.dialogNode.closeCalled, 1);
  assert.equal(escHarness.getOpen(), false);
  assert.equal(escHarness.getActive(), escHarness.menuTrigger);

  // Test click backdrop đóng dialog và trả focus về nút hamburger
  const backdropHarness = loadAdminLayoutWithDomHarness({ initialOpen: true });
  backdropHarness.effects[1]();
  const backdropDialog = findElements(backdropHarness.tree, (el) => el.type === "dialog")[0];
  backdropDialog.props.onClick({
    target: backdropHarness.dialogNode,
    currentTarget: backdropHarness.dialogNode,
  });
  assert.equal(backdropHarness.dialogNode.closeCalled, 1);
  assert.equal(backdropHarness.getOpen(), false);
  assert.equal(backdropHarness.getActive(), backdropHarness.menuTrigger);
});

test("AdminLayout: mobile drawer chỉ hiển thị điều hướng theo 3 vai trò còn lại", () => {
  const adminHtml = renderToStaticMarkup(
    loadAdminLayoutWithDomHarness({ role: "admin", initialOpen: true }).tree
  );
  assert.match(adminHtml, /UTH Admin Console/);
  assert.match(adminHtml, /Thành viên và quyền/);
  assert.match(adminHtml, /Tri thức UTH Buddy/);
  assert.match(adminHtml, /Giám sát hệ thống/);
  assert.match(adminHtml, /Đồ thất lạc/);
  assert.match(adminHtml, /href="\/admin\/lost-found"/);

  const orgHtml = renderToStaticMarkup(
    loadAdminLayoutWithDomHarness({ role: "organizer", initialOpen: true }).tree
  );
  assert.match(orgHtml, /UTH Organizer Desk/);
  assert.match(orgHtml, /Sự kiện/);
  assert.match(orgHtml, /Thông báo/);
  assert.doesNotMatch(orgHtml, /href="\/admin\/lost-found"/);
  assert.doesNotMatch(orgHtml, /Thành viên và quyền/);
  assert.doesNotMatch(orgHtml, /Tri thức UTH Buddy/);

  const studentHtml = renderToStaticMarkup(
    loadAdminLayoutWithDomHarness({ role: "student", initialOpen: true }).tree
  );
  assert.doesNotMatch(studentHtml, /UTH Admin Desk|UTH Admin Console/);
  assert.doesNotMatch(studentHtml, /href="\/admin\/lost-found"/);
});

test("AdminLayout: desktop sidebar stays in the viewport and scrolls independently", () => {
  const tree = loadAdminLayoutWithDomHarness().tree;
  const desktopSidebar = findElements(tree, (el) => el.type === "aside")[0];
  const mobileDrawer = findElements(tree, (el) => el.type === "dialog")[0];

  assert.match(desktopSidebar.props.className, /sticky top-14/);
  assert.match(desktopSidebar.props.className, /h-\[calc\(100dvh-3\.5rem\)\]/);
  assert.match(desktopSidebar.props.className, /overflow-y-auto/);
  assert.equal(mobileDrawer, undefined);
});

test("AdminLayout: removes unverified RLS/audit notice and provides 44px mobile touch targets", () => {
  const closedTree = loadAdminLayoutWithDomHarness({ initialOpen: false }).tree;
  const closedHtml = renderToStaticMarkup(closedTree);
  assert.doesNotMatch(closedHtml, /Bảo mật RLS Cấp cao/);
  assert.doesNotMatch(closedHtml, /Tất cả các thao tác tại trang này được ghi log/);

  const menuButton = findElements(
    closedTree,
    (el) => el.type === "button" && el.props?.["aria-controls"] === "admin-mobile-drawer"
  )[0];
  assert.match(menuButton.props.className, /\bh-11\b/);
  assert.match(menuButton.props.className, /\bw-11\b/);
});

test("AdminGuard: denies non-admin roles on /admin/users and allows admin", () => {
  const roles = loadTsModule("src/utils/roles.ts");
  const uthAuth = loadTsModule("src/utils/uth-auth.ts");
  const announcementAccess = loadTsModule("src/utils/announcement-access.ts", {
    "@/utils/roles": roles,
  });

  function renderGuardFor(user, pathname) {
    const mockReact = {
      ...React,
      useState: () => [true, () => {}],
      useEffect: () => {},
    };
    const { AdminGuard } = loadTsModule("src/components/auth/AdminGuard.tsx", {
      react: mockReact,
      "next/navigation": { usePathname: () => pathname },
      "next/link": ({ children, ...props }) => React.createElement("a", props, children),
      "@refinedev/core": {
        useGetIdentity: () => ({ data: user, isLoading: false }),
      },
      "lucide-react": new Proxy({}, { get: () => () => null }),
      "@/providers/auth-provider": { isLoggingOut: () => false },
      "@/utils/announcement-access": announcementAccess,
      "@/utils/uth-auth": uthAuth,
      "@/utils/roles": roles,
    });
    return renderToStaticMarkup(
      React.createElement(
        AdminGuard,
        null,
        React.createElement("div", null, "SENSITIVE_ADMIN_USERS_CONTENT")
      )
    );
  }

  for (const deniedRole of ["student", "organizer", "lecturer", "unknown"]) {
    const html = renderGuardFor(
      { id: "u-1", email: "user@ut.edu.vn", role: deniedRole },
      "/admin/users"
    );
    assert.doesNotMatch(html, /SENSITIVE_ADMIN_USERS_CONTENT/, `role ${deniedRole} must be denied`);
    assert.match(html, /Khu Vực Không Thuộc Quyền Hạn/);
  }

  const adminHtml = renderGuardFor(
    { id: "u-admin", email: "admin@ut.edu.vn", role: "admin" },
    "/admin/users"
  );
  assert.match(adminHtml, /SENSITIVE_ADMIN_USERS_CONTENT/);
});
